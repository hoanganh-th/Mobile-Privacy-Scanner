package com.example.mobileprivacyscanner

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mobileprivacyscanner.databinding.ActivityQuickAnalysisBinding
import com.google.android.material.chip.Chip
import com.google.gson.Gson

/**
 * Activity hiển thị kết quả Quick Analysis — hoàn toàn độc lập với backend.
 *
 * Nhận [QuickAnalysisResult] qua Intent extra dạng JSON.
 * Hiển thị 3 section: Policy / Permission / Tracker.
 */
class QuickAnalysisActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_JSON = QuickAnalysisResult.EXTRA_JSON
    }

    private lateinit var binding: ActivityQuickAnalysisBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQuickAnalysisBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        val json = intent.getStringExtra(EXTRA_JSON)
        if (json == null) { finish(); return }

        val result = try {
            Gson().fromJson(json, QuickAnalysisResult::class.java)
        } catch (e: Exception) {
            finish(); return
        }

        showContent(result)
    }

    // ──────────────────────────────────────────────────────────────────────────

    private fun showContent(result: QuickAnalysisResult) {
        renderHeader(result)
        renderPolicySection(result.policyResult)
        renderPermissionSection(result.permissionResult)
        renderTrackerSection(result.trackerResult)
    }

    // ── Header ────────────────────────────────────────────────────────────────

    private fun renderHeader(result: QuickAnalysisResult) {
        binding.appNameText.text     = result.appName
        binding.packageNameText.text = result.packageName
        binding.overallRiskLabel.text = result.overallRiskLevel.displayName.uppercase()

        val secs = result.totalTimeMs / 1000.0
        binding.analysisTimeText.text =
            "Hoàn thành trong %.1f giây • Phân tích trên thiết bị".format(secs)

        // Gradient header theo overall risk
        val bgDrawable = when (result.overallRiskLevel) {
            RiskLevel.HIGH   -> R.drawable.bg_score_card_red
            RiskLevel.MEDIUM -> R.drawable.bg_score_card_orange
            else             -> R.drawable.bg_score_card_green
        }
        binding.headerCard.setBackgroundResource(bgDrawable)
    }

    // ── Policy section ────────────────────────────────────────────────────────

    private fun renderPolicySection(policy: PolicyQuickResult) {
        // Risk badge
        binding.policyRiskBadge.text = policy.riskLevel.displayName.uppercase()
        applyRiskBadgeStyle(binding.policyRiskBadge, policy.riskLevel)

        // URL
        if (policy.policyUrl != null) {
            binding.policyUrlText.text = policy.policyUrl
            binding.policyUrlText.visibility = View.VISIBLE
            // Add click listener to open URL
            binding.policyUrlText.setOnClickListener {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    data = Uri.parse(policy.policyUrl)
                }
                startActivity(intent)
            }
        } else {
            binding.policyUrlText.text = "Không tìm thấy URL chính sách"
            binding.policyUrlText.visibility = View.VISIBLE
            binding.policyUrlText.setOnClickListener(null)
        }

        // Labels and Evidence
        binding.policyLabelsContainer.removeAllViews()
        if (policy.predictedLabels.isEmpty()) {
            val tv = android.widget.TextView(this).apply {
                text = if (policy.skipped) {
                    "Không xác định (Không thể tải hoặc lỗi phân tích chính sách)"
                } else {
                    "Không phát hiện thu thập dữ liệu nhạy cảm"
                }
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                textSize = 14f
            }
            binding.policyLabelsContainer.addView(tv)
        } else {
            policy.predictedLabels.forEach { (label, evidence) ->
                val itemLayout = android.widget.LinearLayout(this).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    setPadding(0, 0, 0, (12 * resources.displayMetrics.density).toInt())
                }

                val labelTv = android.widget.TextView(this).apply {
                    text = "• ${label.uppercase()}"
                    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                    textSize = 14f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                }

                val showEvidence = false // Đổi thành true nếu muốn bật lại hiển thị câu chứng minh

                val evidenceTv = android.widget.TextView(this).apply {
                    val evidenceText = if (evidence.isNotBlank()) "\"$evidence\"" else "Không có câu chứng minh cụ thể"
                    text = evidenceText
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    textSize = 13f
                    setTypeface(null, android.graphics.Typeface.ITALIC)
                    setPadding((16 * resources.displayMetrics.density).toInt(), (4 * resources.displayMetrics.density).toInt(), 0, 0)
                    visibility = if (showEvidence) android.view.View.VISIBLE else android.view.View.GONE
                }

                itemLayout.addView(labelTv)
                itemLayout.addView(evidenceTv)
                binding.policyLabelsContainer.addView(itemLayout)
            }
        }

        // Consistency Check
        if (!policy.isConsistent && policy.mismatchedPermissions.isNotEmpty()) {
            binding.consistencyLayout.visibility = View.VISIBLE
            val permsString = policy.mismatchedPermissions.map { it.substringAfterLast(".") }.joinToString(", ")
            binding.consistencyMessageText.text = "Cảnh báo: Ứng dụng yêu cầu quyền $permsString nhưng không đề cập đến nhóm quyền trong Chính sách bảo mật."
            binding.consistencyMessageText.setTextColor(ContextCompat.getColor(this, R.color.risk_high))
        } else if (policy.predictedLabels.isNotEmpty()) {
            binding.consistencyLayout.visibility = View.VISIBLE
            binding.consistencyMessageText.text = "Nhất quán với quyền ứng dụng."
            binding.consistencyMessageText.setTextColor(ContextCompat.getColor(this, R.color.risk_low))
        } else {
            binding.consistencyLayout.visibility = View.GONE
        }
    }

    // ── Permission section ────────────────────────────────────────────

    private fun renderPermissionSection(perm: PermissionQuickResult) {

        // Risk badge
        binding.permissionRiskBadge.text = perm.riskLevel.displayName.uppercase()
        applyRiskBadgeStyle(binding.permissionRiskBadge, perm.riskLevel)

        // Stats cards
        binding.totalPermissionCount.text    = perm.totalCount.toString()
        updateStatCardColor(binding.permissionsStatCard, perm.totalCount)

        // Full permission list using the same PermissionAnalysisAdapter as Criterion 1
        val adapter = PermissionAnalysisAdapter()
        binding.permissionsRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.permissionsRecyclerView.adapter = adapter
        adapter.submitList(perm.allPermissions)
    }

    // ── Tracker section ─────────────────────────────────────────────

    private fun renderTrackerSection(tracker: TrackerQuickResult) {

        // Risk badge
        binding.trackerRiskBadge.text = tracker.riskLevel.displayName.uppercase()
        applyRiskBadgeStyle(binding.trackerRiskBadge, tracker.riskLevel)

        binding.totalTrackerCount.text = tracker.totalCount.toString()
        updateStatCardColor(binding.totalTrackersStatCard, tracker.totalCount)


        if (tracker.totalCount == 0) {
            binding.noTrackerText.visibility = View.VISIBLE
            binding.trackersRecyclerView.visibility = View.GONE
        } else {
            binding.noTrackerText.visibility = View.GONE
            binding.trackersRecyclerView.visibility = View.VISIBLE

            // Full tracker list using the same TrackerAnalysisAdapter as Criterion 1
            val adapter = TrackerAnalysisAdapter()
            binding.trackersRecyclerView.layoutManager = LinearLayoutManager(this)
            binding.trackersRecyclerView.adapter = adapter
            adapter.submitList(tracker.trackerList)
        }
    }

    // ── Helpers ─────────────────────────────────────────────────────

    private fun makeChip(label: String): Chip {
        return Chip(this).apply {
            text = label
            isClickable = false
            isCheckable = false
            setChipBackgroundColorResource(R.color.primary_bg)
            setTextColor(ContextCompat.getColor(context, R.color.primary))
        }
    }

    private fun applyRiskBadgeStyle(textView: android.widget.TextView, risk: RiskLevel) {
        val (textColor, bgColor) = when (risk) {
            RiskLevel.HIGH   -> R.color.risk_high   to R.color.risk_high_bg
            RiskLevel.MEDIUM -> R.color.risk_medium to R.color.risk_medium_bg
            RiskLevel.LOW    -> R.color.risk_low    to R.color.risk_low_bg
            RiskLevel.SAFE   -> R.color.risk_low    to R.color.risk_low_bg
        }
        textView.setTextColor(ContextCompat.getColor(this, textColor))
        textView.setBackgroundColor(ContextCompat.getColor(this, bgColor))
        // Thêm padding và corner
        val hPadding = (12 * resources.displayMetrics.density).toInt() // 12dp
        textView.setPadding(hPadding, 4, hPadding, 4)
    }

    /**
     * Colors a stat card background based on count, same logic as Criterion1DetailActivity.
     */
    private fun updateStatCardColor(layout: android.view.View, count: Int) {
        val backgroundColor = when {
            count == 0  -> ContextCompat.getColor(this, R.color.safe_badge_bg)
            count <= 5  -> ContextCompat.getColor(this, R.color.severity_low_bg)
            else        -> ContextCompat.getColor(this, R.color.dangerous_badge_bg)
        }
        if (layout is androidx.cardview.widget.CardView) {
            layout.setCardBackgroundColor(backgroundColor)
        } else {
            layout.setBackgroundColor(backgroundColor)
        }
    }
}
