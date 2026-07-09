package com.example.mobileprivacyscanner.data

import com.google.gson.annotations.SerializedName


data class ScanPayload(
    @SerializedName("application")
    val application: ApplicationPayload
)

// Thông tin về ứng dụng được scan
data class ApplicationPayload(
    @SerializedName("package_name")
    val packageName: String,

    @SerializedName("app_name")
    val appName: String,

    @SerializedName("version_name")
    val versionName: String,

    @SerializedName("version_code")
    val versionCode: Int,

    @SerializedName("permissions")
    val permissions: PermissionsPayload,

    @SerializedName("trackers")
    val trackers: TrackersPayload
)

// Thông tin permission
data class PermissionsPayload(
    @SerializedName("total_count")
    val totalCount: Int,

    @SerializedName("list")
    val list: List<PermissionPayload>
)


//Thông tin chi tiết về một Android permission.
data class PermissionPayload(
    @SerializedName("name")
    val name: String,

    @SerializedName("is_dangerous")
    val isDangerous: Boolean
)

// Thông tin về tracker
data class TrackersPayload(
    @SerializedName("total_count")
    val totalCount: Int,

    @SerializedName("list")
    val list: List<TrackerPayload>
)

// Thông tin chi tiết về một tracker
data class TrackerPayload(
    @SerializedName("name")
    val name: String,

    @SerializedName("category")
    val category: String,

    @SerializedName("signatures_matched")
    val signaturesMatched: List<String>,

    @SerializedName("website")
    val website: String
)
