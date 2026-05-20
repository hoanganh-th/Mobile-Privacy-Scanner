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
 * Adapter for the permission list in Criterion 1 detail.
 * Shows short_name, full name, and a "Dangerous" badge if is_dangerous == true.
 */
class PermissionAnalysisAdapter :
    ListAdapter<PermissionItem, PermissionAnalysisAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<PermissionItem>() {
            override fun areItemsTheSame(a: PermissionItem, b: PermissionItem) = a.name == b.name
            override fun areContentsTheSame(a: PermissionItem, b: PermissionItem) = a == b
        }
    }

    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: TextView = view.findViewById(R.id.permissionIcon)
        val shortName: TextView = view.findViewById(R.id.permissionShortName)
        val fullName: TextView = view.findViewById(R.id.permissionFullName)
        val badge: TextView = view.findViewById(R.id.dangerousBadge)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_permission_analysis, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ctx = holder.itemView.context
        val item = getItem(position)

        holder.shortName.text = item.shortName
        holder.fullName.text = item.name

        if (item.isDangerous) {
            holder.icon.text = "⚠️"
            holder.badge.text = ctx.getString(R.string.badge_dangerous)
            holder.badge.setBackgroundResource(R.drawable.bg_badge_red)
            holder.badge.setTextColor(ContextCompat.getColor(ctx, R.color.dangerous_badge))
            holder.badge.visibility = View.VISIBLE
        } else {
            holder.icon.text = "🔒"
            holder.badge.visibility = View.GONE
        }
    }
}
