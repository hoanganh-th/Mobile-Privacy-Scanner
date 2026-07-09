package com.example.mobileprivacyscanner.ui.adapter

import android.app.AlertDialog
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.ui.util.AnalysisUiUtils
import com.example.mobileprivacyscanner.data.ConsistencyLabel
import com.example.mobileprivacyscanner.repository.EvidenceFeedbackManager
import com.example.mobileprivacyscanner.R

/**
 * Adapter for consistency label cards in Criterion 3 detail screen.
 * Only shows labels where detected = true (Permission-Policy Consistency section).
 * Renders both permission_level and label_fallback analysis modes.
 *
 * Mỗi bằng chứng từ chính sách được render bằng item_evidence_with_feedback.xml
 * cho phép người dùng like/dislike từng câu. Dislike bắt buộc nhập lý do;
 * hệ thống ghi lại vào file CSV qua EvidenceFeedbackManager.
 */
class ConsistencyLabelAdapter(
    /** Package name của ứng dụng đang phân tích (dùng để ghi CSV) */
    private val appPackageName: String = ""
) : ListAdapter<ConsistencyLabel, ConsistencyLabelAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<ConsistencyLabel>() {
            override fun areItemsTheSame(a: ConsistencyLabel, b: ConsistencyLabel) = a.labelKey == b.labelKey
            override fun areContentsTheSame(a: ConsistencyLabel, b: ConsistencyLabel) = a == b
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val labelName: TextView = view.findViewById(R.id.labelName)
        val policyStatusBadge: TextView = view.findViewById(R.id.policyStatusBadge)
        val severityRow: LinearLayout = view.findViewById(R.id.severityRow)
        val severityBadge: TextView = view.findViewById(R.id.severityBadge)
        val labelExplanation: TextView = view.findViewById(R.id.labelExplanation)
        val inlineEvidenceContainer: LinearLayout = view.findViewById(R.id.inlineEvidenceContainer)
        val inlineEvidenceList: LinearLayout = view.findViewById(R.id.inlineEvidenceList)
        val permFindingsContainer: LinearLayout = view.findViewById(R.id.permissionFindingsContainer)
        val labelFallbackText: TextView = view.findViewById(R.id.labelFallbackExplanation)
        val evidenceContainer: LinearLayout = view.findViewById(R.id.evidenceContainer)
        val evidenceList: LinearLayout = view.findViewById(R.id.evidenceList)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_consistency_label, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ctx = holder.itemView.context
        val item = getItem(position)

        holder.labelName.text = item.labelName

        // Policy status badge (prefixed with "Chính sách:" in layout)
        val psBg = AnalysisUiUtils.getPolicyStatusBgDrawable(item.policyStatus)
        val psColor = AnalysisUiUtils.getPolicyStatusColor(ctx, item.policyStatus)
        holder.policyStatusBadge.text = AnalysisUiUtils.getPolicyStatusLabel(item.policyStatus)
        holder.policyStatusBadge.setBackgroundResource(psBg)
        holder.policyStatusBadge.setTextColor(psColor)

        // Severity badge row: only for label_fallback mode
        val sev = item.severity
        if (item.analysisMode == "label_fallback" && !sev.isNullOrBlank()) {
            val sevBg = AnalysisUiUtils.getSeverityBgDrawable(sev)
            val sevColor = AnalysisUiUtils.getSeverityColor(ctx, sev)
            holder.severityBadge.text = sev.uppercase()
            holder.severityBadge.setBackgroundResource(sevBg)
            holder.severityBadge.setTextColor(sevColor)
            holder.severityRow.visibility = View.VISIBLE
        } else {
            holder.severityRow.visibility = View.GONE
        }

        // Label-level explanation from backend field "label_explanation"
        val expl = item.labelExplanation
        if (!expl.isNullOrBlank()) {
            holder.labelExplanation.text = expl
            holder.labelExplanation.visibility = View.VISIBLE
        } else {
            holder.labelExplanation.visibility = View.GONE
        }

        // ── Content based on analysis mode ──
        holder.permFindingsContainer.removeAllViews()
        holder.labelFallbackText.visibility = View.GONE
        holder.permFindingsContainer.visibility = View.GONE

        if (item.analysisMode == "permission_level" && item.permissionFindings.isNotEmpty()) {
            holder.permFindingsContainer.visibility = View.VISIBLE
            val inflater = LayoutInflater.from(ctx)
            for (pf in item.permissionFindings) {
                val row = inflater.inflate(R.layout.item_permission_finding_row, holder.permFindingsContainer, false)
                val shortNameTv = row.findViewById<TextView>(R.id.findingShortName)
                val consistencyTv = row.findViewById<TextView>(R.id.findingConsistency)
                val severityTv = row.findViewById<TextView>(R.id.findingSeverity)
                val explanationTv = row.findViewById<TextView>(R.id.findingExplanation)

                shortNameTv.text = pf.shortName
                consistencyTv.text = pf.consistency
                val cBg = AnalysisUiUtils.getConsistencyBgDrawable(pf.consistency)
                val cColor = AnalysisUiUtils.getConsistencyColor(ctx, pf.consistency)
                consistencyTv.setBackgroundResource(cBg)
                consistencyTv.setTextColor(cColor)

                severityTv.text = pf.severity
                val sBg = AnalysisUiUtils.getSeverityBgDrawable(pf.severity)
                val sColor = AnalysisUiUtils.getSeverityColor(ctx, pf.severity)
                severityTv.setBackgroundResource(sBg)
                severityTv.setTextColor(sColor)

                explanationTv.text = pf.explanation
                holder.permFindingsContainer.addView(row)
            }
        } else if (item.analysisMode == "label_fallback" && item.policyStatus != "mentioned") {
            // For "mentioned" status, evidence is shown in the inline block below instead
            val targetEvidence = if (item.policyStatus == "denied" && item.negatedEvidence.isNotEmpty()) item.negatedEvidence else item.evidence
            holder.labelFallbackText.text = targetEvidence.firstOrNull() ?: ""
            holder.labelFallbackText.visibility = View.VISIBLE
        }

        // ── Inline evidence (policyStatus = "mentioned"): shown right after badges ──
        holder.inlineEvidenceContainer.visibility = View.GONE
        holder.inlineEvidenceList.removeAllViews()

        if (item.policyStatus == "mentioned") {
            // Collect evidence: prefer label evidence, deduplicate
            val mentionedEvidence = (item.evidence +
                item.permissionFindings.flatMap { if (it.policyStatus == "denied" && it.negatedEvidence.isNotEmpty()) it.negatedEvidence else it.evidence })
                .distinct()
                .filter { it.isNotBlank() }

            if (mentionedEvidence.isNotEmpty()) {
                holder.inlineEvidenceContainer.visibility = View.VISIBLE
                val inflater = LayoutInflater.from(ctx)
                for (ev in mentionedEvidence) {
                    val evView = inflater.inflate(
                        R.layout.item_evidence_with_feedback, holder.inlineEvidenceList, false
                    )
                    bindEvidenceCard(ctx, evView, item.labelKey, ev)
                    holder.inlineEvidenceList.addView(evView)
                }
            }
        }

        // Evidence block (bottom) – only for non-"mentioned" statuses, deduplicated
        val allEvidence = if (item.policyStatus != "mentioned") {
            if (item.permissionFindings.isNotEmpty()) {
                item.permissionFindings.flatMap { if (it.policyStatus == "denied" && it.negatedEvidence.isNotEmpty()) it.negatedEvidence else it.evidence }
            } else {
                if (item.policyStatus == "denied" && item.negatedEvidence.isNotEmpty()) item.negatedEvidence else item.evidence
            }.distinct().filter { it.isNotBlank() }
        } else {
            emptyList()
        }

        if (allEvidence.isNotEmpty()) {
            holder.evidenceContainer.visibility = View.VISIBLE
            holder.evidenceList.removeAllViews()
            val inflater = LayoutInflater.from(ctx)
            for (ev in allEvidence) {
                val evView = inflater.inflate(R.layout.item_evidence_with_feedback, holder.evidenceList, false)
                bindEvidenceCard(ctx, evView, item.labelKey, ev)
                holder.evidenceList.addView(evView)
            }
        } else {
            holder.evidenceContainer.visibility = View.GONE
        }
    }

    // ─── Evidence card with Like/Dislike ────────────────────────────────────

    /**
     * Gắn nội dung và logic like/dislike cho một evidence card view.
     *
     * @param ctx        Context của RecyclerView
     * @param view       Root view inflate từ item_evidence_with_feedback.xml
     * @param labelKey   Key của label (dùng làm ID để tra cứu trạng thái)
     * @param evidenceText Câu bằng chứng
     */
    private fun bindEvidenceCard(
        ctx: Context,
        view: View,
        labelKey: String,
        evidenceText: String
    ) {
        val tvText = view.findViewById<TextView>(R.id.evidenceText)
        val feedbackRow = view.findViewById<LinearLayout>(R.id.feedbackRow)
        val btnLike = view.findViewById<LinearLayout>(R.id.btnLike)
        val btnDislike = view.findViewById<LinearLayout>(R.id.btnDislike)
        val tvReason = view.findViewById<TextView>(R.id.dislikeReasonText)

        tvText.text = "\"$evidenceText\""

        // ── FEEDBACK_ENABLED = false → ẩn toàn bộ UI đánh giá ───────────────
        // Để TẮT: đổi EvidenceFeedbackManager.FEEDBACK_ENABLED = false → rebuild
        if (!EvidenceFeedbackManager.FEEDBACK_ENABLED) {
            feedbackRow?.visibility = View.GONE
            tvReason.visibility = View.GONE
            return
        }

        feedbackRow?.visibility = View.VISIBLE
        val evidenceId = EvidenceFeedbackManager.evidenceId(appPackageName, labelKey, evidenceText)

        // Áp trạng thái đã lưu (nếu có)
        applyFeedbackState(ctx, btnLike, btnDislike, tvReason,
            EvidenceFeedbackManager.getState(evidenceId), null)

        // ── LIKE ────────────────────────────────────────────────────────────
        btnLike.setOnClickListener {
            val current = EvidenceFeedbackManager.getState(evidenceId)
            if (current == EvidenceFeedbackManager.FeedbackState.LIKED) {
                // Toggle off
                EvidenceFeedbackManager.clearFeedback(evidenceId)
                applyFeedbackState(ctx, btnLike, btnDislike, tvReason,
                    EvidenceFeedbackManager.FeedbackState.NONE, null)
            } else {
                EvidenceFeedbackManager.like(evidenceId)
                applyFeedbackState(ctx, btnLike, btnDislike, tvReason,
                    EvidenceFeedbackManager.FeedbackState.LIKED, null)
                Toast.makeText(ctx, ctx.getString(R.string.feedback_liked_toast), Toast.LENGTH_SHORT).show()
            }
        }

        // ── DISLIKE ─────────────────────────────────────────────────────────
        btnDislike.setOnClickListener {
            val current = EvidenceFeedbackManager.getState(evidenceId)
            if (current == EvidenceFeedbackManager.FeedbackState.DISLIKED) {
                // Toggle off
                EvidenceFeedbackManager.clearFeedback(evidenceId)
                applyFeedbackState(ctx, btnLike, btnDislike, tvReason,
                    EvidenceFeedbackManager.FeedbackState.NONE, null)
            } else {
                showDislikeDialog(ctx, evidenceId, labelKey, evidenceText, btnLike, btnDislike, tvReason)
            }
        }
    }


    /**
     * Hiển thị dialog yêu cầu người dùng nhập lý do dislike.
     * Dialog chỉ đóng được khi lý do không rỗng.
     */
    private fun showDislikeDialog(
        ctx: Context,
        evidenceId: String,
        labelKey: String,
        evidenceText: String,
        btnLike: LinearLayout,
        btnDislike: LinearLayout,
        tvReason: TextView
    ) {
        val inflater = LayoutInflater.from(ctx)
        val dialogView = inflater.inflate(R.layout.dialog_dislike_reason, null)
        val etReason = dialogView.findViewById<EditText>(R.id.etDislikeReason)
        val tvError = dialogView.findViewById<TextView>(R.id.tvDislikeError)

        // Hiển thị trước một phần câu để người dùng nhớ ngữ cảnh
        dialogView.findViewById<TextView>(R.id.tvEvidencePreview)?.text =
            "\"${evidenceText.take(120)}${if (evidenceText.length > 120) "…" else ""}\""

        val dialog = AlertDialog.Builder(ctx)
            .setTitle(ctx.getString(R.string.feedback_dislike_dialog_title))
            .setView(dialogView)
            .setPositiveButton(ctx.getString(R.string.feedback_dislike_submit), null) // null để override
            .setNegativeButton(ctx.getString(R.string.feedback_dislike_cancel), null)
            .create()

        dialog.setOnShowListener {
            // Override positive button để kiểm tra validation trước khi đóng
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val reason = etReason.text.toString().trim()
                if (reason.isEmpty()) {
                    tvError.visibility = View.VISIBLE
                    tvError.text = ctx.getString(R.string.feedback_dislike_error)
                } else {
                    tvError.visibility = View.GONE
                    EvidenceFeedbackManager.dislike(
                        context = ctx,
                        evidenceId = evidenceId,
                        packageName = appPackageName,
                        labelKey = labelKey,
                        evidenceText = evidenceText,
                        reason = reason
                    )
                    applyFeedbackState(ctx, btnLike, btnDislike, tvReason,
                        EvidenceFeedbackManager.FeedbackState.DISLIKED, reason)
                    Toast.makeText(ctx, ctx.getString(R.string.feedback_disliked_toast), Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
            }
        }

        dialog.show()
    }

    /**
     * Cập nhật visual của cặp nút like/dislike và dòng lý do dựa trên trạng thái.
     */
    private fun applyFeedbackState(
        ctx: Context,
        btnLike: LinearLayout,
        btnDislike: LinearLayout,
        tvReason: TextView,
        state: EvidenceFeedbackManager.FeedbackState,
        reason: String?
    ) {
        when (state) {
            EvidenceFeedbackManager.FeedbackState.LIKED -> {
                btnLike.setBackgroundResource(R.drawable.bg_feedback_btn_liked)
                btnDislike.setBackgroundResource(R.drawable.bg_feedback_btn_default)
                tvReason.visibility = View.GONE
            }
            EvidenceFeedbackManager.FeedbackState.DISLIKED -> {
                btnLike.setBackgroundResource(R.drawable.bg_feedback_btn_default)
                btnDislike.setBackgroundResource(R.drawable.bg_feedback_btn_disliked)
                if (!reason.isNullOrBlank()) {
                    tvReason.text = ctx.getString(R.string.feedback_dislike_reason_prefix, reason)
                    tvReason.visibility = View.VISIBLE
                } else {
                    // Trạng thái dislike nhưng không có reason trong bộ nhớ (sau khi scroll recycler)
                    tvReason.visibility = View.GONE
                }
            }
            EvidenceFeedbackManager.FeedbackState.NONE -> {
                btnLike.setBackgroundResource(R.drawable.bg_feedback_btn_default)
                btnDislike.setBackgroundResource(R.drawable.bg_feedback_btn_default)
                tvReason.visibility = View.GONE
            }
        }
    }
}
