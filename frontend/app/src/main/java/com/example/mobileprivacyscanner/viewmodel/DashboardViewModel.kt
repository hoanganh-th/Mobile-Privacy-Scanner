package com.example.mobileprivacyscanner.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.mobileprivacyscanner.data.AppInfo
import com.example.mobileprivacyscanner.repository.DeviceScanRepository
import com.example.mobileprivacyscanner.data.StatGroup
import com.example.mobileprivacyscanner.domain.tracker.TrackerAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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

/**
 * ViewModel điều phối quét thiết bị toàn bộ.
 *
 * Trách nhiệm:
 *  - Quản lý trạng thái scan (IDLE/SCANNING/DONE/ERROR)
 *  - Giao việc quét và tổng hợp cho [DeviceScanRepository]
 *  - Lưu thời gian quét cuối vào SharedPreferences
 *  - KHÔNG chứa logic gom nhóm permission/tracker (đã tách vào Repository)
 */
class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "DashboardViewModel"
        private const val PREFS_NAME = "dashboard_prefs"
        private const val KEY_LAST_SCAN = "last_scan_time"
    }

    private val prefs = application.getSharedPreferences(PREFS_NAME, 0)
    private val scanRepository = DeviceScanRepository(
        packageManager = application.packageManager,
        trackerAnalyzer = TrackerAnalyzer(application)
    )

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

    /** Bắt đầu scan toàn bộ app đã cài */
    fun startScan() {
        if (_scanState.value == ScanState.SCANNING) return
        _scanState.postValue(ScanState.SCANNING)
        _errorMessage.postValue(null)

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val stats = scanRepository.scan { done, total ->
                    _scanProgress.postValue(Pair(done, total))
                }

                val scanTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                    .format(Date())
                prefs.edit().putString(KEY_LAST_SCAN, scanTime).apply()

                // Gắn thời gian quét vào stats (Repository không biết về thời gian)
                val statsWithTime = stats.copy(lastScanTime = scanTime)

                _stats.postValue(statsWithTime)
                _lastScanTime.postValue(scanTime)
                _scanState.postValue(ScanState.DONE)

                Log.d(
                    TAG, "Done: ${stats.totalAppsScanned} apps | " +
                        "${stats.totalDangerousPerms} perms | ${stats.totalTrackers} trackers")

            } catch (e: Exception) {
                Log.e(TAG, "Scan failed", e)
                _errorMessage.postValue("Quét thất bại: ${e.message}")
                _scanState.postValue(ScanState.ERROR)
            }
        }
    }
}
