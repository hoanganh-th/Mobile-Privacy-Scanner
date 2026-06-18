package com.example.mobileprivacyscanner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.mobileprivacyscanner.databinding.ActivityMainBinding
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

// MainActivity — container chính, quản lý Bottom Navigation.

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var packageChangeReceiver: PackageChangeReceiver

    // Giữ fragment instances để tránh re-create khi switch tab
    private val dashboardFragment by lazy { DashboardFragment() }
    private val statsFragment by lazy { StatsFragment() }
    private val appsFragment by lazy { AppsFragment() }
    private val aboutFragment by lazy { AboutFragment() }
    private var activeFragment: Fragment = dashboardFragment

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            insets
        }

        setupFragments(savedInstanceState)
        setupBottomNav()
        registerPackageChangeReceiver()
    }

    private fun setupFragments(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) {
            // Lần đầu: thêm cả 4 fragment, chỉ show Home
            supportFragmentManager.beginTransaction()
                .add(R.id.fragmentContainer, aboutFragment, "about").hide(aboutFragment)
                .add(R.id.fragmentContainer, appsFragment, "apps").hide(appsFragment)
                .add(R.id.fragmentContainer, statsFragment, "stats").hide(statsFragment)
                .add(R.id.fragmentContainer, dashboardFragment, "home")
                .commit()
        } else {
            // Khôi phục sau rotation: lấy lại fragment đang hiện
            val tag = savedInstanceState.getString("active_fragment", "home")
            activeFragment = when (tag) {
                "stats" -> supportFragmentManager.findFragmentByTag("stats") ?: statsFragment
                "apps"  -> supportFragmentManager.findFragmentByTag("apps")  ?: appsFragment
                "about" -> supportFragmentManager.findFragmentByTag("about") ?: aboutFragment
                else    -> supportFragmentManager.findFragmentByTag("home")   ?: dashboardFragment
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val tag = when (activeFragment) {
            is StatsFragment -> "stats"
            is AppsFragment  -> "apps"
            is AboutFragment -> "about"
            else             -> "home"
        }
        outState.putString("active_fragment", tag)
    }

    private fun setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home  -> showFragment(dashboardFragment)
                R.id.nav_stats -> showFragment(statsFragment)
                R.id.nav_apps  -> showFragment(appsFragment)
                R.id.nav_about -> showFragment(aboutFragment)
            }
            true
        }
        // Default: Home
        binding.bottomNav.selectedItemId = R.id.nav_home
    }

    private fun showFragment(target: Fragment) {
        if (target == activeFragment) return
        supportFragmentManager.beginTransaction()
            .hide(activeFragment)
            .show(target)
            .commit()
        activeFragment = target
    }

    private fun registerPackageChangeReceiver() {
        // Tìm AppViewModel từ AppsFragment nếu đã tồn tại
        packageChangeReceiver = PackageChangeReceiver()
        val intentFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(packageChangeReceiver, intentFilter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(packageChangeReceiver, intentFilter)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(packageChangeReceiver)
        } catch (e: IllegalArgumentException) {
            android.util.Log.d("MainActivity", "Receiver not registered")
        }
    }
}

/**
 * BroadcastReceiver lắng nghe cài đặt/gỡ app.
 * AppsFragment tự observe AppViewModel nên chỉ cần trigger refresh ở đây.
 */
class PackageChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        // AppViewModel.refreshAppList() sẽ được gọi khi AppsFragment resume
        android.util.Log.d("PackageChangeReceiver", "Package change: ${intent?.action}")
    }
}

/**
 * ViewModel dùng chung cho deep analysis và quick analysis từ AppsFragment.
 * Giữ ở tầng Activity để sống xuyên suốt cả 2 Fragment.
 */
class MainAnalysisViewModel(application: android.app.Application) : AndroidViewModel(application) {

    private val packageManager = application.packageManager
    private val trackerAnalyzer = TrackerAnalyzer(application)
    private val policyAnalyzer = PolicyAnalyzer(application, application.packageManager)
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

