package com.example.mobileprivacyscanner.repository

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Quản lý trạng thái feedback cho từng bằng chứng
object EvidenceFeedbackManager {

    private const val TAG = "EvidenceFeedback"
    private const val CSV_FILENAME = "evidence_feedback.csv"
    private val CSV_HEADER = "timestamp,app_package,label_key,evidence_text,dislike_reason\n"

    // Hiển thị phần đánh giá cho người dùng
    const val FEEDBACK_ENABLED = true

    /** Trạng thái feedback trong phiên hiện tại: key = evidenceId → FeedbackState */
    private val sessionState = mutableMapOf<String, FeedbackState>()

    enum class FeedbackState { NONE, LIKED, DISLIKED }

    /** Tạo ID duy nhất cho một bằng chứng trong ngữ cảnh label */
    fun evidenceId(packageName: String, labelKey: String, evidenceText: String): String {
        return "${packageName}::${labelKey}::${evidenceText.hashCode()}"
    }

    /** Lấy trạng thái feedback hiện tại của một bằng chứng */
    fun getState(evidenceId: String): FeedbackState {
        return sessionState[evidenceId] ?: FeedbackState.NONE
    }

    /** Ghi nhận LIKE */
    fun like(evidenceId: String) {
        sessionState[evidenceId] = FeedbackState.LIKED
        Log.d(TAG, "LIKED: $evidenceId")
    }

    /** Ghi nhận DISLIKE và lưu vào CSV */
    fun dislike(
        context: Context,
        evidenceId: String,
        packageName: String,
        labelKey: String,
        evidenceText: String,
        reason: String
    ) {
        sessionState[evidenceId] = FeedbackState.DISLIKED
        appendToCsv(context, packageName, labelKey, evidenceText, reason)
        Log.d(TAG, "DISLIKED: $evidenceId | reason: $reason")
    }

    /** Huỷ feedback (trở về NONE) */
    fun clearFeedback(evidenceId: String) {
        sessionState.remove(evidenceId)
    }

    /** Lấy đường dẫn file CSV */
    fun getCsvFile(context: Context): File {
        return File(context.filesDir, CSV_FILENAME)
    }

    /** Kiểm tra xem file CSV có tồn tại không */
    fun hasFeedbackData(context: Context): Boolean {
        return getCsvFile(context).exists()
    }

    // ─── Private helpers ────────────────────────────────────────────────────

    private fun appendToCsv(
        context: Context,
        packageName: String,
        labelKey: String,
        evidenceText: String,
        reason: String
    ) {
        try {
            val file = getCsvFile(context)
            val needsHeader = !file.exists() || file.length() == 0L

            FileWriter(file, true).use { writer ->
                if (needsHeader) writer.write(CSV_HEADER)
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                    .format(Date())
                // Escape CSV fields (wrap with quotes, escape internal quotes)
                val row = listOf(timestamp, packageName, labelKey, evidenceText, reason)
                    .joinToString(",") { field -> "\"${field.replace("\"", "\"\"")}\"" }
                writer.write("$row\n")
            }
            Log.d(TAG, "Saved dislike to CSV: ${file.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write feedback CSV", e)
        }
    }
}
