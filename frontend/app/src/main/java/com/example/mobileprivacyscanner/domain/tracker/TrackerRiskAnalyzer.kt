package com.example.mobileprivacyscanner.domain.tracker

import android.util.Log
import com.example.mobileprivacyscanner.data.RiskLevel
import com.example.mobileprivacyscanner.data.TrackerCategory
import com.example.mobileprivacyscanner.data.TrackerItem
import com.example.mobileprivacyscanner.data.TrackerQuickResult
import com.example.mobileprivacyscanner.data.TrackerScanResult

// Phân tích tracker và đánh giá rủi ro dựa trên loại tracker được phát hiện.
object TrackerRiskAnalyzer {

    private const val TAG = "TrackerRiskAnalyzer"

    // Nhóm đỏ — critical: FINGERPRINTING
    private val CRITICAL_CATEGORIES = setOf(
        TrackerCategory.FINGERPRINTING
    )

    // Nhóm cam — high: LOCATION, PROFILING
    private val HIGH_CATEGORIES = setOf(
        TrackerCategory.LOCATION,
        TrackerCategory.PROFILING
    )

    // Nhóm vàng — medium: SOCIAL, ADVERTISING
    private val MEDIUM_CATEGORIES = setOf(
        TrackerCategory.SOCIAL,
        TrackerCategory.ADVERTISING
    )

    // Nhóm xanh — low: ANALYTICS, CRASH_REPORTING, UNKNOWN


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
