package com.example.mobileprivacyscanner.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.R
import com.example.mobileprivacyscanner.data.PermissionItem

/**
 * Adapter for the permission list in Criterion 1 detail.
 * Shows short_name, full name, description (if available), and a "Dangerous" badge if is_dangerous == true.
 * Dangerous permissions are displayed first.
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
        val description: TextView = view.findViewById(R.id.permissionDescription)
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

        // Show description if available
        if (!item.description.isNullOrEmpty()) {
            holder.description.text = item.description
            holder.description.visibility = View.VISIBLE
        } else {
            holder.description.visibility = View.GONE
        }

        if (item.isDangerous) {
            holder.icon.text = "⚠️"
            holder.icon.visibility = View.VISIBLE
            holder.badge.visibility = View.GONE
        } else {
            holder.icon.visibility = View.GONE
            holder.badge.visibility = View.GONE
        }
    }
}
