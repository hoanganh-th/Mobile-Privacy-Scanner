package com.example.mobileprivacyscanner

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * ViewModel for AppDetailActivity
 *
 * Handles two sequential operations:
 *  1. [loadAppDetails] – loads basic app info + permissions (fast, runs on Dispatchers.Default)
 *  2. [scanTrackers]   – runs static APK analysis on Dispatchers.IO; triggered automatically
 *                        after app details are loaded.
 *
 * @param application The application context
 */
class AppDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val packageManager: PackageManager = application.packageManager
    private val trackerAnalyzer = TrackerAnalyzer(application)

    // ── App details ───────────────────────────────────────────────────────────

    private val _appDetails = MutableLiveData<AppInfo?>()
    val appDetails: LiveData<AppInfo?> = _appDetails

    private val _permissions = MutableLiveData<List<String>>()
    val permissions: LiveData<List<String>> = _permissions

    private val _permissionDetails = MutableLiveData<List<PermissionDetail>>()
    val permissionDetails: LiveData<List<PermissionDetail>> = _permissionDetails

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    private val _error = MutableLiveData<String>()
    val error: LiveData<String> = _error

    // ── Tracker scan ──────────────────────────────────────────────────────────

    private val _trackerScanResult = MutableLiveData<TrackerScanResult?>()
    /** Null until the scan completes (or fails). */
    val trackerScanResult: LiveData<TrackerScanResult?> = _trackerScanResult

    private val _isScanning = MutableLiveData<Boolean>(false)
    /** True while the APK is being analysed. */
    val isScanning: LiveData<Boolean> = _isScanning

    // ── Upload result ─────────────────────────────────────────────────────────

    private val _uploadResult = MutableLiveData<ApiService.ApiResult?>()
    /**
     * Kết quả gửi payload lên backend.
     * - null  : chưa gửi
     * - Success: gửi thành công
     * - Error  : gửi thất bại
     */
    val uploadResult: LiveData<ApiService.ApiResult?> = _uploadResult

    // ── Parsed ScanReport ─────────────────────────────────────────────────────

    private val _scanReport = MutableLiveData<ScanReport?>()
    /**
     * Parsed ScanReport from the backend response.
     * - null  : not yet received
     * - non-null: ready to display in AnalysisResultActivity
     */
    val scanReport: LiveData<ScanReport?> = _scanReport

    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Loads detailed information and permissions for a specific app, then
     * automatically triggers [scanTrackers] once the basic info is ready.
     *
     * @param packageName The package name of the application to load
     */
    fun loadAppDetails(packageName: String) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                _isLoading.postValue(true)

                // Get package info with permissions
                val packageInfo = packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_PERMISSIONS
                )

                // Get app info
                val appInfo = packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.GET_META_DATA
                )

                val appLabel = packageManager.getApplicationLabel(appInfo).toString()
                val icon = packageManager.getApplicationIcon(appInfo)
                val versionName = packageInfo.versionName ?: "Unknown"
                val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    packageInfo.longVersionCode.toInt()
                } else {
                    @Suppress("DEPRECATION")
                    packageInfo.versionCode
                }

                // Get declared permissions from manifest
                val declaredPermissions = packageInfo.requestedPermissions?.toList() ?: emptyList()

                // Build PermissionDetail list
                val permissionDetails = declaredPermissions.map { perm ->
                    try {
                        val permInfo = packageManager.getPermissionInfo(perm, 0)
                        val isDangerous =
                            (permInfo.protectionLevel and android.content.pm.PermissionInfo.PROTECTION_MASK_BASE) ==
                                    android.content.pm.PermissionInfo.PROTECTION_DANGEROUS
                        PermissionDetail(
                            name = perm,
                            isDangerous = isDangerous
                        )
                    } catch (e: Exception) {
                        PermissionDetail(name = perm, isDangerous = false)
                    }
                }

                val appDetails = AppInfo(
                    name = appLabel,
                    packageName = packageName,
                    icon = icon,
                    versionName = versionName,
                    versionCode = versionCode,
                    permissions = declaredPermissions
                )

                _appDetails.postValue(appDetails)
                _permissions.postValue(declaredPermissions)
                _permissionDetails.postValue(permissionDetails)
                _isLoading.postValue(false)

            } catch (e: Exception) {
                _error.postValue(e.message ?: "Failed to load app details")
                _isLoading.postValue(false)
            }

            // Start tracker scan after loading basic details (regardless of success/failure above)
            scanTrackers(packageName)
        }
    }

    /**
     * Runs static APK analysis in the background using [TrackerAnalyzer].
     * After the scan, automatically assembles [ScanPayload] and sends it
     * to the backend via [ApiService].
     *
     * Publishes results to [trackerScanResult] and [uploadResult].
     */
    fun scanTrackers(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isScanning.postValue(true)
            _uploadResult.postValue(null) // reset previous upload result
            _trackerScanResult.postValue(null) // reset previous scan result

            val scanResult: TrackerScanResult = try {
                trackerAnalyzer.scanPackage(packageName)
            } catch (e: Exception) {
                TrackerScanResult(
                    packageName = packageName,
                    apkPath = "",
                    trackers = emptyList(),
                    error = e.message ?: "Tracker scan failed"
                )
            }

            _trackerScanResult.postValue(scanResult)
            _isScanning.postValue(false)

            // ── Gửi payload lên backend (chỉ khi scan không bị lỗi) ───────────
            if (!scanResult.hasFailed) {
                val appInfo = _appDetails.value
                val permissions = _permissionDetails.value
                if (appInfo != null && permissions != null) {
                    val payload = PayloadBuilder.build(
                        appInfo = appInfo,
                        permissionDetails = permissions,
                        trackerResult = scanResult,
                        packageManager = packageManager
                    )
                    
                    val jsonPayload = ApiService.toJson(payload)
                    
                    // 1. In ra Logcat để xem trực tiếp trên Android Studio
                    android.util.Log.d("AppDetailViewModel", "Sending payload: $jsonPayload")
                    
                    // 2. Lưu ra file JSON trong bộ nhớ máy (cache) để dễ dàng copy/xem
                    try {
                        val file = java.io.File(getApplication<Application>().cacheDir, "payload_${appInfo.packageName}.json")
                        file.writeText(jsonPayload)
                        android.util.Log.d("AppDetailViewModel", "Đã lưu file JSON tại: ${file.absolutePath}")
                    } catch (e: Exception) {
                        android.util.Log.e("AppDetailViewModel", "Lỗi khi lưu file JSON", e)
                    }

                    // 3. Gửi API
                    val apiResult = ApiService.sendScanPayload(payload)
                    _uploadResult.postValue(apiResult)
                    
                    // 4. Xử lý và lưu kết quả từ backend
                    when (apiResult) {
                        is ApiService.ApiResult.Success -> {
                            android.util.Log.d("AppDetailViewModel", "✓ Backend response: ${apiResult.body}")
                            // Lưu response ra file JSON
                            try {
                                val file = java.io.File(getApplication<Application>().cacheDir, "response_${appInfo.packageName}.json")
                                file.writeText(apiResult.body ?: "{}")
                                android.util.Log.d("AppDetailViewModel", "✓ Đã lưu response tại: ${file.absolutePath}")
                            } catch (e: Exception) {
                                android.util.Log.e("AppDetailViewModel", "✗ Lỗi khi lưu response JSON", e)
                            }
                            // Parse into ScanReport and post for UI
                            try {
                                val scanReport = com.google.gson.Gson()
                                    .fromJson(apiResult.body, ScanReport::class.java)
                                _scanReport.postValue(scanReport)
                            } catch (e: Exception) {
                                android.util.Log.e("AppDetailViewModel", "✗ Lỗi parse ScanReport", e)
                            }
                        }
                        is ApiService.ApiResult.Error -> {
                            android.util.Log.e("AppDetailViewModel", "✗ Backend error: ${apiResult.message}")
                        }
                    }
                } else {
                    android.util.Log.w(
                        "AppDetailViewModel",
                        "Skipping upload – appInfo or permissions not yet available"
                    )
                }
            }
        }
    }
}

/**
 * Thông tin chi tiết về một Android permission.
 *
 * @param name            Tên đầy đủ (e.g. "android.permission.CAMERA")
 * @param isDangerous     true nếu protectionLevel == DANGEROUS
 */
data class PermissionDetail(
    val name: String,
    val isDangerous: Boolean
)
