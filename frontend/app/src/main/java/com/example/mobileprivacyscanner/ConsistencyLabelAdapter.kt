package com.example.mobileprivacyscanner

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

/**
 * Adapter for consistency label cards in Criterion 3 detail screen.
 * Renders both permission_level and label_fallback analysis modes.
 */
class ConsistencyLabelAdapter :
    ListAdapter<ConsistencyLabel, ConsistencyLabelAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<ConsistencyLabel>() {
            override fun areItemsTheSame(a: ConsistencyLabel, b: ConsistencyLabel) = a.labelKey == b.labelKey
            override fun areContentsTheSame(a: ConsistencyLabel, b: ConsistencyLabel) = a == b
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val labelName: TextView = view.findViewById(R.id.labelName)
        val detectedBadge: TextView = view.findViewById(R.id.detectedBadge)
        val policyStatusBadge: TextView = view.findViewById(R.id.policyStatusBadge)
        val maxSeverityBadge: TextView = view.findViewById(R.id.maxSeverityBadge)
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

        // Detected badge
        if (item.detected) {
            holder.detectedBadge.text = "Phát hiện"
            holder.detectedBadge.setBackgroundResource(R.drawable.bg_badge_blue)
            holder.detectedBadge.setTextColor(ContextCompat.getColor(ctx, R.color.accent_blue))
        } else {
            holder.detectedBadge.text = "Không phát hiện"
            holder.detectedBadge.setBackgroundResource(R.drawable.bg_badge_yellow)
            holder.detectedBadge.setTextColor(ContextCompat.getColor(ctx, R.color.severity_low))
        }

        // Policy status badge
        val psBg = AnalysisUiUtils.getPolicyStatusBgDrawable(item.policyStatus)
        val psColor = AnalysisUiUtils.getPolicyStatusColor(ctx, item.policyStatus)
        holder.policyStatusBadge.text = AnalysisUiUtils.getPolicyStatusLabel(item.policyStatus)
        holder.policyStatusBadge.setBackgroundResource(psBg)
        holder.policyStatusBadge.setTextColor(psColor)

        // Max severity badge
        val sevBg = AnalysisUiUtils.getSeverityBgDrawable(item.maxSeverity)
        val sevColor = AnalysisUiUtils.getSeverityColor(ctx, item.maxSeverity)
        holder.maxSeverityBadge.text = item.maxSeverity
        holder.maxSeverityBadge.setBackgroundResource(sevBg)
        holder.maxSeverityBadge.setTextColor(sevColor)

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
        } else if (item.analysisMode == "label_fallback") {
            holder.labelFallbackText.text = item.evidence.firstOrNull() ?: ""
            holder.labelFallbackText.visibility = View.VISIBLE
        }

        // Evidence block – collect all evidence from permission findings or label
        val allEvidence = if (item.permissionFindings.isNotEmpty()) {
            item.permissionFindings.flatMap { it.evidence }
        } else {
            item.evidence
        }

        if (allEvidence.isNotEmpty()) {
            holder.evidenceContainer.visibility = View.VISIBLE
            holder.evidenceList.removeAllViews()
            val inflater = LayoutInflater.from(ctx)
            for (ev in allEvidence) {
                val evView = inflater.inflate(R.layout.item_evidence_quote, holder.evidenceList, false) as TextView
                evView.text = "\"$ev\""
                holder.evidenceList.addView(evView)
            }
        } else {
            holder.evidenceContainer.visibility = View.GONE
        }
    }
}
