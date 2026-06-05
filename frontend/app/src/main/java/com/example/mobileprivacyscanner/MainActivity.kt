package com.example.mobileprivacyscanner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.databinding.ActivityMainBinding
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Main Activity - displays list of installed applications
 *
 * This activity uses MVVM architecture with AppViewModel to load and manage
 * the list of installed apps. Users can tap on any app to view its details or
 * tap "Analyze" button to start analysis.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: AppViewModel by viewModels()
    private val analysisViewModel: MainAnalysisViewModel by viewModels()
    private lateinit var appAdapter: AppAdapter
    
    private lateinit var packageChangeReceiver: PackageChangeReceiver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        
        // Setup toolbar
        setSupportActionBar(binding.toolbar)
        binding.toolbar.title = getString(R.string.installed_apps)
        
        // Setup RecyclerView
        setupRecyclerView()
        
        // Observe app list from ViewModel
        observeAppList()
        observeLoadingState()
        observeError()
        observeAnalysisResult()
        
        // Register broadcast receiver to listen for app installations/uninstallations
        registerPackageChangeReceiver()
     }
     
     override fun onDestroy() {
         super.onDestroy()
         // Unregister the broadcast receiver to prevent memory leaks
         try {
             unregisterReceiver(packageChangeReceiver)
         } catch (e: IllegalArgumentException) {
             // Receiver was not registered, ignore
             android.util.Log.d("MainActivity", "Receiver was not registered")
         }
     }
     
     /**
      * Register BroadcastReceiver to listen for package installation/uninstallation
      */
     private fun registerPackageChangeReceiver() {
         packageChangeReceiver = PackageChangeReceiver(viewModel)
         val intentFilter = IntentFilter().apply {
             addAction(Intent.ACTION_PACKAGE_ADDED)
             addAction(Intent.ACTION_PACKAGE_REMOVED)
             addDataScheme("package")
         }
         
         if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
             registerReceiver(packageChangeReceiver, intentFilter, Context.RECEIVER_EXPORTED)
         } else {
             registerReceiver(packageChangeReceiver, intentFilter)
         }
     }

     /**
      * Setup the RecyclerView with adapter and layout manager
      */
     private fun setupRecyclerView() {
         appAdapter = AppAdapter(
             onItemClick = { packageName ->
                 // Handle app item click - disabled app detail view
             },
             onAnalyzeClick = { packageName ->
                // Deep analysis — gửi lên backend
                analysisViewModel.analyzeApp(packageName)
             },
             onQuickAnalyzeClick = { packageName ->
                // Quick analysis — chạy on-device, không cần backend
                analysisViewModel.quickAnalyzeApp(packageName)
             }
        )
        
        binding.appsRecyclerView.apply {
            adapter = appAdapter
            layoutManager = LinearLayoutManager(this@MainActivity)
        }
    }

    /**
     * Observe the app list from ViewModel and update the adapter
     */
    private fun observeAppList() {
        viewModel.appList.observe(this) { apps ->
            if (apps.isEmpty()) {
                binding.noAppsText.visibility = View.VISIBLE
                binding.appsRecyclerView.visibility = View.GONE
            } else {
                binding.noAppsText.visibility = View.GONE
                binding.appsRecyclerView.visibility = View.VISIBLE
                appAdapter.submitList(apps)
            }
        }
    }

    /**
     * Observe loading state and show/hide progress bar
     */
    private fun observeLoadingState() {
        viewModel.isLoading.observe(this) { isLoading ->
            binding.loadingProgressBar.visibility = if (isLoading) {
                View.VISIBLE
            } else {
                View.GONE
            }
        }
    }

    /**
     * Observe error messages
     */
    private fun observeError() {
        viewModel.error.observe(this) { errorMessage ->
            // For now, just log the error. In a production app, show to user
            android.util.Log.e("MainActivity", errorMessage)
        }
    }

    /**
     * Observe analysis result and navigate to AnalysisResultActivity
     */
    private fun observeAnalysisResult() {
        analysisViewModel.scanReport.observe(this) { report ->
            report ?: return@observe
            val json = Gson().toJson(report)
            val intent = Intent(this, AnalysisResultActivity::class.java)
            intent.putExtra(AnalysisResultActivity.EXTRA_SCAN_REPORT_JSON, json)
            startActivity(intent)
        }

        // Observe Quick Analysis result → navigate to QuickAnalysisActivity
        analysisViewModel.quickAnalysisResult.observe(this) { result ->
            result ?: return@observe
            val json = Gson().toJson(result)
            val intent = Intent(this, QuickAnalysisActivity::class.java)
            intent.putExtra(QuickAnalysisResult.EXTRA_JSON, json)
            startActivity(intent)
            // Reset để tránh re-navigate khi quay lại
            analysisViewModel.clearQuickResult()
        }
    }
}

/**
 * BroadcastReceiver for listening to package installation and uninstallation events
 * 
 * Automatically refreshes the app list when new apps are installed or uninstalled
 */
class PackageChangeReceiver(private val viewModel: AppViewModel) : BroadcastReceiver() {
    
    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent == null) return
        
        val action = intent.action
        val packageName = intent.data?.schemeSpecificPart
        
        when (action) {
            Intent.ACTION_PACKAGE_ADDED -> {
                android.util.Log.d("PackageChangeReceiver", "App installed: $packageName")
                viewModel.refreshAppList()
            }
            Intent.ACTION_PACKAGE_REMOVED -> {
                android.util.Log.d("PackageChangeReceiver", "App uninstalled: $packageName")
                viewModel.refreshAppList()
            }
        }
    }
}

