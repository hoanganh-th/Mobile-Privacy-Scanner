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
                        PermissionDetail(perm, isDangerous)
                    } catch (e: Exception) {
                        PermissionDetail(perm, false)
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
     * Publishes results to [trackerScanResult].
     */
    fun scanTrackers(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isScanning.postValue(true)
            _trackerScanResult.postValue(null) // reset previous result
            try {
                val result = trackerAnalyzer.scanPackage(packageName)
                _trackerScanResult.postValue(result)
            } catch (e: Exception) {
                _trackerScanResult.postValue(
                    TrackerScanResult(
                        packageName = packageName,
                        apkPath = "",
                        trackers = emptyList(),
                        error = e.message ?: "Tracker scan failed"
                    )
                )
            } finally {
                _isScanning.postValue(false)
            }
        }
    }
}

/**
 * Thông tin chi tiết về permission, bao gồm tên và cờ nguy hiểm
 */
data class PermissionDetail(
    val name: String,
    val isDangerous: Boolean
)
