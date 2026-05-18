package com.example.mobileprivacyscanner

import com.google.gson.annotations.SerializedName

// ─── Top-level wrapper ────────────────────────────────────────────────────────

/**
 * Root payload được gửi lên backend để phân tích.
 *
 * JSON schema:
 * ```json
 * { "application": { ... } }
 * ```
 */
data class ScanPayload(
    @SerializedName("application")
    val application: ApplicationPayload
)

// ─── Application ──────────────────────────────────────────────────────────────

/**
 * Thông tin tổng hợp của một ứng dụng Android, bao gồm metadata,
 * danh sách quyền và danh sách tracker được phát hiện.
 */
data class ApplicationPayload(
    /** Tên package (e.g. "com.instagram.android") */
    @SerializedName("package_name")
    val packageName: String,

    /** Tên hiển thị của ứng dụng (e.g. "Instagram") */
    @SerializedName("app_name")
    val appName: String,

    /** Version name dạng chuỗi (e.g. "300.0.0.52.109") */
    @SerializedName("version_name")
    val versionName: String,

    /** Version code dạng số nguyên */
    @SerializedName("version_code")
    val versionCode: Int,

    /** Khối tổng hợp thông tin permissions */
    @SerializedName("permissions")
    val permissions: PermissionsPayload,

    /** Khối tổng hợp thông tin trackers */
    @SerializedName("trackers")
    val trackers: TrackersPayload
)

// ─── Permissions ──────────────────────────────────────────────────────────────

/**
 * Bao gồm tổng số quyền và danh sách chi tiết từng quyền.
 */
data class PermissionsPayload(
    /** Tổng số quyền ứng dụng khai báo trong AndroidManifest */
    @SerializedName("total_count")
    val totalCount: Int,

    /** Danh sách chi tiết từng quyền */
    @SerializedName("list")
    val list: List<PermissionPayload>
)

/**
 * Thông tin chi tiết về một Android permission.
 *
 * @param name            Tên đầy đủ của quyền (e.g. "android.permission.CAMERA")
 * @param isDangerous     true nếu thuộc protection level DANGEROUS
 */
data class PermissionPayload(
    @SerializedName("name")
    val name: String,

    @SerializedName("is_dangerous")
    val isDangerous: Boolean
)

// ─── Trackers ─────────────────────────────────────────────────────────────────

/**
 * Bao gồm tổng số tracker phát hiện và danh sách chi tiết.
 */
data class TrackersPayload(
    /** Tổng số tracker phát hiện được trong APK */
    @SerializedName("total_count")
    val totalCount: Int,

    /** Danh sách chi tiết từng tracker */
    @SerializedName("list")
    val list: List<TrackerPayload>
)

/**
 * Thông tin về một tracker SDK được phát hiện trong APK.
 *
 * @param name               Tên tracker (e.g. "Firebase Analytics")
 * @param category           Danh mục tracker (e.g. "ANALYTICS", "ADVERTISING")
 * @param signaturesMatched  Danh sách package prefix DEX đã khớp (e.g. ["com.google.firebase.analytics"])
 * @param website            URL trang chủ / tài liệu của tracker
 */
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
