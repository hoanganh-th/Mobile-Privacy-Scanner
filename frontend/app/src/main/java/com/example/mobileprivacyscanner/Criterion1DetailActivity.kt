package com.example.mobileprivacyscanner

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.databinding.ActivityCriterion1DetailBinding

/**
 * Criterion 1 Detail Screen: Mật Độ Quyền & Tracker
 *
 * Receives extras:
 *  - "scan_report_json" : String (full ScanReport JSON)
 *
 * Sections:
 *  - Header: score / 30 + explanation
 *  - Permission stats (total vs dangerous counts)
 *  - Permission list with dangerous badges
 *  - Tracker accordion list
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

        bindData(report.display.criterion1)
    }

    private fun bindData(c1: Criterion1Display) {
        // Score header
        binding.criterion1Score.text = getString(R.string.score_of, c1.score, 30)
        binding.criterion1Explanation.text = c1.explanation

        // Permission scores + stats
        binding.permissionScoreLabel.text = getString(R.string.permission_score_label, c1.permissionScore)
        binding.totalPermissionsCount.text = c1.totalPermissions.toString()
        binding.dangerousPermissionsCount.text = c1.dangerousPermissions.toString()

        // Permissions list
        val permAdapter = PermissionAnalysisAdapter()
        binding.permissionsRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.permissionsRecyclerView.adapter = permAdapter
        permAdapter.submitList(c1.permissionList)

        // Tracker score label
        binding.trackerScoreLabel.text = getString(R.string.tracker_score_label, c1.trackerScore)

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
}
