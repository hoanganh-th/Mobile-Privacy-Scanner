package com.example.mobileprivacyscanner.domain.consistency

/**
 * Phân tích tính nhất quán đơn giản (Quick Analysis) trên thiết bị.
 * So khớp giữa danh sách Android Permissions và các nhãn (labels) do model TinyBERT trả về.
 */
object ConsistencyAnalyzer {
    // Map từ Android Permission nguy hiểm sang Model Label
    private val PERMISSION_TO_LABEL_MAP = mapOf(
        "android.permission.CAMERA" to "camera",
        "android.permission.RECORD_AUDIO" to "microphone",
        "android.permission.ACCESS_FINE_LOCATION" to "location",
        "android.permission.ACCESS_COARSE_LOCATION" to "location",
        "android.permission.READ_CONTACTS" to "contacts",
        "android.permission.WRITE_CONTACTS" to "contacts",
        "android.permission.READ_CALL_LOG" to "call_log",
        "android.permission.WRITE_CALL_LOG" to "call_log",
        "android.permission.READ_EXTERNAL_STORAGE" to "storage",
        "android.permission.WRITE_EXTERNAL_STORAGE" to "storage",
        "android.permission.READ_MEDIA_IMAGES" to "storage",
        "android.permission.READ_MEDIA_VIDEO" to "storage",
        "android.permission.READ_MEDIA_AUDIO" to "storage",
        "android.permission.READ_PHONE_STATE" to "phone",
        "android.permission.READ_PHONE_NUMBERS" to "phone",
        "android.permission.READ_CALENDAR" to "calendar",
        "android.permission.WRITE_CALENDAR" to "calendar"
    )

    /**
     * @param permissions Danh sách các quyền app yêu cầu
     * @param predictedLabels Map các nhãn model dự đoán được và câu chứng minh
     * @return Danh sách các permission bị MISMATCH (ứng dụng yêu cầu nhưng policy không nhắc tới)
     */
    fun analyze(permissions: List<String>, predictedLabels: Map<String, String>): List<String> {
        val mismatchedPermissions = mutableListOf<String>()

        for (permission in permissions) {
            val mappedLabel = PERMISSION_TO_LABEL_MAP[permission]
            if (mappedLabel != null) {
                if (!predictedLabels.containsKey(mappedLabel)) {
                    mismatchedPermissions.add(permission)
                }
            }
        }
        return mismatchedPermissions.distinct()
    }
}
