package com.example.mobileprivacyscanner.data


enum class TrackerCategory(val displayName: String) {
    ANALYTICS("Analytics"),
    ADVERTISING("Advertising"),
    CRASH_REPORTING("Crash Reporting"),
    FINGERPRINTING("Fingerprinting"),
    PROFILING("Profiling"),
    LOCATION("Location"),
    SOCIAL("Social"),
    UNKNOWN("Unknown")
}

// Kết quả phân tích tracker
data class TrackerInfo(
    val name: String,
    val category: TrackerCategory,
    val packageSignature: String,
    val matchedClasses: List<String>,
    val website: String = ""
) {

    val matchCount: Int get() = matchedClasses.size
}

// Kết quả quét tracker của một app
data class TrackerScanResult(
    val packageName: String,
    val apkPath: String,
    val trackers: List<TrackerInfo>,
    val scanDurationMs: Long = 0L,
    val error: String? = null
) {
    val isClean: Boolean get() = error == null && trackers.isEmpty()
    val hasFailed: Boolean get() = error != null
}
