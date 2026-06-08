package com.example.mobileprivacyscanner

import kotlin.math.roundToInt

/**
 * Enum mức độ rủi ro chung — dùng xuyên suốt Quick Analysis module.
 */
enum class RiskLevel(val displayName: String) {
    SAFE("An toàn"),
    LOW("Thấp"),
    MEDIUM("Trung bình"),
    HIGH("Cao")
}

// ── Sub-results cho từng module ──────────────────────────────────────────────

/**
 * Kết quả phân tích policy từ TinyBERT ONNX.
 *
 * @param predictedLabels Nhãn được dự đoán (e.g. COLLECTION, SHARING)
 * @param confidence      Độ tin cậy cao nhất (0.0–1.0)
 * @param policyUrl       URL policy đã phân tích (null nếu không tìm thấy)
 * @param riskLevel       Mức độ rủi ro suy ra từ labels
 * @param analysisTimeMs  Thời gian phân tích (ms)
 * @param skipped         True nếu không tìm được policy URL hoặc model chưa init
 */
data class PolicyQuickResult(
    val predictedLabels: Map<String, String>,
    val confidence: Double,
    val policyUrl: String?,
    val riskLevel: RiskLevel,
    val analysisTimeMs: Long,
    val skipped: Boolean = false,
    val mismatchedPermissions: List<String> = emptyList(),
    val isConsistent: Boolean = true
) {
    companion object {
        /** Labels nguy hiểm → góp phần tăng risk */
        val HIGH_RISK_LABELS = setOf("location", "contacts", "camera", "microphone", "call_log")

        fun fromQuickPolicyAnalysis(
            result: QuickPolicyAnalysis,
            policyUrl: String?,
            mismatchedPermissions: List<String> = emptyList()
        ): PolicyQuickResult {
            val isConsistent = mismatchedPermissions.isEmpty()
            
            val riskLevel = when {
                !isConsistent -> RiskLevel.HIGH // Ứng dụng yêu cầu quyền nhưng không phát hiện nhãn
                result.predictedLabels.isEmpty() -> RiskLevel.SAFE
                result.predictedLabels.keys.any { it in HIGH_RISK_LABELS } -> RiskLevel.MEDIUM // Nhất quán nhưng lấy dữ liệu nhạy cảm
                else -> RiskLevel.LOW
            }
            
            return PolicyQuickResult(
                predictedLabels = result.predictedLabels,
                confidence      = result.confidence,
                policyUrl       = policyUrl,
                riskLevel       = riskLevel,
                analysisTimeMs  = result.analysisTime,
                skipped         = result.predictedLabels.isEmpty() && result.confidence == 0.0,
                mismatchedPermissions = mismatchedPermissions,
                isConsistent    = isConsistent
            )
        }
    }
}

/**
 * Kết quả phân tích permission.
 *
 * @param totalCount         Tổng số permission được khai báo
 * @param dangerousPermissions Danh sách tên permission nguy hiểm (hiển thị đẹp)
 * @param riskLevel          Mức độ rủi ro
 */
data class PermissionQuickResult(
    val totalCount: Int,
    val dangerousPermissions: List<String>,
    val riskLevel: RiskLevel,
    /** Full list of all permissions as PermissionItem — used by PermissionAnalysisAdapter */
    val allPermissions: List<PermissionItem> = emptyList()
)

/**
 * Kết quả phân tích tracker.
 *
 * @param totalCount         Tổng số tracker phát hiện
 * @param byCategory         Số lượng theo category
 * @param highRiskCategories Categories nguy hiểm được phát hiện
 * @param riskLevel          Mức độ rủi ro
 */
data class TrackerQuickResult(
    val totalCount: Int,
    val byCategory: Map<TrackerCategory, Int>,
    val highRiskCategories: List<TrackerCategory>,
    val riskLevel: RiskLevel,
    /** Full list of detected trackers as TrackerItem — used by TrackerAnalysisAdapter */
    val trackerList: List<TrackerItem> = emptyList()
)

// ── Kết quả tổng hợp ─────────────────────────────────────────────────────────

/**
 * Kết quả tổng hợp của toàn bộ Quick Analysis module.
 *
 * @param packageName      Package của app đã phân tích
 * @param appName          Tên hiển thị của app
 * @param overallRiskLevel Mức độ rủi ro tổng hợp (max của 3 module)
 * @param policyResult     Kết quả phân tích policy
 * @param permissionResult Kết quả phân tích permission
 * @param trackerResult    Kết quả phân tích tracker
 * @param totalTimeMs      Tổng thời gian phân tích
 */
data class QuickAnalysisResult(
    val packageName: String,
    val appName: String,
    val overallRiskLevel: RiskLevel,
    val policyResult: PolicyQuickResult,
    val permissionResult: PermissionQuickResult,
    val trackerResult: TrackerQuickResult,
    val totalTimeMs: Long
) {
    companion object {
        const val EXTRA_JSON = "quick_analysis_result_json"

        /** Tính overall risk = max của 3 module */
        fun computeOverallRisk(
            policy: PolicyQuickResult,
            permission: PermissionQuickResult,
            tracker: TrackerQuickResult
        ): RiskLevel {
            val levels = listOf(policy.riskLevel, permission.riskLevel, tracker.riskLevel)
            /** Trung bình ordinal của 3 tiêu chí, làm tròn về mức gần nhất.
             *  Ví dụ: SAFE(0)+LOW(1)+HIGH(3) = 4/3 ≈ 1.3 → LOW
             *          LOW(1)+MEDIUM(2)+HIGH(3) = 6/3 = 2.0 → MEDIUM
             */
            val avgOrdinal = levels.map { it.ordinal }.average().roundToInt()
                .coerceIn(0, RiskLevel.entries.lastIndex)
            return RiskLevel.entries[avgOrdinal]
        }
    }
}
