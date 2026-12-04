package com.example.mobileprivacyscanner.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.mobileprivacyscanner.data.AppInfo
import com.example.mobileprivacyscanner.network.PayloadBuilder
import com.example.mobileprivacyscanner.data.PermissionDetail
import com.example.mobileprivacyscanner.domain.permission.PermissionRiskAnalyzer
import com.example.mobileprivacyscanner.domain.policy.PolicyAnalyzer
import com.example.mobileprivacyscanner.domain.orchestrator.QuickAnalysisOrchestrator
import com.example.mobileprivacyscanner.data.QuickAnalysisResult
import com.example.mobileprivacyscanner.data.ScanReport
import com.example.mobileprivacyscanner.repository.ScanRepository
import com.example.mobileprivacyscanner.domain.tracker.TrackerAnalyzer
import com.example.mobileprivacyscanner.data.TrackerScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// ViewModel điều phối Quick Analysis và Deep Analysis cho 1 app cụ thể.
//  Trách nhiệm:
//   - Quản lý trạng thái phân tích (_isAnalyzing, _scanReport, _quickAnalysisResult)
//   - Điều phối luồng: thu thập dữ liệu từ PackageManager → engine phân tích → Repository
//  Sống ở tầng Activity (activityViewModels) để chia sẻ giữa AppsFragment và các màn kết quả.

class MainAnalysisViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "MainAnalysisViewModel"
    }

    private val packageManager = application.packageManager
    private val trackerAnalyzer = TrackerAnalyzer(application)
    private val policyAnalyzer = PolicyAnalyzer(application, application.packageManager)
    private val scanRepository = ScanRepository(application)
    private val orchestrator = QuickAnalysisOrchestrator(
        policyAnalyzer  = policyAnalyzer,
        packageManager  = packageManager,
        trackerAnalyzer = trackerAnalyzer
    )

    private val _scanReport = MutableLiveData<ScanReport?>()
    val scanReport: LiveData<ScanReport?> = _scanReport

    private val _quickAnalysisResult = MutableLiveData<QuickAnalysisResult?>()
    val quickAnalysisResult: LiveData<QuickAnalysisResult?> = _quickAnalysisResult

    private val _isAnalyzing = MutableLiveData<Boolean>()
    val isAnalyzing: LiveData<Boolean> = _isAnalyzing

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    init {
        viewModelScope.launch(Dispatchers.IO) {
            policyAnalyzer.initialize()
        }
    }

    fun clearQuickResult() {
        _quickAnalysisResult.postValue(null)
    }

    // Quick Analysis — on-device, không cần backend

    fun quickAnalyzeApp(packageName: String) {
        _isAnalyzing.postValue(true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (appName, permissions) = resolvePackageInfo(packageName)
                val result = orchestrator.analyze(packageName, appName, permissions)
                _quickAnalysisResult.postValue(result)
            } catch (e: Exception) {
                Log.e(TAG, "Quick analysis failed for $packageName", e)
                _errorMessage.postValue("Phân tích nhanh thất bại: ${e.message}")
            } finally {
                _isAnalyzing.postValue(false)
            }
        }
    }

    // Deep Analysis — gửi payload lên backend
    fun analyzeApp(packageName: String) {
        _isAnalyzing.postValue(true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appData = buildAppInfo(packageName)
                val (trackerResult, permissionDetails) = collectAnalysisData(appData)

                if (trackerResult.hasFailed) {
                    Log.w(TAG, "Tracker scan failed for $packageName, aborting deep analysis")
                    _errorMessage.postValue("Quét tracker thất bại, không thể tiến hành phân tích sâu.")
                    return@launch
                }

                val payload = PayloadBuilder.build(
                    appInfo = appData,
                    permissionDetails = permissionDetails,
                    trackerResult = trackerResult,
                    packageManager = packageManager
                )

                when (val result = scanRepository.scan(payload)) {
                    is ScanRepository.ScanResult.Success -> _scanReport.postValue(result.report)
                    is ScanRepository.ScanResult.Error -> _errorMessage.postValue("Lỗi backend: ${result.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Deep analysis failed for $packageName", e)
                _errorMessage.postValue("Phân tích sâu thất bại: ${e.message}")
            } finally {
                _isAnalyzing.postValue(false)
            }
        }
    }

    // Private helpers

    // Lấy appName và danh sách quyền từ PackageManager cho một [packageName].
    private fun resolvePackageInfo(packageName: String): Pair<String, List<String>> {
        val appInfo = packageManager.getApplicationInfo(
            packageName, android.content.pm.PackageManager.GET_META_DATA
        )
        val packageInfo = packageManager.getPackageInfo(
            packageName, android.content.pm.PackageManager.GET_PERMISSIONS
        )
        val appName = packageManager.getApplicationLabel(appInfo).toString()
        val permissions = packageInfo.requestedPermissions?.toList() ?: emptyList()
        return Pair(appName, permissions)
    }


    // Tổng hợp đầy đủ thông tin app (tên, icon, version, permissions) thành [AppInfo].
    private fun buildAppInfo(packageName: String): AppInfo {
        val appInfo = packageManager.getApplicationInfo(
            packageName, android.content.pm.PackageManager.GET_META_DATA
        )
        val packageInfo = packageManager.getPackageInfo(
            packageName, android.content.pm.PackageManager.GET_PERMISSIONS
        )
        val versionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            packageInfo.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode
        }
        return AppInfo(
            name        = packageManager.getApplicationLabel(appInfo).toString(),
            packageName = packageName,
            icon        = packageManager.getApplicationIcon(appInfo),
            versionName = packageInfo.versionName ?: "Unknown",
            versionCode = versionCode,
            permissions = packageInfo.requestedPermissions?.toList() ?: emptyList()
        )
    }


     // Chạy song song: quét tracker và phân loại quyền
     // return Pair<TrackerScanResult, List<PermissionDetail>>
    private suspend fun collectAnalysisData(
        appData: AppInfo
    ): Pair<TrackerScanResult, List<PermissionDetail>> = coroutineScope {
        val trackerDeferred = async {
            trackerAnalyzer.scanPackage(appData.packageName)
        }
        val permDeferred = async {
            appData.permissions.map { perm ->
                PermissionDetail(
                    name        = perm,
                    isDangerous = PermissionRiskAnalyzer.isDangerous(perm, packageManager)
                )
            }
        }
        Pair(trackerDeferred.await(), permDeferred.await())
    }
}
