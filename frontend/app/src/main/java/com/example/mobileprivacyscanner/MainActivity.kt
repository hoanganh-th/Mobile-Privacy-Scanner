package com.example.mobileprivacyscanner

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.databinding.ActivityMainBinding

/**
 * Main Activity - displays list of installed applications
 *
 * This activity uses MVVM architecture with AppViewModel to load and manage
 * the list of installed apps. Users can tap on any app to view its details.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: AppViewModel by viewModels()
    private lateinit var appAdapter: AppAdapter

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
    }

    /**
     * Setup the RecyclerView with adapter and layout manager
     */
    private fun setupRecyclerView() {
        appAdapter = AppAdapter { packageName ->
            // Handle app item click - navigate to detail activity
            val intent = Intent(this, AppDetailActivity::class.java).apply {
                putExtra("package_name", packageName)
            }
            startActivity(intent)
        }
        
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
}