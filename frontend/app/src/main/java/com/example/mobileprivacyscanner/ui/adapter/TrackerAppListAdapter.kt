package com.example.mobileprivacyscanner.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.databinding.ItemBottomSheetAppBinding

// Adapter hiển thị danh sách tên app trong BottomSheet tracker.
class TrackerAppListAdapter : RecyclerView.Adapter<TrackerAppListAdapter.ViewHolder>() {

    private var items: List<String> = emptyList()

    fun submitList(list: List<String>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemBottomSheetAppBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(
        private val binding: ItemBottomSheetAppBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(appName: String) {
            binding.tvAppName.text = appName
        }
    }
}
