package com.example.mobileprivacyscanner.data

/**
 * Thông tin chi tiết về một Android permission.
 *
 * @param name            Tên đầy đủ (e.g. "android.permission.CAMERA")
 * @param isDangerous     true nếu protectionLevel == DANGEROUS
 */
data class PermissionDetail(
    val name: String,
    val isDangerous: Boolean
)

