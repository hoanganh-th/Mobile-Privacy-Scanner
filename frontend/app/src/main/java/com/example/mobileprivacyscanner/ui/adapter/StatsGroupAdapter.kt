package com.example.mobileprivacyscanner.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.data.StatGroup
import com.example.mobileprivacyscanner.databinding.ItemStatGroupBinding

// Adapter hiển thị danh sách tracker.
class StatsGroupAdapter(
    private val onItemClick: (StatGroup) -> Unit
) : RecyclerView.Adapter<StatsGroupAdapter.ViewHolder>() {

    private var items: List<StatGroup> = emptyList()

    fun submitList(newList: List<StatGroup>) {
        items = newList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemStatGroupBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(
        private val binding: ItemStatGroupBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: StatGroup) {
            binding.tvGroupName.text = item.name
            binding.tvGroupCount.text = "${item.appCount} app"

            binding.root.setOnClickListener {
                onItemClick(item)
            }
        }
    }
}
