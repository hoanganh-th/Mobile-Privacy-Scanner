package com.example.mobileprivacyscanner

import android.app.Application
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Tóm tắt rủi ro 1 app để hiển thị trong top list
data class AppRiskSummary(
    val appInfo: AppInfo,
    val dangerousPermCount: Int,
    val trackerCount: Int,
    val dangerousPermNames: List<String> = emptyList(),
    val trackerNames: List<String> = emptyList()
)

// Kết quả tổng hợp sau khi scan toàn bộ thiết bị
data class DeviceScanStats(
    val totalAppsScanned: Int,
    val totalDangerousPerms: Int,
    val totalTrackers: Int,
    val topPermApps: List<AppRiskSummary>,
    val topTrackerApps: List<AppRiskSummary>,
    val lastScanTime: String,
    /** Top quyền nguy hiểm phổ biến nhất (đã gom nhóm) */
    val permStats: List<StatGroup> = emptyList(),
    /** Top tracker phổ biến nhất (đã gom nhóm) */
    val trackerStats: List<StatGroup> = emptyList()
)

enum class ScanState { IDLE, SCANNING, DONE, ERROR }

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "DashboardViewModel"
        private const val TOP_N = 5
        private const val PREFS_NAME = "dashboard_prefs"
        private const val KEY_LAST_SCAN = "last_scan_time"
    }

    private val pm: PackageManager = application.packageManager
    private val trackerAnalyzer = TrackerAnalyzer(application)
    private val prefs = application.getSharedPreferences(PREFS_NAME, 0)

    private val _scanState = MutableLiveData(ScanState.IDLE)
    val scanState: LiveData<ScanState> = _scanState

    /** (done, total) — dùng để tính % hiển thị circular progress */
    private val _scanProgress = MutableLiveData<Pair<Int, Int>>()
    val scanProgress: LiveData<Pair<Int, Int>> = _scanProgress

    private val _stats = MutableLiveData<DeviceScanStats?>()
    val stats: LiveData<DeviceScanStats?> = _stats

    private val _lastScanTime = MutableLiveData<String?>(
        prefs.getString(KEY_LAST_SCAN, null)
    )
    val lastScanTime: LiveData<String?> = _lastScanTime

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    /** Bắt đầu scan tuần tự toàn bộ app đã cài */
    fun startScan() {
        if (_scanState.value == ScanState.SCANNING) return
        _scanState.postValue(ScanState.SCANNING)
        _errorMessage.postValue(null)

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val installedPackages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
                val userApps = installedPackages.filter { pkg ->
                    pm.getLaunchIntentForPackage(pkg.packageName) != null
                }

                android.util.Log.d(TAG, "Starting scan: ${userApps.size} user apps")

                val total = userApps.size
                withContext(Dispatchers.Main) {
                    _scanProgress.value = Pair(0, total)
                }

                val results = mutableListOf<AppRiskSummary>()

                // Scan tuần tự — TrackerAnalyzer (DEX I/O) không phù hợp parallel không giới hạn
                userApps.forEachIndexed { index, pkg ->
                    val result = scanSingleApp(pkg)
                    if (result != null) results.add(result)

                    // Update tiến trình — mỗi app để circular progress mượt
                    _scanProgress.postValue(Pair(index + 1, total))
                }

                android.util.Log.d(TAG, "Scan complete: ${results.size} results")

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

                val scanTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                    .format(Date())

                prefs.edit().putString(KEY_LAST_SCAN, scanTime).apply()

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

                val stats = DeviceScanStats(
                    totalAppsScanned = results.size,
                    totalDangerousPerms = totalDangerousPerms,
                    totalTrackers = totalTrackers,
                    topPermApps = topPermApps,
                    topTrackerApps = topTrackerApps,
                    lastScanTime = scanTime,
                    permStats = permStats,
                    trackerStats = trackerStats
                )

                _stats.postValue(stats)
                _lastScanTime.postValue(scanTime)
                _scanState.postValue(ScanState.DONE)

                android.util.Log.d(TAG,
                    "Done: ${results.size} apps | $totalDangerousPerms perms | $totalTrackers trackers"
                )

            } catch (e: Exception) {
                android.util.Log.e(TAG, "Scan failed", e)
                _errorMessage.postValue("Quét thất bại: ${e.message}")
                _scanState.postValue(ScanState.ERROR)
            }
        }
    }

    private fun scanSingleApp(pkg: PackageInfo): AppRiskSummary? {
        return try {
            val appInfo = pm.getApplicationInfo(pkg.packageName, 0)
            val appName = pm.getApplicationLabel(appInfo).toString()
            val icon = try { pm.getApplicationIcon(appInfo) } catch (_: Exception) { null }

            val permissions = pkg.requestedPermissions?.toList() ?: emptyList()
            val permResult = PermissionRiskAnalyzer.analyze(permissions, pm)
            val dangerousPermNames = permResult.dangerousPermissions  // short names

            val trackerScanResult = try {
                trackerAnalyzer.scanPackage(pkg.packageName)
            } catch (e: Exception) {
                android.util.Log.w(TAG, "Tracker skip ${pkg.packageName}: ${e.message}")
                null
            }
            val trackerCount = trackerScanResult?.trackers?.size ?: 0
            val trackerNames = trackerScanResult?.trackers?.map { it.name } ?: emptyList()

            AppRiskSummary(
                appInfo = AppInfo(
                    name = appName,
                    packageName = pkg.packageName,
                    icon = icon,
                    versionName = pkg.versionName ?: "",
                    versionCode = 0,
                    permissions = permissions
                ),
                dangerousPermCount = permResult.dangerousPermissions.size,
                trackerCount = trackerCount,
                dangerousPermNames = dangerousPermNames,
                trackerNames = trackerNames
            )
        } catch (e: Exception) {
            android.util.Log.w(TAG, "Skip ${pkg.packageName}: ${e.message}")
            null
        }
    }
}
