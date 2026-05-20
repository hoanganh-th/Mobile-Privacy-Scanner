package com.example.mobileprivacyscanner

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

/**
 * Adapter for tracker items in Criterion 1 detail screen.
 * Each row has an accordion that expands to show website + signatures.
 */
class TrackerAnalysisAdapter :
    ListAdapter<TrackerItem, TrackerAnalysisAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<TrackerItem>() {
            override fun areItemsTheSame(a: TrackerItem, b: TrackerItem) = a.name == b.name
            override fun areContentsTheSame(a: TrackerItem, b: TrackerItem) = a == b
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val header: View = view.findViewById(R.id.trackerHeader)
        val categoryBadge: TextView = view.findViewById(R.id.trackerCategoryBadge)
        val name: TextView = view.findViewById(R.id.trackerName)
        val riskScore: TextView = view.findViewById(R.id.trackerRiskScore)
        val countedBadge: TextView = view.findViewById(R.id.trackerCountedBadge)
        val expandArrow: TextView = view.findViewById(R.id.expandArrow)
        val expandedContent: View = view.findViewById(R.id.trackerExpandedContent)
        val website: TextView = view.findViewById(R.id.trackerWebsite)
        val signatures: TextView = view.findViewById(R.id.trackerSignatures)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_tracker_analysis, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ctx = holder.itemView.context
        val item = getItem(position)

        holder.name.text = item.name
        holder.riskScore.text = ctx.getString(R.string.risk_score_display, item.riskScore)

        // Category badge
        val catColorRes = AnalysisUiUtils.getTrackerCategoryColorRes(item.category)
        holder.categoryBadge.text = item.category.uppercase()
        holder.categoryBadge.setBackgroundColor(ContextCompat.getColor(ctx, catColorRes))

        // Counted badge
        if (item.isCounted) {
            holder.countedBadge.text = "Tính rủi ro"
            holder.countedBadge.setBackgroundResource(R.drawable.bg_badge_red)
            holder.countedBadge.setTextColor(ContextCompat.getColor(ctx, R.color.dangerous_badge))
            holder.itemView.alpha = 1f
        } else {
            holder.countedBadge.text = ctx.getString(R.string.badge_not_counted)
            holder.countedBadge.setBackgroundResource(R.drawable.bg_badge_green)
            holder.countedBadge.setTextColor(ContextCompat.getColor(ctx, R.color.safe_badge))
            holder.itemView.alpha = 0.6f
        }

        // Expanded content
        holder.website.text = ctx.getString(R.string.website_label, item.website)
        val sigsText = item.signaturesMatched.joinToString("\n")
        holder.signatures.text = ctx.getString(R.string.signatures, sigsText)

        // Accordion toggle
        holder.header.setOnClickListener {
            val expanded = holder.expandedContent.visibility == View.VISIBLE
            holder.expandedContent.visibility = if (expanded) View.GONE else View.VISIBLE
            holder.expandArrow.text = if (expanded) "▼" else "▲"
        }
    }
}
