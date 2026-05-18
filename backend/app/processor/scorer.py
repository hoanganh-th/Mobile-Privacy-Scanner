"""
processor/scorer.py

Module chấm điểm rủi ro quyền riêng tư ứng dụng di động.

Nguyên tắc: Điểm càng cao, rủi ro càng lớn (0–100).

Tham chiếu: scoring_framework.md

Input (3 Pydantic models từ các processor upstream):
  - DataMapperOutput       → Tiêu chí 1.1 (Permissions) + Tiêu chí 2 (Data Sensitivity)
  - List[TrackerItem]      → Tiêu chí 1.2 (Trackers)
  - ConsistencyResult      → Tiêu chí 3 (Consistency)

Output:
  - RiskScoreResult        → Điểm từng tiêu chí + tổng điểm + mức độ rủi ro
"""

import logging
from typing import List

from app.schemas.request import TrackerItem
from app.schemas.response import (
    # Input models (từ các processor khác)
    DataMapperOutput,
    ConsistencyResult,
    # Output models (scoring)
    PermissionScore,
    TrackerScore,
    PermissionTrackerScore,
    SensitivityBreakdown,
    DataSensitivityScore,
    ConsistencyFindingCount,
    ConsistencyScore,
    RiskScoreResult,
)

logger = logging.getLogger(__name__)

# ─── Constants ────────────────────────────────────────────────────────────────

# Tiêu chí 1.1 — Permissions
_SCORE_PER_ANY_PERMISSION = 0.5
_SCORE_PER_DANGEROUS_PERMISSION = 1.0
_MAX_PERMISSION_COUNT_SCORE = 5.0
_MAX_DANGEROUS_PERMISSION_SCORE = 5.0
_MAX_PERMISSION_SCORE = 10.0

# Tiêu chí 1.2 — Trackers (điểm theo loại, per unique type detected)
_TRACKER_TYPE_SCORES: dict = {
    "fingerprinting": 5,
    "profiling":      4,
    "location":       4,
    "advertising":    2,
    "social":         2,
    "analytics":      1,
    # Các loại sau không cộng điểm:
    # "crash_reporting": 0, "unknown": 0
}
_SCORE_PER_TRACKER_INSTANCE = 1.0
_MAX_TRACKER_COUNT_SCORE = 5.0
_MAX_TRACKER_TYPE_SCORE = 15.0
_MAX_TRACKER_SCORE = 20.0

# Tiêu chí 1 tổng
_MAX_CRITERION_1_SCORE = 30.0

# Tiêu chí 2 — Data Sensitivity (điểm theo DataType, từ scoring_framework.md)
_SENSITIVITY_SCORE_MAP: dict = {
    "high":   8,
    "medium": 4,
    "low":    1,
}
_MAX_CRITERION_2_SCORE = 30.0

# Tiêu chí 3 — Consistency (điểm theo severity của mỗi finding)
_SEVERITY_SCORE_MAP: dict = {
    "HIGH":   15,
    "MEDIUM": 10,
    "LOW":    5,
    "NONE":   0,
}
_MAX_CRITERION_3_SCORE = 40.0

# Risk level thresholds
_RISK_LEVELS = [
    (67, "High"),
    (34, "Medium"),
    (0,  "Low"),
]


# ─── Tiêu chí 1.1: Permissions ───────────────────────────────────────────────

def _score_permissions(
    data_mapper_output: DataMapperOutput,
    dangerous_permission_names: List[str],
) -> PermissionScore:
    """
    Tính điểm tiêu chí 1.1.

    Dùng total_permissions_received (tổng số quyền app yêu cầu) và
    số lượng quyền dangerous từ request payload.

    Lưu ý: DataMapperOutput chỉ chứa các permission map được (dangerous permissions
    thuộc nhóm nhạy cảm). Để đếm TỔNG SỐ permission (kể cả normal), cần
    truyền thêm danh sách quyền gốc. Ở đây dùng total_permissions_received
    từ DataMapperOutput (= len(tất cả permissions gửi lên map).
    Dangerous count lấy từ caller (từ request payload is_dangerous flag).
    """
    total_count = data_mapper_output.total_permissions_received
    dangerous_count = len(dangerous_permission_names)

    # +0.5 mỗi quyền, tối đa 5 điểm
    count_raw = total_count * _SCORE_PER_ANY_PERMISSION
    count_score = min(count_raw, _MAX_PERMISSION_COUNT_SCORE)

    # +1 mỗi quyền dangerous, tối đa 5 điểm
    danger_raw = dangerous_count * _SCORE_PER_DANGEROUS_PERMISSION
    danger_score = min(danger_raw, _MAX_DANGEROUS_PERMISSION_SCORE)

    raw = count_score + danger_score
    score = min(raw, _MAX_PERMISSION_SCORE)

    logger.debug(
        "Permission score: total=%d, dangerous=%d → raw=%.1f, score=%.1f",
        total_count, dangerous_count, raw, score,
    )

    return PermissionScore(
        total_permissions=total_count,
        dangerous_permissions=dangerous_count,
        raw_score=raw,
        score=score,
    )


