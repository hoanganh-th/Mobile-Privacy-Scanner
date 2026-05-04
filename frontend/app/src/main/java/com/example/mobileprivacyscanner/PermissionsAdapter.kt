package com.example.mobileprivacyscanner

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.mobileprivacyscanner.databinding.ItemPermissionBinding

/**
 * RecyclerView Adapter for displaying app permissions
 */
class PermissionsAdapter : RecyclerView.Adapter<PermissionsAdapter.PermissionViewHolder>() {

    private var permissions: List<PermissionDetail> = emptyList()

    /**
     * Updates the permissions list displayed by the adapter
     *
     * @param newList The new list of permissions to display
     */
    fun submitList(newList: List<PermissionDetail>) {
        permissions = newList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PermissionViewHolder {
        val binding = ItemPermissionBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PermissionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PermissionViewHolder, position: Int) {
        holder.bind(permissions[position])
    }

    override fun getItemCount(): Int = permissions.size

    /**
     * ViewHolder for permission items
     *
     * @param binding The view binding for the permission item layout
     */
    inner class PermissionViewHolder(
        private val binding: ItemPermissionBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(permission: PermissionDetail) {
            binding.permissionName.text = permission.name
            // Hiển thị biểu tượng cảnh báo nếu là dangerous
            if (permission.isDangerous) {
                binding.permissionName.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.ic_dialog_alert, 0)
            } else {
                binding.permissionName.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
            }
        }
    }
}
