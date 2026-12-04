package com.example.mobileprivacyscanner.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.R

/**
 * Adapter hiển thị danh sách nhãn privacy (label + câu chứng minh) trong Quick Analysis.
 *
 * Mỗi item: tên nhãn (in đậm) + câu evidence (in nghiêng, ẩn theo [showEvidence]).
 *
 * Dùng để thay thế việc tạo LinearLayout/TextView bằng code trong [QuickAnalysisActivity].
 */
class PolicyLabelAdapter(
    private val showEvidence: Boolean = false
) : ListAdapter<PolicyLabelAdapter.PolicyLabelItem, PolicyLabelAdapter.ViewHolder>(DiffCallback()) {

    data class PolicyLabelItem(
        val label: String,
        val evidence: String
    )

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_policy_label, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position), showEvidence)
    }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvLabel: TextView = itemView.findViewById(R.id.tv_policy_label)
        private val tvEvidence: TextView = itemView.findViewById(R.id.tv_policy_evidence)

        fun bind(item: PolicyLabelItem, showEvidence: Boolean) {
            tvLabel.text = "• ${item.label.uppercase()}"

            val evidenceText = if (item.evidence.isNotBlank()) {
                "\"${item.evidence}\""
            } else {
                "Không có câu chứng minh cụ thể"
            }
            tvEvidence.text = evidenceText
            tvEvidence.visibility = if (showEvidence) View.VISIBLE else View.GONE
        }
    }

    private class DiffCallback : DiffUtil.ItemCallback<PolicyLabelItem>() {
        override fun areItemsTheSame(oldItem: PolicyLabelItem, newItem: PolicyLabelItem) =
            oldItem.label == newItem.label

        override fun areContentsTheSame(oldItem: PolicyLabelItem, newItem: PolicyLabelItem) =
            oldItem == newItem
    }
}