# ─── Tiêu chí 1.2: Trackers ──────────────────────────────────────────────────

def _score_trackers(trackers: List[TrackerItem]) -> TrackerScore:
    """
    Tính điểm tiêu chí 1.2.

    Bỏ qua Crash Reporting và Unknown.
    Điểm loại tracker: +N điểm cho mỗi loại DUY NHẤT phát hiện
    (không cộng nhiều lần cùng loại).
    Điểm số lượng: +1 mỗi tracker instance rủi ro.
    """
    risky_categories_seen: set = set()
    risky_tracker_count = 0

    for tracker in trackers:
        category_key = tracker.category.lower().replace(" ", "_")
        if category_key in ("crash_reporting", "unknown"):
            continue
        risky_tracker_count += 1
        risky_categories_seen.add(category_key)

    # +1/tracker instance (max 5)
    count_raw = risky_tracker_count * _SCORE_PER_TRACKER_INSTANCE
    count_score = min(count_raw, _MAX_TRACKER_COUNT_SCORE)

    # +N/loại duy nhất (max 15)
    type_raw = sum(
        _TRACKER_TYPE_SCORES.get(cat, 0)
        for cat in risky_categories_seen
    )
    type_score = min(float(type_raw), _MAX_TRACKER_TYPE_SCORE)

    raw = count_score + type_score
    score = min(raw, _MAX_TRACKER_SCORE)

    logger.debug(
        "Tracker score: risky_count=%d, types=%s → type_raw=%d, score=%.1f",
        risky_tracker_count, risky_categories_seen, type_raw, score,
    )

    return TrackerScore(
        total_risky_trackers=risky_tracker_count,
        count_score=count_score,
        type_score=type_score,
        raw_score=raw,
        score=score,
    )


# ─── Tiêu chí 1 tổng hợp ─────────────────────────────────────────────────────

def _score_criterion_1(
    perm_score: PermissionScore,
    tracker_score: TrackerScore,
) -> PermissionTrackerScore:
    raw = perm_score.score + tracker_score.score
    score = min(raw, _MAX_CRITERION_1_SCORE)
    return PermissionTrackerScore(
        permission=perm_score,
        tracker=tracker_score,
        score=score,
    )


# ─── Tiêu chí 2: Data Sensitivity ────────────────────────────────────────────

def _score_data_sensitivity(data_mapper_output: DataMapperOutput) -> DataSensitivityScore:
    """
    Tính điểm tiêu chí 2.

    Dùng aggregated_data_types từ DataMapperOutput.
    Mỗi DataType unique được tính điểm 1 lần theo sensitivity level:
      High=8, Medium=4, Low=1.

    Lưu ý: DataMapper chỉ map Dangerous Permissions → nên aggregated_data_types
    đã phản ánh đúng "Dangerous Permission → DataType" như framework yêu cầu.
    """
    high_count = 0
    medium_count = 0
    low_count = 0

    for dt in data_mapper_output.aggregated_data_types:
        level = dt.sensitivity.lower()
        if level == "high":
            high_count += 1
        elif level == "medium":
            medium_count += 1
        else:
            low_count += 1

    raw = (
        high_count   * _SENSITIVITY_SCORE_MAP["high"]
        + medium_count * _SENSITIVITY_SCORE_MAP["medium"]
        + low_count    * _SENSITIVITY_SCORE_MAP["low"]
    )
    score = min(float(raw), _MAX_CRITERION_2_SCORE)

    logger.debug(
        "Data sensitivity score: high=%d, medium=%d, low=%d → raw=%d, score=%.1f",
        high_count, medium_count, low_count, raw, score,
    )

    return DataSensitivityScore(
        breakdown=SensitivityBreakdown(
            high_count=high_count,
            medium_count=medium_count,
            low_count=low_count,
        ),
        raw_score=float(raw),
        score=score,
    )


# ─── Tiêu chí 3: Consistency ─────────────────────────────────────────────────

