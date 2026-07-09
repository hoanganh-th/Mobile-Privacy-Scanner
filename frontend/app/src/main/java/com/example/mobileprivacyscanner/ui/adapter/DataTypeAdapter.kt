package com.example.mobileprivacyscanner.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.R
import com.example.mobileprivacyscanner.data.AggregatedDataType
import com.example.mobileprivacyscanner.ui.util.AnalysisUiUtils

/**
 * Adapter for aggregated data type cards in Criterion 2 detail screen.
 * Each card shows: label, sensitivity badge, and source permission chips.
 */
class DataTypeAdapter :
    ListAdapter<AggregatedDataType, DataTypeAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<AggregatedDataType>() {
            override fun areItemsTheSame(a: AggregatedDataType, b: AggregatedDataType) = a.key == b.key
            override fun areContentsTheSame(a: AggregatedDataType, b: AggregatedDataType) = a == b
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val label: TextView = view.findViewById(R.id.dataTypeLabel)
        val sensitivityBadge: TextView = view.findViewById(R.id.sensitivityBadge)
        val chipsContainer: LinearLayout = view.findViewById(R.id.permissionsChipContainer)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_data_type, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ctx = holder.itemView.context
        val item = getItem(position)

        holder.label.text = item.label

        // Sensitivity badge
        val bgRes = AnalysisUiUtils.getSensitivityBgDrawable(item.sensitivity)
        val textColor = AnalysisUiUtils.getSensitivityColor(ctx, item.sensitivity)
        holder.sensitivityBadge.text = AnalysisUiUtils.getSensitivityLabel(item.sensitivity)
        holder.sensitivityBadge.setBackgroundResource(bgRes)
        holder.sensitivityBadge.setTextColor(textColor)

        // Permission chips
        holder.chipsContainer.removeAllViews()
        val inflater = LayoutInflater.from(ctx)
        for (perm in item.permissions) {
            val chip = inflater.inflate(R.layout.chip_permission, holder.chipsContainer, false) as TextView
            // Extract short name (last segment after last dot)
            val shortPerm = perm.substringAfterLast(".")
            chip.text = shortPerm
            holder.chipsContainer.addView(chip)
        }
    }
}
