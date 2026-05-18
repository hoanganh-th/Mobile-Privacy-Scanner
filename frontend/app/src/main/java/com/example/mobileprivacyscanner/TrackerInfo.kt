package com.example.mobileprivacyscanner

/**
 * Enum representing the category/type of a tracker SDK
 */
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

/**
 * Represents a single detected tracker inside an APK
 *
 * @param name        Human-readable name of the tracker (e.g., "Firebase Analytics")
 * @param category    Category of the tracker
 * @param packageSignature The class package prefix that matched (e.g., "com.google.firebase.analytics")
 * @param matchedClasses  List of DEX class names that triggered the detection
 * @param website     Tracker's documentation/homepage URL
 */
data class TrackerInfo(
    val name: String,
    val category: TrackerCategory,
    val packageSignature: String,
    val matchedClasses: List<String>,
    val website: String = ""
) {
    /** Convenience: how many DEX classes were matched */
    val matchCount: Int get() = matchedClasses.size
}

/**
 * Wrapper holding the full result of an APK tracker scan
 *
 * @param packageName    Package name of the scanned app
 * @param apkPath        Filesystem path of the APK file that was scanned
 * @param trackers       List of trackers found (empty = clean)
 * @param scanDurationMs Time taken for the scan in milliseconds
 * @param error          Non-null if the scan failed with an error message
 */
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
