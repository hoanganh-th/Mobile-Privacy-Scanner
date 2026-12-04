package com.example.mobileprivacyscanner.ui.result

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.ui.util.AnalysisUiUtils
import com.example.mobileprivacyscanner.ui.adapter.CriteriaAdapter
import com.example.mobileprivacyscanner.data.CriteriaSummary
import com.example.mobileprivacyscanner.data.ScanReport
import com.example.mobileprivacyscanner.databinding.ActivityAnalysisResultBinding

/**
 * Dashboard / Overview screen shown after the backend returns a ScanReport.
 *
 * Receives extras:
 *  - "scan_report_json" : String (JSON of the full ScanReport)
 *
 * Shows:
 *  1. Gradient header card with total risk score + risk level + risk description
 *  2. List of 3 criteria summary cards → tap → corresponding detail Activity
 */
class AnalysisResultActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SCAN_REPORT_JSON = "scan_report_json"
    }

    private lateinit var binding: ActivityAnalysisResultBinding
    private var scanReport: ScanReport? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAnalysisResultBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        val json = intent.getStringExtra(EXTRA_SCAN_REPORT_JSON)
        if (json == null) {
            finish()
            return
        }

        try {
            scanReport = com.google.gson.Gson().fromJson(json, ScanReport::class.java)
        } catch (e: Exception) {
            finish()
            return
        }

        scanReport?.let { report ->
            showContent(report)
        }
    }

    private fun showContent(report: ScanReport) {
        val display = report.display
        val score = report.score

        // ── Score Card ──
        binding.appNameText.text = report.appName
        binding.packageNameText.text = report.packageName
        binding.totalScoreText.text = AnalysisUiUtils.formatScore(score.totalScore)
        binding.riskLevelBadge.text = score.riskLevel.uppercase()
        binding.riskDescriptionText.text = display.riskDescription
        binding.overallExplanationText.text = display.overallExplanation
        binding.scoreProgressBar.progress = score.totalScore.toInt()

        // Apply gradient based on risk level
        binding.scoreCard.setBackgroundResource(
            AnalysisUiUtils.getRiskScoreCardDrawable(score.riskLevel)
        )

        // ── Criteria RecyclerView ──
        val adapter = CriteriaAdapter { criterion ->
            navigateToCriterionDetail(criterion, report)
        }
        binding.criteriaRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.criteriaRecyclerView.adapter = adapter
        adapter.submitList(display.criteria)
    }

    private fun navigateToCriterionDetail(criterion: CriteriaSummary, report: ScanReport) {
        val json = com.google.gson.Gson().toJson(report)
        val intent = when (criterion.id) {
            "criterion_1" -> Intent(this, Criterion1DetailActivity::class.java)
            "criterion_2" -> Intent(this, Criterion2DetailActivity::class.java)
            "criterion_3" -> Intent(this, Criterion3DetailActivity::class.java)
            else -> return
        }
        intent.putExtra(EXTRA_SCAN_REPORT_JSON, json)
        startActivity(intent)
    }
}
