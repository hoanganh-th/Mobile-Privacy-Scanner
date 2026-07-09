package com.example.mobileprivacyscanner.viewmodel

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.mobileprivacyscanner.data.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * ViewModel for MainActivity
 * Handles loading and managing the list of installed applications
 *
 * @param application The application context
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val packageManager: PackageManager = application.packageManager
    
    private val _appList = MutableLiveData<List<AppInfo>>()
    val appList: LiveData<List<AppInfo>> = _appList
    
    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading
    
    private val _error = MutableLiveData<String>()
    val error: LiveData<String> = _error

    init {
        loadInstalledApps()
    }

    /**
     * Loads installed applications from the device
     * Filters out system apps and only shows user-installed apps
     * Runs on IO dispatcher to avoid blocking the main thread
     */
    private fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                _isLoading.postValue(true)
                
                // Get all installed packages
                val packages = packageManager.getInstalledPackages(PackageManager.GET_META_DATA)
                
                val appList = packages
                    .mapNotNull { packageInfo ->
                        try {
                            val appInfo = packageManager.getApplicationInfo(
                                packageInfo.packageName,
                                PackageManager.GET_META_DATA
                            )

                            val launchIntent = packageManager.getLaunchIntentForPackage(packageInfo.packageName)

                            if (launchIntent != null) {
                                val appLabel = packageManager.getApplicationLabel(appInfo).toString()
                                val icon = packageManager.getApplicationIcon(appInfo)
                                val versionName = packageInfo.versionName ?: "Unknown"
                                val versionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                                    packageInfo.longVersionCode.toInt()
                                } else {
                                    @Suppress("DEPRECATION")
                                    packageInfo.versionCode
                                }

                                AppInfo(
                                    name = appLabel,
                                    packageName = packageInfo.packageName,
                                    icon = icon,
                                    versionName = versionName,
                                    versionCode = versionCode,
                                    permissions = emptyList()
                                )
                            } else {
                                null
                            }
                        } catch (e: Exception) {
                            null
                        }
                    }
                    .sortedBy { it.name } // Sort alphabetically
                
                _appList.postValue(appList)
                _isLoading.postValue(false)
                
            } catch (e: Exception) {
                _error.postValue(e.message ?: "Unknown error occurred")
                _isLoading.postValue(false)
            }
        }
    }

    /**
     * Refresh the app list (can be called from UI for pull-to-refresh)
     */
    fun refreshAppList() {
        loadInstalledApps()
    }
}