    private var policyAnalyzerInitialized = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            policyAnalyzerInitialized = policyAnalyzer.initialize()
        }
    }

    fun clearQuickResult() {
        _quickAnalysisResult.postValue(null)
    }

    /** Quick Analysis — on-device, không cần backend */
    fun quickAnalyzeApp(packageName: String) {
        _isAnalyzing.postValue(true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appInfo = packageManager.getApplicationInfo(
                    packageName, android.content.pm.PackageManager.GET_META_DATA
                )
                val packageInfo = packageManager.getPackageInfo(
                    packageName, android.content.pm.PackageManager.GET_PERMISSIONS
                )
                val appName = packageManager.getApplicationLabel(appInfo).toString()
                val permissions = packageInfo.requestedPermissions?.toList() ?: emptyList()
                val result = orchestrator.analyze(packageName, appName, permissions)
                _quickAnalysisResult.postValue(result)
            } catch (e: Exception) {
                android.util.Log.e("MainAnalysisViewModel", "Quick analysis failed", e)
            } finally {
                _isAnalyzing.postValue(false)
            }
        }
    }

    /** Deep Analysis — gửi payload lên backend */
    fun analyzeApp(packageName: String) {
        _isAnalyzing.postValue(true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appInfo = packageManager.getApplicationInfo(
                    packageName, android.content.pm.PackageManager.GET_META_DATA
                )
                val packageInfo = packageManager.getPackageInfo(
                    packageName, android.content.pm.PackageManager.GET_PERMISSIONS
                )
                val appLabel = packageManager.getApplicationLabel(appInfo).toString()
                val icon = packageManager.getApplicationIcon(appInfo)
                val versionName = packageInfo.versionName ?: "Unknown"
                val versionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    packageInfo.longVersionCode.toInt()
                } else {
                    @Suppress("DEPRECATION")
                    packageInfo.versionCode
                }
                val declaredPermissions = packageInfo.requestedPermissions?.toList() ?: emptyList()
                val appData = AppInfo(
                    name = appLabel,
                    packageName = packageName,
                    icon = icon,
                    versionName = versionName,
                    versionCode = versionCode,
                    permissions = declaredPermissions
                )
                val (scanResult, permissionDetails) = kotlinx.coroutines.coroutineScope {
                    val trackerDeferred = async { trackerAnalyzer.scanPackage(packageName) }
                    val permDeferred = async {
                        appData.permissions.map { perm ->
                            val isDangerous = PermissionRiskAnalyzer.isDangerous(perm, packageManager)
                            PermissionDetail(name = perm, isDangerous = isDangerous)
                        }
                    }
                    Pair(trackerDeferred.await(), permDeferred.await())
                }

                if (!scanResult.hasFailed) {
                    val payload = PayloadBuilder.build(
                        appInfo = appData,
                        permissionDetails = permissionDetails,
                        trackerResult = scanResult,
                        packageManager = packageManager
                    )
                    val apiResult = ApiService.sendScanPayload(payload)
                    when (apiResult) {
                        is ApiService.ApiResult.Success -> {
                            try {
                                val file = java.io.File(
                                    getApplication<android.app.Application>().cacheDir,
                                    "response_${appData.packageName}.json"
                                )
                                file.writeText(apiResult.body ?: "{}")
                            } catch (e: Exception) {
                                android.util.Log.e("MainAnalysisViewModel", "Error saving response", e)
                            }
                            try {
                                val scanReport = Gson().fromJson(apiResult.body, ScanReport::class.java)
                                _scanReport.postValue(scanReport)
                            } catch (e: Exception) {
                                android.util.Log.e("MainAnalysisViewModel", "Error parsing ScanReport", e)
                            }
                        }
                        is ApiService.ApiResult.Error -> {
                            android.util.Log.e("MainAnalysisViewModel", "Backend error: ${apiResult.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("MainAnalysisViewModel", "Analysis failed", e)
            } finally {
                _isAnalyzing.postValue(false)
            }
        }
    }
}