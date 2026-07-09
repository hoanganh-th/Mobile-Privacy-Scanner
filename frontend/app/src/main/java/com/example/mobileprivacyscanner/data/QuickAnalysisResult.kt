package com.example.mobileprivacyscanner.data

import com.example.mobileprivacyscanner.domain.policy.QuickPolicyAnalysis
import kotlin.math.roundToInt

// Mức độ rủi ro
enum class RiskLevel(val displayName: String) {
    SAFE("An toàn"),
    LOW("Thấp"),
    MEDIUM("Trung bình"),
    HIGH("Cao")
}


// Kết quả phân tích policy
data class PolicyQuickResult(
    val predictedLabels: Map<String, String>,
    val confidence: Double,
    val policyUrl: String?,
    val riskLevel: RiskLevel,
    val analysisTimeMs: Long,
    val skipped: Boolean = false,
    val mismatchedPermissions: List<String> = emptyList(),
    val isConsistent: Boolean = true
) {
    companion object {
        val HIGH_RISK_LABELS = setOf("location", "contacts", "camera", "microphone", "call_log")

        fun fromQuickPolicyAnalysis(
            result: QuickPolicyAnalysis,
            policyUrl: String?,
            mismatchedPermissions: List<String> = emptyList()
        ): PolicyQuickResult {
            val isConsistent = mismatchedPermissions.isEmpty()
            
            val riskLevel = when {
                !isConsistent -> RiskLevel.HIGH // Ứng dụng yêu cầu quyền nhưng không phát hiện nhãn
                result.predictedLabels.isEmpty() -> RiskLevel.SAFE
                result.predictedLabels.keys.any { it in HIGH_RISK_LABELS } -> RiskLevel.MEDIUM // Nhất quán nhưng lấy dữ liệu nhạy cảm
                else -> RiskLevel.LOW
            }
            
            return PolicyQuickResult(
                predictedLabels = result.predictedLabels,
                confidence      = result.confidence,
                policyUrl       = policyUrl,
                riskLevel       = riskLevel,
                analysisTimeMs  = result.analysisTime,
                skipped         = result.predictedLabels.isEmpty() && result.confidence == 0.0,
                mismatchedPermissions = mismatchedPermissions,
                isConsistent    = isConsistent
            )
        }
    }
}

// Kết quả phân tích permission
data class PermissionQuickResult(
    val totalCount: Int,
    val dangerousPermissions: List<String>,
    val riskLevel: RiskLevel,
    val allPermissions: List<PermissionItem> = emptyList()
)

// Kết quả phân tích tracker
data class TrackerQuickResult(
    val totalCount: Int,
    val byCategory: Map<TrackerCategory, Int>,
    val highRiskCategories: List<TrackerCategory>,
    val riskLevel: RiskLevel,
    val trackerList: List<TrackerItem> = emptyList()
)

// Kết quả tổng hợp phân tích nhanh
data class QuickAnalysisResult(
    val packageName: String,
    val appName: String,
    val overallRiskLevel: RiskLevel,
    val policyResult: PolicyQuickResult,
    val permissionResult: PermissionQuickResult,
    val trackerResult: TrackerQuickResult,
    val totalTimeMs: Long
) {
    companion object {
        const val EXTRA_JSON = "quick_analysis_result_json"

        // Tính rủi ro trung bình từ ba tiêu chí
        fun computeOverallRisk(
            policy: PolicyQuickResult,
            permission: PermissionQuickResult,
            tracker: TrackerQuickResult
        ): RiskLevel {
            val levels = listOf(policy.riskLevel, permission.riskLevel, tracker.riskLevel)
            val avgOrdinal = levels.map { it.ordinal }.average().roundToInt()
                .coerceIn(0, RiskLevel.entries.lastIndex)
            return RiskLevel.entries[avgOrdinal]
        }
    }
}
