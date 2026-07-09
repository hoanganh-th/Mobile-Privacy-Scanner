package com.example.mobileprivacyscanner.network

import android.content.pm.PackageManager
import com.example.mobileprivacyscanner.data.AppInfo
import com.example.mobileprivacyscanner.data.ApplicationPayload
import com.example.mobileprivacyscanner.data.PermissionDetail
import com.example.mobileprivacyscanner.data.PermissionPayload
import com.example.mobileprivacyscanner.data.PermissionsPayload
import com.example.mobileprivacyscanner.data.ScanPayload
import com.example.mobileprivacyscanner.data.TrackerInfo
import com.example.mobileprivacyscanner.data.TrackerPayload
import com.example.mobileprivacyscanner.data.TrackerScanResult
import com.example.mobileprivacyscanner.data.TrackersPayload

/**
 * Tổng hợp các dữ liệu đã thu thập từ frontend thành [ScanPayload] –
 * cấu trúc JSON chuẩn để gửi lên backend phân tích.
 *
 * Chịu trách nhiệm duy nhất: mapping, không thực hiện I/O.
 */
object PayloadBuilder {

    /**
     * Tạo [ScanPayload] từ dữ liệu đã có sẵn.
     *
     * @param appInfo          Thông tin cơ bản của ứng dụng
     * @param permissionDetails Danh sách quyền
     * @param trackerResult    Kết quả quét tracker từ [TrackerAnalyzer]
     * @param packageManager   Dùng để bổ sung `permission_group` nếu chưa có
     */
    fun build(
        appInfo: AppInfo,
        permissionDetails: List<PermissionDetail>,
        trackerResult: TrackerScanResult?,
        packageManager: PackageManager
    ): ScanPayload {

        // ── Permissions ───────────────────────────────────────────────────────
        val permissionPayloads = permissionDetails.map { perm ->
            PermissionPayload(
                name = perm.name,
                isDangerous = perm.isDangerous
            )
        }

        // ── Trackers ──────────────────────────────────────────────────────────
        val trackers = trackerResult?.trackers ?: emptyList()
        val trackerPayloads = trackers.map { tracker ->
            TrackerPayload(
                name = tracker.name,
                // category là enum – chuyển về String dạng UPPER_CASE khớp backend
                category = tracker.category.name,
                // signatures_matched: dùng package prefix chuẩn (dot-notation) thay vì slash
                signaturesMatched = normaliseSignatures(tracker),
                website = tracker.website
            )
        }

        return ScanPayload(
            application = ApplicationPayload(
                packageName = appInfo.packageName,
                appName = appInfo.name,
                versionName = appInfo.versionName,
                versionCode = appInfo.versionCode,
                permissions = PermissionsPayload(
                    totalCount = permissionPayloads.size,
                    list = permissionPayloads
                ),
                trackers = TrackersPayload(
                    totalCount = trackerPayloads.size,
                    list = trackerPayloads
                )
            )
        )
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Chuyển đổi slash-notation DEX class path sang dot-notation package name
     * để khớp với định dạng `signatures_matched` mà backend mong đợi.
     *
     * Ví dụ: "com/google/firebase/analytics" → "com.google.firebase.analytics"
     *
     * Dùng [TrackerInfo.packageSignature] (prefix chính của tracker, ít noise nhất)
     * thay vì toàn bộ matched classes.
     */
    private fun normaliseSignatures(tracker: TrackerInfo): List<String> {
        // packageSignature là prefix chính (e.g. "com/google/firebase/analytics")
        // Trả về dạng dot-notation để dễ đọc hơn phía backend
        val mainSignature = tracker.packageSignature.replace('/', '.')
        return listOf(mainSignature)
    }
}