/**
 * ViewModel for handling app analysis from MainActivity
 *
 * Handles scanner analysis when user clicks the "Analyze" button on an app item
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

    private var policyAnalyzerInitialized = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            policyAnalyzerInitialized = policyAnalyzer.initialize()
            android.util.Log.d("MainAnalysisViewModel",
                if (policyAnalyzerInitialized) "Policy analyzer initialized"
                else "Policy analyzer initialization failed"
            )
        }
    }

    /** Reset Quick Analysis result sau khi đã navigate */
    fun clearQuickResult() {
        _quickAnalysisResult.postValue(null)
    }

    /**
     * Quick Analysis — chạy hoàn toàn on-device, không cần backend.
     * Kết quả được post vào [quickAnalysisResult] LiveData.
     */
    fun quickAnalyzeApp(packageName: String) {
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
            }
        }
    }

    /**
     * Deep Analysis — gửi payload lên backend để phân tích đầy đủ.
     */
    fun analyzeApp(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Load app info
                val appInfo = packageManager.getApplicationInfo(
                    packageName,
                    android.content.pm.PackageManager.GET_META_DATA
                )
                val packageInfo = packageManager.getPackageInfo(
                    packageName,
                    android.content.pm.PackageManager.GET_PERMISSIONS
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

                // Scan trackers
                val scanResult = trackerAnalyzer.scanPackage(packageName)

                // Quick policy analysis using ONNX model (if initialized)
                val quickPolicyAnalysis = if (policyAnalyzerInitialized) {
                    android.util.Log.d("MainAnalysisViewModel", "Running quick policy analysis...")
                    policyAnalyzer.analyzePolicy(packageName, declaredPermissions, scanResult.trackers)
                } else {
                    android.util.Log.w("MainAnalysisViewModel", "Policy analyzer not initialized, skipping quick analysis")
                    QuickPolicyAnalysis(packageName, emptyList(), 0.0, 0L)
                }
                
                android.util.Log.d("MainAnalysisViewModel", "Quick policy analysis completed in ${quickPolicyAnalysis.analysisTime}ms")
                android.util.Log.d("MainAnalysisViewModel", "Predicted labels: ${quickPolicyAnalysis.predictedLabels}")

                // Build permission details
                val permissionDetails = appData.permissions.map { perm ->
                    try {
                        val permInfo = packageManager.getPermissionInfo(perm, 0)
                        @Suppress("DEPRECATION")
                        val isDangerous =
                            (permInfo.protectionLevel and android.content.pm.PermissionInfo.PROTECTION_MASK_BASE) ==
                                    android.content.pm.PermissionInfo.PROTECTION_DANGEROUS
                        PermissionDetail(name = perm, isDangerous = isDangerous)
                    } catch (e: Exception) {
                        PermissionDetail(name = perm, isDangerous = false)
                    }
                }

                // Send to backend
                if (!scanResult.hasFailed) {
                    val payload = PayloadBuilder.build(
                        appInfo = appData,
                        permissionDetails = permissionDetails,
                        trackerResult = scanResult,
                        packageManager = packageManager
                    )

                    val jsonPayload = ApiService.toJson(payload)
                    android.util.Log.d("MainAnalysisViewModel", "Sending payload: $jsonPayload")

                    // Save payload to cache
                    try {
                        val file = java.io.File(getApplication<android.app.Application>().cacheDir, "payload_${appData.packageName}.json")
                        file.writeText(jsonPayload)
                        android.util.Log.d("MainAnalysisViewModel", "Saved payload to: ${file.absolutePath}")
                    } catch (e: Exception) {
                        android.util.Log.e("MainAnalysisViewModel", "Error saving payload", e)
                    }

                    // Send to API
                    val apiResult = ApiService.sendScanPayload(payload)
                    when (apiResult) {
                        is ApiService.ApiResult.Success -> {
                            android.util.Log.d("MainAnalysisViewModel", "Backend response: ${apiResult.body}")
                            try {
                                val file = java.io.File(getApplication<android.app.Application>().cacheDir, "response_${appData.packageName}.json")
                                file.writeText(apiResult.body ?: "{}")
                                android.util.Log.d("MainAnalysisViewModel", "Saved response to: ${file.absolutePath}")
                            } catch (e: Exception) {
                                android.util.Log.e("MainAnalysisViewModel", "Error saving response", e)
                            }

                            // Parse ScanReport
                            try {
                                val scanReport = com.google.gson.Gson()
                                    .fromJson(apiResult.body, ScanReport::class.java)
                                _scanReport.postValue(scanReport)
                            } catch (e: Exception) {
                                android.util.Log.e("MainAnalysisViewModel", "Error parsing ScanReport", e)
                            }
                        }
                        is ApiService.ApiResult.Error -> {
                            android.util.Log.e("MainAnalysisViewModel", "Backend error: ${apiResult.message}")
                        }
                    }
                } else {
                    android.util.Log.e("MainAnalysisViewModel", "Tracker scan failed: ${scanResult.error}")
                }
            } catch (e: Exception) {
                android.util.Log.e("MainAnalysisViewModel", "Analysis failed", e)
            }
        }
    }
}