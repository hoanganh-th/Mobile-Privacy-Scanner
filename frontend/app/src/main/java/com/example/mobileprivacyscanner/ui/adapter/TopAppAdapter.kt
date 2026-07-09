package com.example.mobileprivacyscanner.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.databinding.ItemTopAppBinding
import com.example.mobileprivacyscanner.viewmodel.AppRiskSummary


// Adapter hiển thị danh sách top apps (theo dangerous perm hoặc tracker count).
class TopAppAdapter(
    private val badgeDrawableRes: Int,
    private val countLabel: String,
    private val getCount: (AppRiskSummary) -> Int
) : RecyclerView.Adapter<TopAppAdapter.TopAppViewHolder>() {

    private var items: List<AppRiskSummary> = emptyList()

    fun submitList(newList: List<AppRiskSummary>) {
        items = newList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TopAppViewHolder {
        val binding = ItemTopAppBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return TopAppViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TopAppViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class TopAppViewHolder(
        private val binding: ItemTopAppBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: AppRiskSummary) {
            binding.apply {
                ivAppIcon.setImageDrawable(item.appInfo.icon)
                tvAppName.text = item.appInfo.name
                tvPackageName.text = item.appInfo.packageName
                tvCount.text = getCount(item).toString()
                tvCountLabel.text = countLabel
                tvCount.setBackgroundResource(badgeDrawableRes)
            }
        }
    }
}
