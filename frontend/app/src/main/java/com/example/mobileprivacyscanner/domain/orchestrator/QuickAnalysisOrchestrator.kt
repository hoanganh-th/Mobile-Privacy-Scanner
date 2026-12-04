package com.example.mobileprivacyscanner.domain.orchestrator

import android.content.pm.PackageManager
import android.util.Log
import com.example.mobileprivacyscanner.domain.consistency.ConsistencyAnalyzer
import com.example.mobileprivacyscanner.domain.permission.PermissionRiskAnalyzer
import com.example.mobileprivacyscanner.domain.policy.PolicyAnalyzer
import com.example.mobileprivacyscanner.domain.policy.PolicyUrlResolver
import com.example.mobileprivacyscanner.domain.tracker.TrackerAnalyzer
import com.example.mobileprivacyscanner.domain.tracker.TrackerRiskAnalyzer
import com.example.mobileprivacyscanner.data.PermissionQuickResult
import com.example.mobileprivacyscanner.data.PolicyQuickResult
import com.example.mobileprivacyscanner.data.QuickAnalysisResult
import com.example.mobileprivacyscanner.data.RiskLevel
import com.example.mobileprivacyscanner.data.TrackerScanResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

// Pipeline:
//     PolicyAnalyzer       → PolicyQuickResult
//     PermissionRiskAnalyzer → PermissionQuickResult
//     TrackerRiskAnalyzer   → TrackerQuickResult
//          ↓
//     QuickAnalysisResult (tổng hợp)

class QuickAnalysisOrchestrator(
    private val policyAnalyzer: PolicyAnalyzer,
    private val packageManager: PackageManager,
    private val trackerAnalyzer: TrackerAnalyzer
) {

    companion object {
        private const val TAG = "QuickAnalysisOrchestrator"
    }

    suspend fun analyze(
        packageName: String,
        appName: String,
        permissions: List<String>
    ): QuickAnalysisResult = coroutineScope {

        val startTime = System.currentTimeMillis()
        Log.d(TAG, "[$packageName] Starting quick analysis")

        // Chạy song song 3 engine
        val trackerDeferred = async {
            try {
                trackerAnalyzer.scanPackage(packageName)
            } catch (e: Exception) {
                Log.e(TAG, "[$packageName] Tracker scan failed", e)
                TrackerScanResult(packageName, "", emptyList(), error = e.message)
            }
        }

        val permissionDeferred = async {
            try {
                PermissionRiskAnalyzer.analyze(permissions, packageManager)
            } catch (e: Exception) {
                Log.e(TAG, "[$packageName] Permission analysis failed", e)
                PermissionQuickResult(permissions.size, emptyList(), RiskLevel.SAFE)
            }
        }

        val policyDeferred = async {
            try {
                val raw = policyAnalyzer.analyzePolicy(packageName)
                // Lấy policyUrl từ PolicyUrlResolver (đã được cache trong PolicyAnalyzer)
                val policyUrl = PolicyUrlResolver.resolve(packageName)

                // Phân tích tính nhất quán đơn giản (Quick Analysis)
                val mismatchedPermissions =
                    ConsistencyAnalyzer.analyze(permissions, raw.predictedLabels)

                PolicyQuickResult.fromQuickPolicyAnalysis(raw, policyUrl, mismatchedPermissions)
            } catch (e: Exception) {
                Log.e(TAG, "[$packageName] Policy analysis failed", e)
                PolicyQuickResult(emptyMap(), 0.0, null, RiskLevel.SAFE, 0L, skipped = true, mismatchedPermissions = emptyList(), isConsistent = true)
            }
        }

        // Đợi cả 3 nhánh hoàn thành
        val trackerScanResult = trackerDeferred.await()
        val permissionResult  = permissionDeferred.await()
        val policyResult      = policyDeferred.await()

        val trackerResult = TrackerRiskAnalyzer.analyze(trackerScanResult)

        val totalTime = System.currentTimeMillis() - startTime

        val overallRisk = QuickAnalysisResult.computeOverallRisk(
            policyResult, permissionResult, trackerResult
        )

        Log.d(TAG, "[$packageName] Quick analysis done in ${totalTime}ms — overall=$overallRisk")

        QuickAnalysisResult(
            packageName      = packageName,
            appName          = appName,
            overallRiskLevel = overallRisk,
            policyResult     = policyResult,
            permissionResult = permissionResult,
            trackerResult    = trackerResult,
            totalTimeMs      = totalTime
        )
    }
}
