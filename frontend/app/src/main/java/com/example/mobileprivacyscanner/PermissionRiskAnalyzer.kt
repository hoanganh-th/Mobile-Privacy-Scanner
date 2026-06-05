package com.example.mobileprivacyscanner

import android.content.pm.PackageManager
import android.util.Log

/**
 * Phân tích danh sách permission: phân loại dangerous/normal, đánh giá rủi ro.
 *
 * Logic hoàn toàn offline — không cần internet hay model.
 * Danh sách DANGEROUS_PERMISSIONS lấy từ Android API level 24+.
 */
object PermissionRiskAnalyzer {

    private const val TAG = "PermissionRiskAnalyzer"

    /**
     * Tập hợp dangerous permissions theo Android docs.
     * Ref: https://developer.android.com/reference/android/Manifest.permission
     */
    private val DANGEROUS_PERMISSIONS = setOf(
        // Contacts
        "android.permission.READ_CONTACTS",
        "android.permission.WRITE_CONTACTS",
        "android.permission.GET_ACCOUNTS",
        // Calendar
        "android.permission.READ_CALENDAR",
        "android.permission.WRITE_CALENDAR",
        // SMS
        "android.permission.SEND_SMS",
        "android.permission.RECEIVE_SMS",
        "android.permission.READ_SMS",
        "android.permission.RECEIVE_WAP_PUSH",
        "android.permission.RECEIVE_MMS",
        // Storage
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_MEDIA_AUDIO",
        // Location
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_BACKGROUND_LOCATION",
        // Phone
        "android.permission.READ_PHONE_STATE",
        "android.permission.READ_PHONE_NUMBERS",
        "android.permission.CALL_PHONE",
        "android.permission.ANSWER_PHONE_CALLS",
        "android.permission.READ_CALL_LOG",
        "android.permission.WRITE_CALL_LOG",
        "android.permission.ADD_VOICEMAIL",
        "android.permission.USE_SIP",
        "android.permission.PROCESS_OUTGOING_CALLS",
        // Camera
        "android.permission.CAMERA",
        // Microphone
        "android.permission.RECORD_AUDIO",
        // Sensors
        "android.permission.BODY_SENSORS",
        "android.permission.BODY_SENSORS_BACKGROUND",
        // Activity Recognition
        "android.permission.ACTIVITY_RECOGNITION",
        // Nearby devices / Bluetooth
        "android.permission.BLUETOOTH_SCAN",
        "android.permission.BLUETOOTH_CONNECT",
        "android.permission.BLUETOOTH_ADVERTISE",
        // Nearby WiFi
        "android.permission.NEARBY_WIFI_DEVICES",
        // Notifications (Android 13+)
        "android.permission.POST_NOTIFICATIONS",
        // UWB
        "android.permission.UWB_RANGING",
    )

    /**
     * Phân tích danh sách permission và trả về [PermissionQuickResult].
     *
     * @param permissions   Danh sách permission khai báo trong manifest
     * @param packageManager Dùng để verify protection level thực tế (optional, fallback về hardcoded list)
     */
    fun analyze(
        permissions: List<String>,
        packageManager: PackageManager? = null
    ): PermissionQuickResult {
        val dangerousSet = permissions.filter { perm ->
            isDangerous(perm, packageManager)
        }.toSet()

        val riskLevel = when (dangerousSet.size) {
            0          -> RiskLevel.SAFE
            in 1..4    -> RiskLevel.LOW
            in 5..9    -> RiskLevel.MEDIUM
            else       -> RiskLevel.HIGH
        }

        // Hiển thị tên ngắn gọn: "READ_CONTACTS" thay vì "android.permission.READ_CONTACTS"
        val displayNames = dangerousSet.map { it.substringAfterLast(".") }

        // Build PermissionItem list (dangerous first) for PermissionAnalysisAdapter
        val allPermissionItems = permissions
            .sortedByDescending { it in dangerousSet }
            .map { perm ->
                PermissionItem(
                    name        = perm,
                    shortName   = perm.substringAfterLast("."),
                    isDangerous = perm in dangerousSet
                )
            }

        Log.d(TAG, "Permission analysis: total=${permissions.size}, dangerous=${dangerousSet.size}, risk=$riskLevel")

        return PermissionQuickResult(
            totalCount           = permissions.size,
            dangerousPermissions = displayNames,
            riskLevel            = riskLevel,
            allPermissions       = allPermissionItems
        )
    }

    // ──────────────────────────────────────────────────────────────────────────

    private fun isDangerous(permission: String, pm: PackageManager?): Boolean {
        // Ưu tiên dùng PackageManager để check protection level thực tế
        if (pm != null) {
            return try {
                val info = pm.getPermissionInfo(permission, 0)
                @Suppress("DEPRECATION")
                (info.protectionLevel and android.content.pm.PermissionInfo.PROTECTION_MASK_BASE) ==
                    android.content.pm.PermissionInfo.PROTECTION_DANGEROUS
            } catch (e: Exception) {
                // PackageManager không nhận ra permission → fallback về hardcoded list
                permission in DANGEROUS_PERMISSIONS
            }
        }
        return permission in DANGEROUS_PERMISSIONS
    }
}
