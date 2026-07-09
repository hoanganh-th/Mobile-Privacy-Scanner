package com.example.mobileprivacyscanner.ui.adapter

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.R
import com.example.mobileprivacyscanner.data.TrackerItem
import com.example.mobileprivacyscanner.ui.util.AnalysisUiUtils

// Adapter cho hiển thị kết quả phân tích tracker trong criterion 1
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
        val websiteLabel: TextView = view.findViewById(R.id.trackerWebsiteLabel)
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

         // Category badge
         val catColorRes = AnalysisUiUtils.getTrackerCategoryColorRes(item.category)
         holder.categoryBadge.text = item.category.uppercase()
         holder.categoryBadge.setBackgroundColor(ContextCompat.getColor(ctx, catColorRes))

         // Display website and signatures
         holder.website.text = item.website
         val sigsText = item.signaturesMatched.joinToString("\n")
         holder.signatures.text = ctx.getString(R.string.signatures, sigsText)

         // Make website clickable to open URL
         holder.website.setOnClickListener {
             var url = item.website
             if (!url.startsWith("http://") && !url.startsWith("https://")) {
                 url = "https://$url"
             }
             try {
                 val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                 ctx.startActivity(intent)
             } catch (e: Exception) {
                 // If no browser available, silently fail
             }
         }

         // Header is no longer clickable
         holder.header.isClickable = false
         holder.header.isFocusable = false
     }
}
