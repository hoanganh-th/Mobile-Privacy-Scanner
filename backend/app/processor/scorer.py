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

# Tiêu chí 1.1 — Permissions
SCORE_PER_ANY_PERMISSION = 0.5
SCORE_PER_DANGEROUS_PERMISSION = 1.0
MAX_PERMISSION_COUNT_SCORE = 5.0
MAX_DANGEROUS_PERMISSION_SCORE = 5.0
MAX_PERMISSION_SCORE = 10.0

# Tiêu chí 1.2 — Trackers
TRACKER_TYPE_SCORES: dict = {
    "fingerprinting": 5,
    "profiling":      4,
    "location":       4,
    "advertising":    2,
    "social":         2,
    "analytics":      1,
# "crash_reporting": 0, "unknown": 0
}
SCORE_PER_TRACKER_INSTANCE = 1.0
MAX_TRACKER_COUNT_SCORE = 5.0
MAX_TRACKER_TYPE_SCORE = 15.0
MAX_TRACKER_SCORE = 20.0

# Tiêu chí 1 tổng
MAX_CRITERION_1_SCORE = 30.0

# Tiêu chí 2 — Data Sensitivity
SENSITIVITY_SCORE_MAP: dict = {
    "high":   8,
    "medium": 4,
    "low":    1,
}
MAX_CRITERION_2_SCORE = 30.0

# Tiêu chí 3 — Consistency (điểm theo severity của mỗi finding)
SEVERITY_SCORE_MAP: dict = {
    "HIGH":   15,
    "MEDIUM": 10,
    "LOW":    5,
    "NONE":   0,
}
MAX_CRITERION_3_SCORE = 40.0

# Risk level thresholds
RISK_LEVELS = [
    (67, "High"),
    (34, "Medium"),
    (0,  "Low"),
]


# Tiêu chí 1.1: Permissions
# Điểm dựa trên tổng số permissions và số permissions dangerous.
def score_permissions(
    all_permission_names: List[str],
    dangerous_permission_names: List[str],
) -> PermissionScore:

    total_count = len(all_permission_names)
    dangerous_count = len(dangerous_permission_names)

    # +0.5 mỗi quyền, tối đa 5 điểm
    count_raw = total_count * SCORE_PER_ANY_PERMISSION
    count_score = min(count_raw, MAX_PERMISSION_COUNT_SCORE)

    # +1 mỗi quyền dangerous, tối đa 5 điểm
    danger_raw = dangerous_count * SCORE_PER_DANGEROUS_PERMISSION
    danger_score = min(danger_raw, MAX_DANGEROUS_PERMISSION_SCORE)

    raw = count_score + danger_score
    score = min(raw, MAX_PERMISSION_SCORE)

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


# Tiêu chí 1.2: Trackers
# Điểm dựa trên số lượng tracker và loại tracker
def score_trackers(trackers: List[TrackerItem]) -> TrackerScore:
    risky_categories_seen: set = set()
    risky_tracker_count = 0
    total_tracker_count = len(trackers)

    for tracker in trackers:
        category_key = tracker.category.lower().replace(" ", "_")
        # Chỉ bỏ qua crash_reporting và unknown khi tính loại tracker
        if category_key not in ("crash_reporting", "unknown"):
            risky_categories_seen.add(category_key)
            risky_tracker_count += 1

    # +1/tracker instance (max 5) - tính TẤT CẢ tracker
    count_raw = total_tracker_count * SCORE_PER_TRACKER_INSTANCE
    count_score = min(count_raw, MAX_TRACKER_COUNT_SCORE)

    # +N/loại duy nhất (max 15) - bỏ qua crash_reporting, unknown
    type_raw = sum(
        TRACKER_TYPE_SCORES.get(cat, 0)
        for cat in risky_categories_seen
    )
    type_score = min(float(type_raw), MAX_TRACKER_TYPE_SCORE)

    raw = count_score + type_score
    score = min(raw, MAX_TRACKER_SCORE)

    logger.debug(
        "Tracker score: total_count=%d, risky_types=%s → type_raw=%d, score=%.1f",
        total_tracker_count, risky_categories_seen, type_raw, score,
    )

    return TrackerScore(
        total_risky_trackers=risky_tracker_count,
        count_score=count_score,
        type_score=type_score,
        raw_score=raw,
        score=score,
    )


# Tiêu chí 1 tổng hợp
def score_criterion_1(
    perm_score: PermissionScore,
    tracker_score: TrackerScore,
) -> PermissionTrackerScore:
    raw = perm_score.score + tracker_score.score
    score = min(raw, MAX_CRITERION_1_SCORE)
    return PermissionTrackerScore(
        permission=perm_score,
        tracker=tracker_score,
        score=score,
    )


# Tiêu chí 2: Data Sensitivity
# Điểm dựa trên số lượng DataType unique và mức độ nhạy cảm của chúng.
def score_data_sensitivity(data_mapper_output: DataMapperOutput) -> DataSensitivityScore:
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
        high_count   * SENSITIVITY_SCORE_MAP["high"]
        + medium_count * SENSITIVITY_SCORE_MAP["medium"]
        + low_count    * SENSITIVITY_SCORE_MAP["low"]
    )
    score = min(float(raw), MAX_CRITERION_2_SCORE)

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


# Tiêu chí 3: Consistency
# Điểm dựa trên số lượng findings theo severity, ưu tiên permission-level findings hơn label-level fallback.
def score_consistency(consistency_result: ConsistencyResult) -> ConsistencyScore:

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
        high_count   * SEVERITY_SCORE_MAP["HIGH"]
        + medium_count * SEVERITY_SCORE_MAP["MEDIUM"]
        + low_count    * SEVERITY_SCORE_MAP["LOW"]
    )
    score = min(float(raw), MAX_CRITERION_3_SCORE)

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


# Risk level classifier
# Dựa trên tổng điểm, phân loại thành High, Medium, Low.
def classify_risk(total_score: float) -> str:
    for threshold, level in RISK_LEVELS:
        if total_score >= threshold:
            return level
    return "Low"


# Public API cho Scorer
def calculate_risk_score(
    data_mapper_output: DataMapperOutput,
    all_permission_names: List[str],
    dangerous_permission_names: List[str],
    trackers: List[TrackerItem],
    consistency_result: ConsistencyResult,
) -> RiskScoreResult:

    # Tiêu chí 1: Permission & Tracker
    perm_score    = score_permissions(all_permission_names, dangerous_permission_names)
    tracker_score = score_trackers(trackers)
    criterion_1   = score_criterion_1(perm_score, tracker_score)

    # Tiêu chí 2: Data Sensitivity
    criterion_2 = score_data_sensitivity(data_mapper_output)

    # Tiêu chí 3: Consistency
    criterion_3 = score_consistency(consistency_result)

    # Tổng điểm
    total_score = criterion_1.score + criterion_2.score + criterion_3.score
    total_score = round(min(total_score, 100.0), 2)
    risk_level  = classify_risk(total_score)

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
