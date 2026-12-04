package com.example.mobileprivacyscanner.repository

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.util.Log
import com.example.mobileprivacyscanner.data.AppInfo
import com.example.mobileprivacyscanner.domain.permission.PermissionRiskAnalyzer
import com.example.mobileprivacyscanner.data.StatGroup
import com.example.mobileprivacyscanner.domain.tracker.TrackerAnalyzer
import com.example.mobileprivacyscanner.viewmodel.AppRiskSummary
import com.example.mobileprivacyscanner.viewmodel.DeviceScanStats

/**
 * Repository chịu trách nhiệm:
 *  1. Quét từng app trên thiết bị (kết hợp [PermissionRiskAnalyzer] + [TrackerAnalyzer])
 *  2. Tổng hợp kết quả thô thành [DeviceScanStats] (aggregation: gom nhóm permission/tracker)
 *
 * [DashboardViewModel] chỉ gọi [scan] để nhận kết quả, không biết gì về logic tổng hợp.
 *
 * Phải gọi từ Dispatchers.IO.
 */
class DeviceScanRepository(
    private val packageManager: PackageManager,
    private val trackerAnalyzer: TrackerAnalyzer
) {
    companion object {
        private const val TAG = "DeviceScanRepository"
        private const val TOP_N = 5
    }

    /**
     * Callback tiến trình: (done, total) — dùng để cập nhật circular progress UI.
     */
    fun interface ProgressCallback {
        fun onProgress(done: Int, total: Int)
    }

    /**
     * Quét tuần tự toàn bộ user app, tổng hợp rủi ro và trả về [DeviceScanStats].
     *
     * @param onProgress callback cập nhật tiến độ, gọi sau mỗi app hoàn thành.
     */
    fun scan(onProgress: ProgressCallback): DeviceScanStats {
        val userApps = getInstalledUserApps()
        val total = userApps.size
        Log.d(TAG, "Starting device scan: $total user apps")

        val results = mutableListOf<AppRiskSummary>()

        // Scan tuần tự — TrackerAnalyzer (DEX I/O) không phù hợp parallel không giới hạn
        userApps.forEachIndexed { index, pkg ->
            val result = scanSingleApp(pkg)
            if (result != null) results.add(result)
            onProgress.onProgress(index + 1, total)
        }

        Log.d(TAG, "Scan complete: ${results.size} results")
        return aggregateResults(results)
    }

    // ── Private helpers ────────────────────────────────────────────────────────

    private fun getInstalledUserApps(): List<PackageInfo> {
        return packageManager
            .getInstalledPackages(PackageManager.GET_PERMISSIONS)
            .filter { pkg -> packageManager.getLaunchIntentForPackage(pkg.packageName) != null }
    }

    private fun scanSingleApp(pkg: PackageInfo): AppRiskSummary? {
        return try {
            val appInfo = packageManager.getApplicationInfo(pkg.packageName, 0)
            val appName = packageManager.getApplicationLabel(appInfo).toString()
            val icon = try { packageManager.getApplicationIcon(appInfo) } catch (_: Exception) { null }

            val permissions = pkg.requestedPermissions?.toList() ?: emptyList()
            val permResult = PermissionRiskAnalyzer.analyze(permissions, packageManager)

            val trackerScanResult = try {
                trackerAnalyzer.scanPackage(pkg.packageName)
            } catch (e: Exception) {
                Log.w(TAG, "Tracker skip ${pkg.packageName}: ${e.message}")
                null
            }

            AppRiskSummary(
                appInfo = AppInfo(
                    name        = appName,
                    packageName = pkg.packageName,
                    icon        = icon,
                    versionName = pkg.versionName ?: "",
                    versionCode = 0,
                    permissions = permissions
                ),
                dangerousPermCount = permResult.dangerousPermissions.size,
                trackerCount       = trackerScanResult?.trackers?.size ?: 0,
                dangerousPermNames = permResult.dangerousPermissions,
                trackerNames       = trackerScanResult?.trackers?.map { it.name } ?: emptyList()
            )
        } catch (e: Exception) {
            Log.w(TAG, "Skip ${pkg.packageName}: ${e.message}")
            null
        }
    }

    /**
     * Tổng hợp danh sách [AppRiskSummary] thành [DeviceScanStats]:
     *  - Top N app nhiều quyền nguy hiểm nhất
     *  - Top N app nhiều tracker nhất
     *  - Gom nhóm quyền → danh sách app (permStats)
     *  - Gom nhóm tracker → danh sách app (trackerStats)
     */
    private fun aggregateResults(results: List<AppRiskSummary>): DeviceScanStats {
        val totalDangerousPerms = results.sumOf { it.dangerousPermCount }
        val totalTrackers = results.sumOf { it.trackerCount }

        val topPermApps = results
            .filter { it.dangerousPermCount > 0 }
            .sortedByDescending { it.dangerousPermCount }
            .take(TOP_N)

        val topTrackerApps = results
            .filter { it.trackerCount > 0 }
            .sortedByDescending { it.trackerCount }
            .take(TOP_N)

        // Gom nhóm: quyền nguy hiểm → danh sách app
        val permGroupMap = mutableMapOf<String, MutableList<String>>()
        for (r in results) {
            for (perm in r.dangerousPermNames) {
                permGroupMap.getOrPut(perm) { mutableListOf() }.add(r.appInfo.name)
            }
        }
        val permStats = permGroupMap.entries
            .sortedByDescending { it.value.size }
            .map { StatGroup(it.key, it.value.size, it.value) }

        // Gom nhóm: tracker → danh sách app
        val trackerGroupMap = mutableMapOf<String, MutableList<String>>()
        for (r in results) {
            for (tracker in r.trackerNames) {
                trackerGroupMap.getOrPut(tracker) { mutableListOf() }.add(r.appInfo.name)
            }
        }
        val trackerStats = trackerGroupMap.entries
            .sortedByDescending { it.value.size }
            .map { StatGroup(it.key, it.value.size, it.value) }

        return DeviceScanStats(
            totalAppsScanned  = results.size,
            totalDangerousPerms = totalDangerousPerms,
            totalTrackers     = totalTrackers,
            topPermApps       = topPermApps,
            topTrackerApps    = topTrackerApps,
            lastScanTime      = "", // Được set bởi ViewModel sau khi gọi scan()
            permStats         = permStats,
            trackerStats      = trackerStats
        )
    }
}
