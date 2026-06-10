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
 * Only shows labels where detected = true (Permission-Policy Consistency section).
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
                        R.layout.item_evidence_quote, holder.inlineEvidenceList, false
                    ) as TextView
                    evView.text = "\"$ev\""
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
                val evView = inflater.inflate(R.layout.item_evidence_quote, holder.evidenceList, false) as TextView
                evView.text = "\"$ev\""
                holder.evidenceList.addView(evView)
            }
        } else {
            holder.evidenceContainer.visibility = View.GONE
        }
    }
}
