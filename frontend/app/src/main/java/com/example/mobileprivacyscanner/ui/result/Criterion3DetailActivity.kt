package com.example.mobileprivacyscanner.ui.result

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.ui.adapter.ConsistencyLabelAdapter
import com.example.mobileprivacyscanner.data.Criterion3Display
import com.example.mobileprivacyscanner.R
import com.example.mobileprivacyscanner.data.ScanReport
import com.example.mobileprivacyscanner.databinding.ActivityCriterion3DetailBinding
import com.example.mobileprivacyscanner.ui.util.AnalysisUiUtils

/**
 * Criterion 3 Detail Screen: Nhất Quán Chính Sách
 *
 * Receives extras:
 *  - "scan_report_json" : String (full ScanReport JSON)
 *
 * Sections:
 *  - Header: score / 40 + explanation
 *  - Policy status banner (found or not found)
 *  - Findings summary (4 severity buckets + match stats)
 *  - Permission-Policy Consistency list:
 *      + detected=true labels
 *      + detected=false labels that still have permissionFindings or a consistency value
 */
class Criterion3DetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCriterion3DetailBinding
    private var appPackageName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCriterion3DetailBinding.inflate(layoutInflater)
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

        appPackageName = report.packageName
        bindData(report.display.criterion3)
    }

    private fun bindData(c3: Criterion3Display) {
        // Score header
        binding.criterion3Score.text = getString(R.string.score_of, AnalysisUiUtils.formatScore(c3.score), 40)
        binding.criterion3Explanation.text = c3.explanation

        // Quản lý hiển thị Banner URL ở trên cùng
        val url = c3.policyUrl
        if (!url.isNullOrBlank()) {
            binding.policyFoundBanner.visibility = View.VISIBLE
            binding.policyNotFoundBanner.visibility = View.GONE
            binding.policyUrlButton.setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: Exception) { /* ignore */ }
            }
        } else {
            binding.policyFoundBanner.visibility = View.GONE
            binding.policyNotFoundBanner.visibility = View.VISIBLE
        }

        // Findings summary counts
        binding.highFindings.text = c3.highFindings.toString()
        binding.mediumFindings.text = c3.mediumFindings.toString()
        binding.lowFindings.text = c3.lowFindings.toString()
        binding.noneFindings.text = c3.noneFindings.toString()

        // Match stats row
        binding.matchedText.text = getString(R.string.matched_label, c3.matched)
        binding.partialText.text = getString(R.string.partial_label, c3.partial)
        binding.mismatchedText.text = getString(R.string.mismatched_label, c3.mismatched)

        // Permission-Policy Consistency list:
        if (c3.policyAvailable) {
            binding.consistencyErrorContainer.visibility = View.GONE
            binding.consistencyLabelsRecyclerView.visibility = View.VISIBLE
            
            // Show labels that are detected=true, OR labels that are not detected but still have
            // permission findings or a consistency analysis result available.
            val labelsForConsistency = c3.labels.filter { label ->
                label.detected ||
                label.permissionFindings.isNotEmpty() ||
                !label.consistency.isNullOrBlank()
            }
            val adapter = ConsistencyLabelAdapter(appPackageName)
            binding.consistencyLabelsRecyclerView.layoutManager = LinearLayoutManager(this)
            binding.consistencyLabelsRecyclerView.adapter = adapter
            adapter.submitList(labelsForConsistency)
        } else {
            binding.consistencyLabelsRecyclerView.visibility = View.GONE
            binding.consistencyErrorContainer.visibility = View.VISIBLE
            binding.consistencyErrorText.text = c3.policyError ?: "Không có thông tin chi tiết."
        }
    }

}
