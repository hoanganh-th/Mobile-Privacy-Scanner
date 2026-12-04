package com.example.mobileprivacyscanner.ui.result

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.data.Criterion1Display
import com.example.mobileprivacyscanner.data.Criterion2Display
import com.example.mobileprivacyscanner.ui.adapter.PermissionAnalysisAdapter
import com.example.mobileprivacyscanner.R
import com.example.mobileprivacyscanner.data.ScanReport
import com.example.mobileprivacyscanner.ui.adapter.TrackerAnalysisAdapter
import com.example.mobileprivacyscanner.databinding.ActivityCriterion1DetailBinding
import com.example.mobileprivacyscanner.ui.util.AnalysisUiUtils

/**
 * Criterion 1 Detail Screen: Mật Độ Quyền & Tracker
 *
 * Receives extras:
 *  - "scan_report_json" : String (full ScanReport JSON)
 *
 * Sections:
 *  - Header: score / 30 + explanation
 *  - Permission stats (total vs dangerous counts) with color-coded backgrounds
 *  - Permission list with dangerous badges (dangerous first)
 *  - Tracker accordion list with stats
 */
class Criterion1DetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCriterion1DetailBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCriterion1DetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        val json = intent.getStringExtra(AnalysisResultActivity.EXTRA_SCAN_REPORT_JSON) ?: run {
            finish(); return
        }

        val report = try {
            com.google.gson.Gson().fromJson(json, ScanReport::class.java)
        } catch (e: Exception) {
            finish(); return
        }

        bindData(report.display.criterion1, report.display.criterion2)
    }

    private fun bindData(c1: Criterion1Display, c2: Criterion2Display) {
        // Score header
        binding.criterion1Score.text = getString(R.string.score_of, AnalysisUiUtils.formatScore(c1.score), 30)
        binding.criterion1Explanation.text = c1.explanation

        // Combined statistics - Permission count
        binding.totalPermissionsCount.text = c1.totalPermissions.toString()
        updateStatCardColor(binding.permissionsStatCard, c1.totalPermissions)

        // Combined statistics - Tracker count
        binding.totalTrackersCount.text = c1.trackers.size.toString()
        updateStatCardColor(binding.totalTrackersStatCard, c1.trackers.size)

        // Create map of permission name -> description from criterion_2 mapped_permissions
        val descriptionMap = c2.mappedPermissions.associate { it.permission to it.description }

        // Permissions list (sorted with dangerous first)
        // Merge descriptions from criterion_2 mapped_permissions
        val permissionsWithDescriptions = c1.permissionList.map { permission ->
            val description = descriptionMap[permission.name]
            permission.copy(description = description)
        }
        
        val sortedPermissions = permissionsWithDescriptions.sortedByDescending { it.isDangerous }
        val permAdapter = PermissionAnalysisAdapter()
        binding.permissionsRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.permissionsRecyclerView.adapter = permAdapter
        permAdapter.submitList(sortedPermissions)

        // Trackers list
        if (c1.trackers.isEmpty()) {
            binding.noTrackersText.visibility = View.VISIBLE
            binding.trackersRecyclerView.visibility = View.GONE
        } else {
            binding.noTrackersText.visibility = View.GONE
            binding.trackersRecyclerView.visibility = View.VISIBLE
            val trackerAdapter = TrackerAnalysisAdapter()
            binding.trackersRecyclerView.layoutManager = LinearLayoutManager(this)
            binding.trackersRecyclerView.adapter = trackerAdapter
            trackerAdapter.submitList(c1.trackers)
        }
    }

    /**
     * Updates stat card background color based on count:
     * - 0: Green (safe)
     * - 1-5: Yellow (warning)
     * - >5: Red (danger)
     */
    private fun updateStatCardColor(layout: View, count: Int) {
        val backgroundColor = when {
            count == 0 -> ContextCompat.getColor(this, R.color.safe_badge_bg)
            count <= 5 -> ContextCompat.getColor(this, R.color.severity_low_bg)
            else -> ContextCompat.getColor(this, R.color.dangerous_badge_bg)
        }
        if (layout is androidx.cardview.widget.CardView) {
            layout.setCardBackgroundColor(backgroundColor)
        } else {
            layout.setBackgroundColor(backgroundColor)
        }
    }
}
