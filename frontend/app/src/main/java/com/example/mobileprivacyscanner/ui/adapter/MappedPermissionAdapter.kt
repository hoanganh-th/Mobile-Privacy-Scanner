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
import com.example.mobileprivacyscanner.data.MappedPermission
import com.example.mobileprivacyscanner.ui.util.AnalysisUiUtils

/**
 * Adapter for mapped permission accordion items in Criterion 2.
 * Shows shortName, dominantSensitivity in collapsed header.
 * Expands to show description + data_types list.
 */
class MappedPermissionAdapter :
    ListAdapter<MappedPermission, MappedPermissionAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<MappedPermission>() {
            override fun areItemsTheSame(a: MappedPermission, b: MappedPermission) = a.permission == b.permission
            override fun areContentsTheSame(a: MappedPermission, b: MappedPermission) = a == b
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val header: View = view.findViewById(R.id.mappedPermHeader)
        val shortName: TextView = view.findViewById(R.id.mappedPermShortName)
        val dominantSensitivity: TextView = view.findViewById(R.id.mappedPermDominantSensitivity)
        val expandArrow: TextView = view.findViewById(R.id.mappedPermExpandArrow)
        val expandedContent: View = view.findViewById(R.id.mappedPermExpandedContent)
        val description: TextView = view.findViewById(R.id.mappedPermDescription)
        val dataTypesContainer: LinearLayout = view.findViewById(R.id.dataTypesContainer)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_mapped_permission, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ctx = holder.itemView.context
        val item = getItem(position)

        holder.shortName.text = item.shortName
        holder.dominantSensitivity.text =
            ctx.getString(R.string.dominant_sensitivity_label, item.dominantSensitivity)
        holder.description.text = item.description

        // Data types list
        holder.dataTypesContainer.removeAllViews()
        for (dt in item.dataTypes) {
            val row = TextView(ctx)
            val sensitivityLabel = AnalysisUiUtils.getSensitivityLabel(dt.sensitivity)
            row.text = "• ${dt.label}  [$sensitivityLabel]"
            row.textSize = 12f
            row.setTextColor(AnalysisUiUtils.getSensitivityColor(ctx, dt.sensitivity))
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.bottomMargin = 4
            row.layoutParams = params
            holder.dataTypesContainer.addView(row)
        }

        // Accordion toggle
        holder.header.setOnClickListener {
            val expanded = holder.expandedContent.visibility == View.VISIBLE
            holder.expandedContent.visibility = if (expanded) View.GONE else View.VISIBLE
            holder.expandArrow.text = if (expanded) "▼" else "▲"
        }
    }
}
