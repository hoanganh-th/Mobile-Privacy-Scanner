package com.example.mobileprivacyscanner.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.data.CriteriaSummary
import com.example.mobileprivacyscanner.R
import com.example.mobileprivacyscanner.ui.util.AnalysisUiUtils

/**
 * RecyclerView adapter for the criteria summary cards shown in AnalysisResultActivity.
 * Each card shows name, score bar, definition.
 * Clicking a card calls [onCriterionClick] with the criterion id (e.g. "criterion_1").
 */
class CriteriaAdapter(
    private val onCriterionClick: (CriteriaSummary) -> Unit
) : ListAdapter<CriteriaSummary, CriteriaAdapter.ViewHolder>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<CriteriaSummary>() {
            override fun areItemsTheSame(a: CriteriaSummary, b: CriteriaSummary) = a.id == b.id
            override fun areContentsTheSame(a: CriteriaSummary, b: CriteriaSummary) = a == b
        }
    }

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.criterionName)
        val definition: TextView = view.findViewById(R.id.criterionDefinition)
        val progress: ProgressBar = view.findViewById(R.id.scoreProgress)
        val scoreText: TextView = view.findViewById(R.id.scoreText)
        val detailsBtn: TextView = view.findViewById(R.id.viewDetailsButton)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_criterion_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val ctx = holder.itemView.context
        val item = getItem(position)

        holder.name.text = item.name
        holder.definition.text = item.definition

        // Score progress (scaled to max_score then mapped to 100)
        val pct = if (item.maxScore > 0) ((item.score / item.maxScore) * 100).toInt() else 0
        holder.progress.progress = pct
        holder.scoreText.text = ctx.getString(R.string.score_of, AnalysisUiUtils.formatScore(item.score), item.maxScore)


        // Score progress tint
        val progressColor = ContextCompat.getColor(ctx,
            if (item.hasIssue) R.color.risk_high else R.color.risk_low
        )
        holder.progress.progressTintList = android.content.res.ColorStateList.valueOf(progressColor)

        // Click
        holder.itemView.setOnClickListener { onCriterionClick(item) }
        holder.detailsBtn.setOnClickListener { onCriterionClick(item) }
    }
}
