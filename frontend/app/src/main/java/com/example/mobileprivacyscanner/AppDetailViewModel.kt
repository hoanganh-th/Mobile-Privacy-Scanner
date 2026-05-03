package com.example.mobileprivacyscanner

import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * ViewModel for AppDetailActivity
 * Handles loading detailed information about a specific application including permissions
 *
 * @param application The application context
 */
class AppDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val packageManager: PackageManager = application.packageManager

    private val _appDetails = MutableLiveData<AppInfo?>()
    val appDetails: LiveData<AppInfo?> = _appDetails

    private val _permissions = MutableLiveData<List<String>>()
    val permissions: LiveData<List<String>> = _permissions

    private val _isLoading = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    private val _error = MutableLiveData<String>()
    val error: LiveData<String> = _error

    /**
     * Loads detailed information and permissions for a specific app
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
                val versionCode = packageInfo.longVersionCode.toInt()

                // Get declared permissions from manifest
                val declaredPermissions = packageInfo.requestedPermissions?.toList() ?: emptyList()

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
                _isLoading.postValue(false)

            } catch (e: Exception) {
                _error.postValue(e.message ?: "Failed to load app details")
                _isLoading.postValue(false)
            }
        }
    }
}

