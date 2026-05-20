package com.example.mobileprivacyscanner

import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.databinding.ActivityAppDetailBinding

/**
 * Activity that displays detailed information about a specific application.
 *
 * Shows three sections:
 *  1. Basic Info  – name, package, version
 *  2. Permissions – all declared Android permissions with dangerous flag
 *  3. Trackers    – detected third-party tracker SDKs found via DEX analysis
 *
 * Receives package name via Intent extras with key "package_name"
 */
class AppDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAppDetailBinding
    private val viewModel: AppDetailViewModel by viewModels()
    private lateinit var permissionsAdapter: PermissionsAdapter
    private lateinit var trackersAdapter: TrackersAdapter

    /** Package name passed from MainActivity */
    private var currentPackageName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityAppDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Setup toolbar with back navigation
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // Setup RecyclerViews
        setupPermissionsRecyclerView()
        setupTrackersRecyclerView()

        // Retry button – re-triggers only the scan phase
        binding.trackerRetryButton.setOnClickListener {
            currentPackageName?.let { pkg ->
                binding.trackerRetryButton.visibility = View.GONE
                viewModel.scanTrackers(pkg)
            }
        }

        // Get package name from intent and start loading
        currentPackageName = intent.getStringExtra("package_name")
        if (currentPackageName != null) {
            viewModel.loadAppDetails(currentPackageName!!)
        }

        // Observe all LiveData streams
        observeAppDetails()
        observePermissions()
        observeLoadingState()
        observeTrackerScan()
        observeScanReport()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Setup helpers
    // ─────────────────────────────────────────────────────────────────────────

    private fun setupPermissionsRecyclerView() {
        permissionsAdapter = PermissionsAdapter()
        binding.permissionsRecyclerView.apply {
            adapter = permissionsAdapter
            layoutManager = LinearLayoutManager(this@AppDetailActivity)
        }
    }

    private fun setupTrackersRecyclerView() {
        trackersAdapter = TrackersAdapter()
        binding.trackersRecyclerView.apply {
            adapter = trackersAdapter
            layoutManager = LinearLayoutManager(this@AppDetailActivity)
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Observers
    // ─────────────────────────────────────────────────────────────────────────

    private fun observeAppDetails() {
        viewModel.appDetails.observe(this) { appInfo ->
            appInfo?.let {
                binding.appIconDetail.setImageDrawable(it.icon)
                binding.appNameValue.text = it.name
                binding.packageNameValue.text = it.packageName
                binding.versionNameValue.text = it.versionName
                binding.versionCodeValue.text = it.versionCode.toString()
            }
        }
    }

    private fun observePermissions() {
        viewModel.permissionDetails.observe(this) { permissions ->
            if (permissions.isEmpty()) {
                binding.noPermissionsText.visibility = View.VISIBLE
                binding.permissionsRecyclerView.visibility = View.GONE
            } else {
                binding.noPermissionsText.visibility = View.GONE
                binding.permissionsRecyclerView.visibility = View.VISIBLE
                permissionsAdapter.submitList(permissions)
            }
        }
    }

    private fun observeLoadingState() {
        viewModel.isLoading.observe(this) { isLoading ->
            binding.loadingProgressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
        }
    }

    /**
     * Drives the Tracker Analysis section UI state machine:
     *
     * | isScanning | trackerScanResult | UI state                            |
     * |------------|-------------------|-------------------------------------|
     * | true       | any               | spinner visible, status "scanning…" |
     * | false      | null              | idle (waiting for first scan)       |
     * | false      | result, no error  | list / "no trackers" message        |
     * | false      | result, error     | error text + Retry button           |
     */
    private fun observeTrackerScan() {
        viewModel.isScanning.observe(this) { isScanning ->
            binding.trackerScanProgressBar.visibility = if (isScanning) View.VISIBLE else View.GONE
            if (isScanning) {
                binding.trackerStatusText.text = getString(R.string.trackers_scanning)
                binding.trackerStatusText.visibility = View.VISIBLE
                binding.trackersRecyclerView.visibility = View.GONE
                binding.trackerRetryButton.visibility = View.GONE
            }
        }

        viewModel.trackerScanResult.observe(this) { result ->
            result ?: return@observe   // null = scan not yet started

            binding.trackerScanProgressBar.visibility = View.GONE

            when {
                result.hasFailed -> {
                    // Show error + Retry
                    binding.trackerStatusText.text =
                        getString(R.string.trackers_scan_error, result.error)
                    binding.trackerStatusText.visibility = View.VISIBLE
                    binding.trackerRetryButton.visibility = View.VISIBLE
                    binding.trackersRecyclerView.visibility = View.GONE
                }

                result.isClean -> {
                    // No trackers found
                    binding.trackerStatusText.text = getString(R.string.trackers_none_found)
                    binding.trackerStatusText.visibility = View.VISIBLE
                    binding.trackerRetryButton.visibility = View.GONE
                    binding.trackersRecyclerView.visibility = View.GONE
                }

                else -> {
                    // Trackers detected
                    val count = result.trackers.size
                    binding.trackerStatusText.text =
                        getString(R.string.trackers_found, count)
                    binding.trackerStatusText.visibility = View.VISIBLE
                    binding.trackerRetryButton.visibility = View.GONE
                    trackersAdapter.submitList(result.trackers)
                    binding.trackersRecyclerView.visibility = View.VISIBLE
                }
            }
        }
    }

    /**
     * Observes the parsed ScanReport from the backend and launches AnalysisResultActivity.
     */
    private fun observeScanReport() {
        viewModel.scanReport.observe(this) { report ->
            report ?: return@observe
            val json = com.google.gson.Gson().toJson(report)
            val intent = android.content.Intent(this, AnalysisResultActivity::class.java)
            intent.putExtra(AnalysisResultActivity.EXTRA_SCAN_REPORT_JSON, json)
            startActivity(intent)
        }
    }
}
