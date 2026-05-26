package com.example.mobileprivacyscanner

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.databinding.ActivityCriterion3DetailBinding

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
 *  - Extracted data chips (all labels with mentioned/not-mentioned state)
 *  - Permission-Policy Consistency list (detected=true labels only)
 */
class Criterion3DetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCriterion3DetailBinding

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

        bindData(report.display.criterion3)
    }

    private fun bindData(c3: Criterion3Display) {
        // Score header
        binding.criterion3Score.text = getString(R.string.score_of, c3.score, 40)
        binding.criterion3Explanation.text = c3.explanation

        // Policy status banner
        if (c3.policyAvailable) {
            binding.policyFoundBanner.visibility = View.VISIBLE
            binding.policyNotFoundBanner.visibility = View.GONE
            val url = c3.policyUrl
            if (!url.isNullOrBlank()) {
                binding.policyUrlButton.setOnClickListener {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (e: Exception) { /* ignore */ }
                }
            } else {
                binding.policyUrlButton.visibility = View.GONE
            }
        } else {
            binding.policyFoundBanner.visibility = View.GONE
            binding.policyNotFoundBanner.visibility = View.VISIBLE
            binding.policyErrorText.text = c3.policyError ?: "Không tìm thấy chính sách bảo mật."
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

        // Extracted data chips (all labels, chip style based on policyStatus)
        buildExtractedDataChips(c3.labels)

        // Permission-Policy Consistency list: only detected=true labels
        val detectedLabels = c3.labels.filter { it.detected }
        val adapter = ConsistencyLabelAdapter()
        binding.consistencyLabelsRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.consistencyLabelsRecyclerView.adapter = adapter
        adapter.submitList(detectedLabels)
    }

    /**
     * Builds the extracted data chip grid showing ALL labels.
     * - detected=true → light blue bg + blue check icon (mentioned in policy)
     * - detected=false → gray bg + gray X icon (NOT mentioned in policy)
     *
     * Chips are laid out in rows of up to [CHIPS_PER_ROW] to simulate wrapping.
     * ALL chips are always displayed, including those with detected=false.
     */
    private fun buildExtractedDataChips(labels: List<ConsistencyLabel>) {
        val container = binding.extractedDataChipsContainer
        container.removeAllViews()
        
        // Display all labels as chips - even if empty, the section stays visible
        if (labels.isEmpty()) {
            return
        }

        val inflater = LayoutInflater.from(this)
        val chipsPerRow = 3

        // Build rows showing ALL labels regardless of detected status
        labels.chunked(chipsPerRow).forEach { rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            // Add all items to row, both detected=true and detected=false will be shown
            rowItems.forEach { label ->
                val isDetected = label.detected

                val chip = inflater.inflate(R.layout.item_extracted_data_chip, row, false)
                val chipIcon = chip.findViewById<ImageView>(R.id.chipIcon)
                val chipLabel = chip.findViewById<TextView>(R.id.chipLabel)

                chipLabel.text = label.labelName

                if (isDetected) {
                    // Data type was detected/mentioned in privacy policy
                    chip.setBackgroundResource(R.drawable.bg_chip_mentioned)
                    chipIcon.setImageResource(R.drawable.ic_check_blue)
                    chipLabel.setTextColor(ContextCompat.getColor(this, R.color.accent_blue))
                } else {
                    // Data type was NOT detected/not mentioned in privacy policy (still shown)
                    chip.setBackgroundResource(R.drawable.bg_chip_unmentioned)
                    chipIcon.setImageResource(R.drawable.ic_close_gray)
                    chipLabel.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
                }

                val chipParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
                chip.layoutParams = chipParams
                row.addView(chip)
            }

            // Fill remaining slots in the last row with invisible spacers
            val remaining = chipsPerRow - rowItems.size
            repeat(remaining) {
                val spacer = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                }
                row.addView(spacer)
            }

            container.addView(row)
        }
    }
}
