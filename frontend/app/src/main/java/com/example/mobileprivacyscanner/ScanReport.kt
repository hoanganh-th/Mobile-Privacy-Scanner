package com.example.mobileprivacyscanner

import com.google.gson.annotations.SerializedName

// ─── Root response ────────────────────────────────────────────────────────────

/**
 * Root response object returned by the backend after analysis.
 * Maps to the top-level fields of the API JSON response.
 */
data class ScanReport(
    @SerializedName("package_name") val packageName: String,
    @SerializedName("app_name") val appName: String,
    @SerializedName("version_name") val versionName: String,
    @SerializedName("version_code") val versionCode: Int,
    @SerializedName("score") val score: ScoreReport,
    @SerializedName("display") val display: DisplayReport,
    @SerializedName("policy_available") val policyAvailable: Boolean,
    @SerializedName("policy_url") val policyUrl: String?,
    @SerializedName("policy_error") val policyError: String?
)

// ─── Score ────────────────────────────────────────────────────────────────────

data class ScoreReport(
    @SerializedName("total_score") val totalScore: Double,
    @SerializedName("risk_level") val riskLevel: String,
    @SerializedName("criterion_1") val criterion1: Criterion1Score,
    @SerializedName("criterion_2") val criterion2: Criterion2Score,
    @SerializedName("criterion_3") val criterion3: Criterion3Score
)

data class Criterion1Score(
    @SerializedName("score") val score: Double,
    @SerializedName("permission") val permission: PermissionScore,
    @SerializedName("tracker") val tracker: TrackerScore
)

data class PermissionScore(
    @SerializedName("total_permissions") val totalPermissions: Int,
    @SerializedName("dangerous_permissions") val dangerousPermissions: Int,
    @SerializedName("score") val score: Double
)

data class TrackerScore(
    @SerializedName("total_risky_trackers") val totalRiskyTrackers: Int,
    @SerializedName("score") val score: Double
)

data class Criterion2Score(
    @SerializedName("score") val score: Double,
    @SerializedName("breakdown") val breakdown: SensitivityBreakdown
)

data class SensitivityBreakdown(
    @SerializedName("high_count") val highCount: Int,
    @SerializedName("medium_count") val mediumCount: Int,
    @SerializedName("low_count") val lowCount: Int
)

data class Criterion3Score(
    @SerializedName("score") val score: Double,
    @SerializedName("findings") val findings: ConsistencyFindings
)

data class ConsistencyFindings(
    @SerializedName("high") val high: Int,
    @SerializedName("medium") val medium: Int,
    @SerializedName("low") val low: Int,
    @SerializedName("none") val none: Int
)

// ─── Display ──────────────────────────────────────────────────────────────────

data class DisplayReport(
    @SerializedName("risk_description") val riskDescription: String,
    @SerializedName("overall_explanation") val overallExplanation: String,
    @SerializedName("criteria") val criteria: List<CriteriaSummary>,
    @SerializedName("criterion_1") val criterion1: Criterion1Display,
    @SerializedName("criterion_2") val criterion2: Criterion2Display,
    @SerializedName("criterion_3") val criterion3: Criterion3Display
)

data class CriteriaSummary(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("score") val score: Double,
    @SerializedName("max_score") val maxScore: Int,
    @SerializedName("definition") val definition: String,
    @SerializedName("summary_text") val summaryText: String,
    @SerializedName("has_issue") val hasIssue: Boolean
)

// ─── Criterion 1 Display ─────────────────────────────────────────────────────

data class Criterion1Display(
    @SerializedName("score") val score: Double,
    @SerializedName("permission_score") val permissionScore: Double,
    @SerializedName("tracker_score") val trackerScore: Double,
    @SerializedName("total_permissions") val totalPermissions: Int,
    @SerializedName("dangerous_permissions") val dangerousPermissions: Int,
    @SerializedName("permission_list") val permissionList: List<PermissionItem>,
    @SerializedName("trackers") val trackers: List<TrackerItem>,
    @SerializedName("explanation") val explanation: String
)

data class PermissionItem(
    @SerializedName("name") val name: String,
    @SerializedName("short_name") val shortName: String,
    @SerializedName("is_dangerous") val isDangerous: Boolean,
    @SerializedName("description") val description: String? = null
)

