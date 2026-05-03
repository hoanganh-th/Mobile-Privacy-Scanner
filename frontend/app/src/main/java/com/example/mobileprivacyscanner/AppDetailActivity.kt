package com.example.mobileprivacyscanner

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.databinding.ActivityAppDetailBinding

/**
 * Activity that displays detailed information about a specific application
 * Shows basic app info (name, package, version) and declared permissions
 *
 * Receives package name via Intent extras with key "package_name"
 */
class AppDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAppDetailBinding
    private val viewModel: AppDetailViewModel by viewModels()
    private lateinit var permissionsAdapter: PermissionsAdapter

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
        
        // Setup permissions RecyclerView
        setupPermissionsRecyclerView()
        
        // Get package name from intent
        val packageName = intent.getStringExtra("package_name")
        if (packageName != null) {
            viewModel.loadAppDetails(packageName)
        }
        
        // Observe app details
        observeAppDetails()
        observePermissions()
        observeLoadingState()
    }

    /**
     * Setup the RecyclerView for displaying permissions
     */
    private fun setupPermissionsRecyclerView() {
        permissionsAdapter = PermissionsAdapter()
        binding.permissionsRecyclerView.apply {
            adapter = permissionsAdapter
            layoutManager = LinearLayoutManager(this@AppDetailActivity)
        }
    }

    /**
     * Observe app details and update UI
     */
    private fun observeAppDetails() {
        viewModel.appDetails.observe(this) { appInfo ->
            appInfo?.let {
                // Set app icon
                binding.appIconDetail.setImageDrawable(it.icon)
                
                // Set basic information
                binding.appNameValue.text = it.name
                binding.packageNameValue.text = it.packageName
                binding.versionNameValue.text = it.versionName
                binding.versionCodeValue.text = it.versionCode.toString()
            }
        }
    }

    /**
     * Observe permissions list and update adapter
     */
    private fun observePermissions() {
        viewModel.permissions.observe(this) { permissions ->
            android.util.Log.d("APK_PARSER", "observer received: ${permissions.size}") // thêm dòng này
            if (permissions.isEmpty()) {
                binding.noPermissionsText.visibility = android.view.View.VISIBLE
                binding.permissionsRecyclerView.visibility = android.view.View.GONE
            } else {
                binding.noPermissionsText.visibility = android.view.View.GONE
                binding.permissionsRecyclerView.visibility = android.view.View.VISIBLE
                permissionsAdapter.submitList(permissions)
            }
        }
    }

    /**
     * Observe loading state
     */
    private fun observeLoadingState() {
        viewModel.isLoading.observe(this) { isLoading ->
            binding.loadingProgressBar.visibility = if (isLoading) {
                android.view.View.VISIBLE
            } else {
                android.view.View.GONE
            }
        }
    }
}

