package com.example.mobileprivacyscanner

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.databinding.ItemAppBinding

/**
 * RecyclerView Adapter for displaying installed applications
 *
 * @param onItemClick Lambda function called when an app item is clicked
 */
class AppAdapter(
    private val onItemClick: (String) -> Unit
) : RecyclerView.Adapter<AppAdapter.AppViewHolder>() {

    private var appList: List<AppInfo> = emptyList()

    /**
     * Updates the app list displayed by the adapter
     *
     * @param newList The new list of apps to display
     */
    fun submitList(newList: List<AppInfo>) {
        appList = newList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val binding = ItemAppBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return AppViewHolder(binding, onItemClick)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(appList[position])
    }

    override fun getItemCount(): Int = appList.size

    /**
     * ViewHolder for app items
     *
     * @param binding The view binding for the item layout
     * @param onItemClick Lambda function for item click handling
     */
    inner class AppViewHolder(
        private val binding: ItemAppBinding,
        private val onItemClick: (String) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(appInfo: AppInfo) {
            binding.apply {
                // Set app icon
                appIcon.setImageDrawable(appInfo.icon)
                
                // Set app name
                appName.text = appInfo.name
                
                // Set package name
                packageName.text = appInfo.packageName
                
                // Set click listener
                root.setOnClickListener {
                    onItemClick(appInfo.packageName)
                }
            }
        }
    }
}

