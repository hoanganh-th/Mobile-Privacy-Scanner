package com.example.mobileprivacyscanner.ui.util

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.mobileprivacyscanner.R

/**
 * Utility functions shared across analysis result screens.
 * Handles color/badge mappings for risk, sensitivity, and severity values.
 */
object AnalysisUiUtils {

    fun formatScore(score: Double): String {
        val df = java.text.DecimalFormat("0.##", java.text.DecimalFormatSymbols(java.util.Locale.US))
        return df.format(score)
    }

    // ── Risk Level ───────────────────────────────────────────────────────────

    fun getRiskColor(context: Context, riskLevel: String): Int = when (riskLevel.uppercase()) {
        "LOW"      -> ContextCompat.getColor(context, R.color.risk_low)
        "MEDIUM"   -> ContextCompat.getColor(context, R.color.risk_medium)
        "HIGH"     -> ContextCompat.getColor(context, R.color.risk_high)
        else       -> ContextCompat.getColor(context, R.color.risk_medium)
    }

    fun getRiskScoreCardDrawable(riskLevel: String): Int = when (riskLevel.uppercase()) {
        "LOW"             -> R.drawable.bg_score_card_green
        "HIGH"            -> R.drawable.bg_score_card_red
        else              -> R.drawable.bg_score_card_orange
    }

    // ── Sensitivity ──────────────────────────────────────────────────────────

    fun getSensitivityColor(context: Context, sensitivity: String): Int =
        when (sensitivity.lowercase()) {
            "high"   -> ContextCompat.getColor(context, R.color.sensitivity_high)
            "medium" -> ContextCompat.getColor(context, R.color.sensitivity_medium)
            "low"    -> ContextCompat.getColor(context, R.color.sensitivity_low)
            else     -> ContextCompat.getColor(context, R.color.text_hint)
        }

    fun getSensitivityBgDrawable(sensitivity: String): Int = when (sensitivity.lowercase()) {
        "high"   -> R.drawable.bg_badge_red
        "medium" -> R.drawable.bg_badge_yellow
        "low"    -> R.drawable.bg_badge_green
        else     -> R.drawable.bg_badge_blue
    }

    fun getSensitivityLabel(sensitivity: String): String = when (sensitivity.lowercase()) {
        "high"   -> "CAO"
        "medium" -> "TRUNG BÌNH"
        "low"    -> "THẤP"
        else     -> sensitivity.uppercase()
    }

    // ── Severity ─────────────────────────────────────────────────────────────

    fun getSeverityColor(context: Context, severity: String): Int =
        when (severity.uppercase()) {
            "HIGH"    -> ContextCompat.getColor(context, R.color.severity_high)
            "MEDIUM"  -> ContextCompat.getColor(context, R.color.severity_medium)
            "LOW"     -> ContextCompat.getColor(context, R.color.severity_low)
            "NONE"    -> ContextCompat.getColor(context, R.color.severity_none)
            else      -> ContextCompat.getColor(context, R.color.text_hint)
        }

    fun getSeverityBgDrawable(severity: String): Int = when (severity.uppercase()) {
        "HIGH"   -> R.drawable.bg_badge_red
        "MEDIUM" -> R.drawable.bg_badge_orange
        "LOW"    -> R.drawable.bg_badge_yellow
        "NONE"   -> R.drawable.bg_badge_green
        else     -> R.drawable.bg_badge_blue
    }

    // ── Consistency ──────────────────────────────────────────────────────────

    fun getConsistencyColor(context: Context, consistency: String): Int =
        when (consistency.uppercase()) {
            "MATCH"    -> ContextCompat.getColor(context, R.color.severity_none)
            "MISMATCH" -> ContextCompat.getColor(context, R.color.severity_high)
            "PARTIAL"  -> ContextCompat.getColor(context, R.color.severity_low)
            else       -> ContextCompat.getColor(context, R.color.text_hint)
        }

    fun getConsistencyBgDrawable(consistency: String): Int = when (consistency.uppercase()) {
        "MATCH"    -> R.drawable.bg_badge_green
        "MISMATCH" -> R.drawable.bg_badge_red
        "PARTIAL"  -> R.drawable.bg_badge_yellow
        else       -> R.drawable.bg_badge_blue
    }

    // ── Policy Status ────────────────────────────────────────────────────────

    fun getPolicyStatusLabel(status: String): String = when (status.lowercase()) {
        "collected"     -> "Thu thập"
        "denied"        -> "Từ chối"
        "not_mentioned" -> "Không đề cập"
        "mentioned"     -> "Đề cập"
        "unclear"       -> "Không rõ ràng"
        else            -> status
    }

    fun getPolicyStatusBgDrawable(status: String): Int = when (status.lowercase()) {
        "collected"     -> R.drawable.bg_badge_red
        "denied"        -> R.drawable.bg_badge_orange
        "not_mentioned" -> R.drawable.bg_badge_yellow
        "mentioned"     -> R.drawable.bg_badge_green
        "unclear"       -> R.drawable.bg_badge_yellow
        else            -> R.drawable.bg_badge_blue
    }

    fun getPolicyStatusColor(context: Context, status: String): Int = when (status.lowercase()) {
        "collected"     -> ContextCompat.getColor(context, R.color.dangerous_badge)
        "denied"        -> ContextCompat.getColor(context, R.color.severity_medium)
        "not_mentioned" -> ContextCompat.getColor(context, R.color.severity_low)
        "mentioned"     -> ContextCompat.getColor(context, R.color.safe_badge)
        "unclear"       -> ContextCompat.getColor(context, R.color.severity_low)
        else            -> ContextCompat.getColor(context, R.color.text_hint)
    }

    // ── Tracker Category Color ────────────────────────────────────────────────

    fun getTrackerCategoryColorRes(category: String): Int = when (category.lowercase()) {
        "analytics"       -> R.color.tracker_analytics
        "advertising"     -> R.color.tracker_advertising
        "crash"           -> R.color.tracker_crash
        "fingerprinting"  -> R.color.tracker_fingerprinting
        "profiling"       -> R.color.tracker_profiling
        "location"        -> R.color.tracker_location
        "social"          -> R.color.tracker_social
        else              -> R.color.tracker_unknown
    }

    // ── TextView badge applier ────────────────────────────────────────────────

    fun applyBadge(
        tv: TextView,
        text: String,
        bgDrawableRes: Int,
        textColorRes: Int,
        context: Context
    ) {
        tv.text = text
        tv.setBackgroundResource(bgDrawableRes)
        tv.setTextColor(ContextCompat.getColor(context, textColorRes))
        tv.visibility = View.VISIBLE
    }
}
