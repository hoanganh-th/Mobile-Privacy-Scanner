package com.example.mobileprivacyscanner

import android.util.Log

/**
 * Phân tích rủi ro từ danh sách tracker đã phát hiện.
 *
 * Phân loại 4 nhóm theo màu sắc và mức rủi ro:
 *   🔴 CRITICAL : FINGERPRINTING                    → RiskLevel.HIGH (ưu tiên tuyệt đối)
 *   🟠 HIGH     : LOCATION, PROFILING               → RiskLevel.HIGH
 *   🟡 MEDIUM   : SOCIAL, ADVERTISING               → RiskLevel.MEDIUM
 *   🟢 LOW      : ANALYTICS, CRASH_REPORTING        → RiskLevel.LOW
 *   ⚫ UNKNOWN  : UNKNOWN                           → RiskLevel.LOW
 */
object TrackerRiskAnalyzer {

    private const val TAG = "TrackerRiskAnalyzer"

    /** 🔴 Nhóm đỏ — critical: định danh thiết bị không cần consent */
    private val CRITICAL_CATEGORIES = setOf(
        TrackerCategory.FINGERPRINTING
    )

    /** 🟠 Nhóm cam — high: xâm phạm vị trí / hồ sơ hành vi */
    private val HIGH_CATEGORIES = setOf(
        TrackerCategory.LOCATION,
        TrackerCategory.PROFILING
    )

    /** 🟡 Nhóm vàng — medium: theo dõi quảng cáo / mạng xã hội */
    private val MEDIUM_CATEGORIES = setOf(
        TrackerCategory.SOCIAL,
        TrackerCategory.ADVERTISING
    )

    // 🟢 Nhóm xanh — low: ANALYTICS, CRASH_REPORTING, UNKNOWN

    /**
     * Phân tích [TrackerScanResult] và trả về [TrackerQuickResult].
     */
    fun analyze(scanResult: TrackerScanResult): TrackerQuickResult {
        val trackers = scanResult.trackers

        val byCategory = trackers
            .groupBy { it.category }
            .mapValues { (_, list) -> list.size }

        // highRiskCategories dùng cho TrackerQuickResult (cam + đỏ)
        val highRiskFound = (CRITICAL_CATEGORIES + HIGH_CATEGORIES).filter { cat ->
            (byCategory[cat] ?: 0) > 0
        }

        val riskLevel = when {
            trackers.isEmpty()                                   -> RiskLevel.SAFE
            trackers.any { it.category in CRITICAL_CATEGORIES } -> RiskLevel.HIGH
            trackers.any { it.category in HIGH_CATEGORIES }     -> RiskLevel.HIGH
            trackers.any { it.category in MEDIUM_CATEGORIES }   -> RiskLevel.MEDIUM
            else                                                 -> RiskLevel.LOW
        }

        val trackerItems = trackers.map { info ->
            TrackerItem(
                name              = info.name,
                category          = info.category.name,
                website           = info.website,
                signaturesMatched = listOf(info.packageSignature),
                riskScore         = when (info.category) {
                    in CRITICAL_CATEGORIES -> 4
                    in HIGH_CATEGORIES     -> 3
                    in MEDIUM_CATEGORIES   -> 2
                    else                   -> 1
                },
                isCounted         = true
            )
        }

        Log.d(TAG, "Tracker: total=${trackers.size}, highRisk=${highRiskFound.size}, risk=$riskLevel")

        return TrackerQuickResult(
            totalCount         = trackers.size,
            byCategory         = byCategory,
            highRiskCategories = highRiskFound,
            riskLevel          = riskLevel,
            trackerList        = trackerItems
        )
    }
}