def _score_consistency(consistency_result: ConsistencyResult) -> ConsistencyScore:
    """
    Tính điểm tiêu chí 3.

    Duyệt toàn bộ findings trong ConsistencyResult:
      - Nếu label có permission-level findings → dùng severity của từng PermissionFinding.
      - Nếu label chỉ có label-level fallback → dùng severity của LabelFinding.

    Cộng điểm theo severity: HIGH=15, MEDIUM=10, LOW=5, NONE=0.
    """
    high_count = 0
    medium_count = 0
    low_count = 0
    none_count = 0

    for label_finding in consistency_result.labels.values():
        if label_finding.permissions:
            # Permission-level findings (ưu tiên)
            for pf in label_finding.permissions:
                sev = pf.severity.upper()
                if sev == "HIGH":
                    high_count += 1
                elif sev == "MEDIUM":
                    medium_count += 1
                elif sev == "LOW":
                    low_count += 1
                else:
                    none_count += 1
        else:
            # Label-level fallback
            sev = (label_finding.severity or "NONE").upper()
            if sev == "HIGH":
                high_count += 1
            elif sev == "MEDIUM":
                medium_count += 1
            elif sev == "LOW":
                low_count += 1
            else:
                none_count += 1

    raw = (
        high_count   * _SEVERITY_SCORE_MAP["HIGH"]
        + medium_count * _SEVERITY_SCORE_MAP["MEDIUM"]
        + low_count    * _SEVERITY_SCORE_MAP["LOW"]
    )
    score = min(float(raw), _MAX_CRITERION_3_SCORE)

    logger.debug(
        "Consistency score: HIGH=%d, MEDIUM=%d, LOW=%d, NONE=%d → raw=%d, score=%.1f",
        high_count, medium_count, low_count, none_count, raw, score,
    )

    return ConsistencyScore(
        findings=ConsistencyFindingCount(
            high=high_count,
            medium=medium_count,
            low=low_count,
            none=none_count,
        ),
        raw_score=float(raw),
        score=score,
    )


# ─── Risk level classifier ────────────────────────────────────────────────────

def _classify_risk(total_score: float) -> str:
    """Phân loại mức độ rủi ro dựa trên tổng điểm."""
    for threshold, level in _RISK_LEVELS:
        if total_score >= threshold:
            return level
    return "Low"


# ─── Public API ───────────────────────────────────────────────────────────────

def calculate_risk_score(
    data_mapper_output: DataMapperOutput,
    dangerous_permission_names: List[str],
    trackers: List[TrackerItem],
    consistency_result: ConsistencyResult,
) -> RiskScoreResult:
    """
    Tính điểm rủi ro toàn diện cho một ứng dụng.

    Args:
        data_mapper_output:         Kết quả từ DataMapper (permission → data type mapping).
                                    Dùng cho Tiêu chí 1.1 và Tiêu chí 2.
        dangerous_permission_names: Danh sách tên các quyền is_dangerous=True từ payload.
                                    Dùng để đếm số dangerous permissions cho Tiêu chí 1.1.
        trackers:                   Danh sách TrackerItem từ payload.
                                    Dùng cho Tiêu chí 1.2.
        consistency_result:         Kết quả từ ConsistencyAnalyzer.
                                    Dùng cho Tiêu chí 3.

    Returns:
        RiskScoreResult với điểm từng tiêu chí, tổng điểm, và mức độ rủi ro.
    """
    # Tiêu chí 1: Permission & Tracker
    perm_score    = _score_permissions(data_mapper_output, dangerous_permission_names)
    tracker_score = _score_trackers(trackers)
    criterion_1   = _score_criterion_1(perm_score, tracker_score)

    # Tiêu chí 2: Data Sensitivity
    criterion_2 = _score_data_sensitivity(data_mapper_output)

    # Tiêu chí 3: Consistency
    criterion_3 = _score_consistency(consistency_result)

    # Tổng điểm
    total_score = criterion_1.score + criterion_2.score + criterion_3.score
    total_score = round(min(total_score, 100.0), 2)
    risk_level  = _classify_risk(total_score)

    logger.info(
        "Risk score calculated: C1=%.1f, C2=%.1f, C3=%.1f → total=%.2f (%s)",
        criterion_1.score, criterion_2.score, criterion_3.score,
        total_score, risk_level,
    )

    return RiskScoreResult(
        criterion_1=criterion_1,
        criterion_2=criterion_2,
        criterion_3=criterion_3,
        total_score=total_score,
        risk_level=risk_level,
    )
