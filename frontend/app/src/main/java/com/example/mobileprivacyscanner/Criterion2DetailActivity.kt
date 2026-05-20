package com.example.mobileprivacyscanner

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.databinding.ActivityCriterion2DetailBinding

/**
 * Criterion 2 Detail Screen: Độ Nhạy Cảm Dữ Liệu
 *
 * Receives extras:
 *  - "scan_report_json" : String (full ScanReport JSON)
 *
 * Sections:
 *  - Header: score / 30 + explanation
 *  - Sensitivity stats (High / Medium / Low counts)
 *  - Aggregated data type cards (with permission chips)
 *  - Mapped permissions accordion (optional expand)
 */
class Criterion2DetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCriterion2DetailBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCriterion2DetailBinding.inflate(layoutInflater)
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

        bindData(report.display.criterion2)
    }

    private fun bindData(c2: Criterion2Display) {
        // Score header
        binding.criterion2Score.text = getString(R.string.score_of, c2.score, 30)
        binding.criterion2Explanation.text = c2.explanation

        // Sensitivity stats
        binding.highCount.text = c2.highCount.toString()
        binding.mediumCount.text = c2.mediumCount.toString()
        binding.lowCount.text = c2.lowCount.toString()

        // Data types
        val dataTypeAdapter = DataTypeAdapter()
        binding.dataTypesRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.dataTypesRecyclerView.adapter = dataTypeAdapter
        dataTypeAdapter.submitList(c2.aggregatedDataTypes)

        // Mapped permissions accordion
        val mappedAdapter = MappedPermissionAdapter()
        binding.mappedPermissionsRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.mappedPermissionsRecyclerView.adapter = mappedAdapter
        mappedAdapter.submitList(c2.mappedPermissions)

        binding.mappedPermissionsHeader.setOnClickListener {
            val expanded = binding.mappedPermissionsRecyclerView.visibility == View.VISIBLE
            binding.mappedPermissionsRecyclerView.visibility = if (expanded) View.GONE else View.VISIBLE
            binding.mappedPermissionsToggle.text = if (expanded) "▼" else "▲"
        }
    }
}
