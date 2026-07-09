package com.example.mobileprivacyscanner.ui.main

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.example.mobileprivacyscanner.ui.fragment.AboutFragment
import com.example.mobileprivacyscanner.ui.fragment.AppsFragment
import com.example.mobileprivacyscanner.ui.fragment.DashboardFragment
import com.example.mobileprivacyscanner.R
import com.example.mobileprivacyscanner.ui.fragment.StatsFragment
import com.example.mobileprivacyscanner.databinding.ActivityMainBinding

// MainActivity — container chính, quản lý Bottom Navigation.
// Chỉ chịu trách nhiệm: điều hướng Fragment + đăng ký PackageChangeReceiver.
// Business logic phân tích đã được tách vào MainAnalysisViewModel.kt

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
            is AppsFragment -> "apps"
            is AboutFragment -> "about"
            else             -> "home"
        }
        outState.putString("active_fragment", tag)
    }

    private fun setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> showFragment(dashboardFragment)
                R.id.nav_stats -> showFragment(statsFragment)
                R.id.nav_apps -> showFragment(appsFragment)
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
        android.util.Log.d("PackageChangeReceiver", "Package change: ${intent?.action}")
    }
}