data class TrackerItem(
    @SerializedName("name") val name: String,
    @SerializedName("category") val category: String,
    @SerializedName("website") val website: String,
    @SerializedName("signatures_matched") val signaturesMatched: List<String>,
    @SerializedName("risk_score") val riskScore: Int,
    @SerializedName("is_counted") val isCounted: Boolean
)

// ─── Criterion 2 Display ─────────────────────────────────────────────────────

data class Criterion2Display(
    @SerializedName("score") val score: Double,
    @SerializedName("high_count") val highCount: Int,
    @SerializedName("medium_count") val mediumCount: Int,
    @SerializedName("low_count") val lowCount: Int,
    @SerializedName("aggregated_data_types") val aggregatedDataTypes: List<AggregatedDataType>,
    @SerializedName("mapped_permissions") val mappedPermissions: List<MappedPermission>,
    @SerializedName("explanation") val explanation: String
)

data class AggregatedDataType(
    @SerializedName("key") val key: String,
    @SerializedName("label") val label: String,
    @SerializedName("sensitivity") val sensitivity: String,
    @SerializedName("score") val score: Int,
    @SerializedName("permissions") val permissions: List<String>
)

data class MappedPermission(
    @SerializedName("permission") val permission: String,
    @SerializedName("short_name") val shortName: String,
    @SerializedName("description") val description: String,
    @SerializedName("data_types") val dataTypes: List<DataTypeRef>,
    @SerializedName("dominant_sensitivity") val dominantSensitivity: String,
    @SerializedName("dominant_score") val dominantScore: Int
)

data class DataTypeRef(
    @SerializedName("key") val key: String,
    @SerializedName("label") val label: String,
    @SerializedName("sensitivity") val sensitivity: String,
    @SerializedName("score") val score: Int
)

// ─── Criterion 3 Display ─────────────────────────────────────────────────────

data class Criterion3Display(
    @SerializedName("score") val score: Double,
    @SerializedName("policy_available") val policyAvailable: Boolean,
    @SerializedName("policy_url") val policyUrl: String?,
    @SerializedName("policy_error") val policyError: String?,
    @SerializedName("high_findings") val highFindings: Int,
    @SerializedName("medium_findings") val mediumFindings: Int,
    @SerializedName("low_findings") val lowFindings: Int,
    @SerializedName("none_findings") val noneFindings: Int,
    @SerializedName("matched") val matched: Int,
    @SerializedName("partial") val partial: Int,
    @SerializedName("mismatched") val mismatched: Int,
    @SerializedName("info") val info: Int,
    @SerializedName("labels") val labels: List<ConsistencyLabel>,
    @SerializedName("explanation") val explanation: String
)

data class ConsistencyLabel(
    @SerializedName("label_key") val labelKey: String,
    @SerializedName("label_name") val labelName: String,
    @SerializedName("detected") val detected: Boolean,
    @SerializedName("confidence") val confidence: Double,
    @SerializedName("policy_status") val policyStatus: String,
    @SerializedName("evidence") val evidence: List<String>,
    @SerializedName("negated_evidence") val negatedEvidence: List<String>,
    @SerializedName("analysis_mode") val analysisMode: String,
    @SerializedName("consistency") val consistency: String?,
    @SerializedName("severity") val severity: String?,
    @SerializedName("max_severity") val maxSeverity: String,
    @SerializedName("label_explanation") val labelExplanation: String?,
    @SerializedName("app_has_any_permission") val appHasAnyPermission: Boolean?,
    @SerializedName("permission_findings") val permissionFindings: List<PermissionFinding>
)

data class PermissionFinding(
    @SerializedName("permission") val permission: String,
    @SerializedName("short_name") val shortName: String,
    @SerializedName("policy_status") val policyStatus: String,
    @SerializedName("app_has_permission") val appHasPermission: Boolean,
    @SerializedName("consistency") val consistency: String,
    @SerializedName("severity") val severity: String,
    @SerializedName("severity_score") val severityScore: Int,
    @SerializedName("confidence") val confidence: Double,
    @SerializedName("evidence") val evidence: List<String>,
    @SerializedName("negated_evidence") val negatedEvidence: List<String>,
    @SerializedName("explanation") val explanation: String
)
