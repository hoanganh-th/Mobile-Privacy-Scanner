"""
processor/explainer.py

Module tổng hợp dữ liệu UI-ready từ kết quả pipeline.

Trách nhiệm:
  - Sinh text giải thích (risk_description, overall_explanation, per-finding explanation...)
  - Enrich dữ liệu thô (tracker risk_score, finding severity_score, label_name...)
  - Sắp xếp labels theo severity
  - Trả về ScanReportDisplay — object duy nhất frontend cần để render

Input: kết quả từ các module upstream + raw payload data
Output: ScanReportDisplay
"""

import logging
from typing import Dict, List, Optional, Set

from app.schemas.request import PermissionItem, TrackerItem
from app.schemas.response import (
    DataMapperOutput,
    ConsistencyResult,
    RiskScoreResult,
    PermissionFinding,
    LabelFinding,
    TrackerDisplay,
    PermissionItemDisplay,
    PermissionFindingDisplay,
    LabelFindingDisplay,
    CriterionCard,
    Criterion1Detail,
    Criterion2Detail,
    Criterion3Detail,
    ScanReportDisplay,
)

logger = logging.getLogger(__name__)

# ─── Constants ────────────────────────────────────────────────────────────────

LABEL_NAMES: Dict[str, str] = {
    "LOCATION":   "Vị trí",
    "CAMERA":     "Camera",
    "MICROPHONE": "Microphone",
    "STORAGE":    "Bộ nhớ",
    "CONTACTS":   "Danh bạ",
    "PHONE":      "Thông tin điện thoại",
    "CALL_LOG":   "Nhật ký cuộc gọi",
    "CALENDAR":   "Lịch",
}

TRACKER_TYPE_SCORES: Dict[str, int] = {
    "fingerprinting": 5,
    "profiling":      4,
    "location":       4,
    "advertising":    2,
    "advertisement":  2,
    "social":         2,
    "analytics":      1,
}

SEVERITY_SCORES: Dict[str, int] = {
    "HIGH":   15,
    "MEDIUM": 10,
    "LOW":    5,
    "NONE":   0,
}

SEV_ORDER: Dict[Optional[str], int] = {
    "HIGH": 4, "MEDIUM": 3, "LOW": 2, "NONE": 1, None: 0,
}

CRITERION_DEFINITIONS: Dict[str, str] = {
    "criterion_1": (
        "Đánh giá bề mặt rủi ro dựa trên số lượng quyền truy cập "
        "và các SDK theo dõi (tracker) được nhúng trong ứng dụng."
    ),
    "criterion_2": (
        "Đánh giá mức độ nhạy cảm của dữ liệu mà ứng dụng có thể truy cập "
        "thông qua các quyền nguy hiểm đã yêu cầu."
    ),
    "criterion_3": (
        "Kiểm tra sự nhất quán giữa những gì chính sách bảo mật tuyên bố "
        "và quyền thực tế ứng dụng yêu cầu."
    ),
}

RISK_DESCRIPTIONS: Dict[str, str] = {
    "Low":    "Ứng dụng có mức độ rủi ro thấp. Chính sách bảo mật minh bạch, ít quyền nhạy cảm.",
    "Medium": "Ứng dụng có một số điểm cần lưu ý về quyền riêng tư. Nên xem xét chi tiết từng tiêu chí.",
    "High":   "Ứng dụng có rủi ro cao về quyền riêng tư. Có thể tồn tại sự không minh bạch hoặc thu thập dữ liệu quá mức.",
}

FINDING_EXPLANATIONS: Dict[tuple, str] = {
    ("collected",     True):  "Chính sách khai báo và ứng dụng thực sự yêu cầu quyền này — nhất quán.",
    ("denied",        True):  "Chính sách khẳng định KHÔNG thu thập nhưng ứng dụng lại yêu cầu quyền tương ứng — mâu thuẫn nghiêm trọng.",
    ("unclear",       True):  "Chính sách đề cập mơ hồ, không rõ ràng về việc thu thập dữ liệu liên quan đến quyền này.",
    ("not_mentioned", True):  "Ứng dụng yêu cầu quyền này nhưng chính sách bảo mật hoàn toàn không đề cập — thiếu minh bạch.",
    ("collected",     False): "Chính sách khai báo thu thập dữ liệu này, nhưng ứng dụng không yêu cầu quyền tương ứng.",
    ("denied",        False): "Chính sách khẳng định không thu thập và ứng dụng không yêu cầu quyền — nhất quán.",
}

LABEL_FALLBACK_EXPLANATIONS: Dict[tuple, str] = {
    ("denied",        True):  "Chính sách khẳng định KHÔNG thu thập nhóm dữ liệu này, nhưng ứng dụng lại yêu cầu quyền liên quan.",
    ("not_mentioned", True):  "Ứng dụng yêu cầu một số quyền thuộc nhóm dữ liệu này, nhưng chính sách bảo mật không đề cập.",
    ("unclear",       True):  "Chính sách đề cập nhóm dữ liệu này nhưng không rõ ràng, trong khi ứng dụng có quyền truy cập.",
    ("mentioned",     True):  "Chính sách đề cập nhóm dữ liệu này ở mức tổng quát nhưng không nêu rõ quyền cụ thể.",
    ("denied",        False): "Chính sách khẳng định không thu thập nhóm dữ liệu này và ứng dụng không yêu cầu quyền — nhất quán.",
    ("mentioned",     False): "Chính sách đề cập nhóm dữ liệu này nhưng ứng dụng không yêu cầu quyền liên quan.",
    ("not_mentioned", False): "Ứng dụng và chính sách đều không liên quan đến nhóm dữ liệu này.",
    ("unclear",       False): "Chính sách đề cập không rõ ràng về nhóm dữ liệu này, ứng dụng không yêu cầu quyền liên quan.",
}


# ─── Helpers ──────────────────────────────────────────────────────────────────

def _short_name(permission: str) -> str:
    return permission.rsplit(".", 1)[-1]


def _get_label_name(label_key: str) -> str:
    return LABEL_NAMES.get(label_key, label_key.replace("_", " ").title())


def _max_severity_from_findings(findings: List[PermissionFinding]) -> Optional[str]:
    if not findings:
        return None
    return max(findings, key=lambda f: SEV_ORDER.get(f.severity, 0)).severity


# ─── Text generators ──────────────────────────────────────────────────────────

def _build_overall_explanation(
    total: int, dangerous: int,
    trackers: List[TrackerItem],
    data_mapper: DataMapperOutput,
    score: RiskScoreResult,
    policy_available: bool,
) -> str:
    parts = [f"Ứng dụng yêu cầu {total} quyền, trong đó {dangerous} quyền nguy hiểm."]

    risky = [t for t in trackers if t.category.lower().replace(" ", "_") not in ("crash_reporting", "unknown")]
    if risky:
        names = ", ".join(t.name for t in risky[:3])
        if len(risky) > 3:
            names += f" và {len(risky) - 3} khác"
        parts.append(f"Phát hiện {len(risky)} thư viện theo dõi: {names}.")

    high_types = [dt for dt in data_mapper.aggregated_data_types if dt.sensitivity == "high"]
    if high_types:
        labels = ", ".join(dt.label for dt in high_types[:3])
        if len(high_types) > 3:
            labels += f" và {len(high_types) - 3} loại khác"
        parts.append(f"Dữ liệu nhạy cảm cao bao gồm: {labels}.")

    if policy_available:
        h = score.criterion_3.findings.high
        m = score.criterion_3.findings.medium
        if h > 0:
            parts.append(f"Phát hiện {h} mâu thuẫn nghiêm trọng: chính sách phủ nhận nhưng ứng dụng vẫn có quyền tương ứng.")
        if m > 0:
            parts.append(f"{m} quyền chưa được đề cập trong chính sách bảo mật.")
        if h == 0 and m == 0:
            parts.append("Chính sách bảo mật nhất quán với các quyền ứng dụng yêu cầu.")
    else:
        parts.append("Không tìm thấy chính sách bảo mật trên Google Play.")

    return " ".join(parts)


def _build_c1_summary(total: int, dangerous: int, risky_count: int, trackers: List[TrackerItem]) -> str:
    categories = list({t.category for t in trackers if t.category.lower().replace(" ", "_") not in ("crash_reporting", "unknown")})
    cats = ", ".join(categories[:3]) if categories else "không có"
    return f"Phát hiện {total} quyền ({dangerous} nguy hiểm) và {risky_count} tracker rủi ro ({cats})."


def _build_c2_summary(high: int, medium: int, low: int) -> str:
    parts = []
    if high:
        parts.append(f"{high} loại dữ liệu nhạy cảm cao")
    if medium:
        parts.append(f"{medium} trung bình")
    if low:
        parts.append(f"{low} thấp")
    return (", ".join(parts) + ".") if parts else "Không có dữ liệu nhạy cảm."


def _build_c3_summary(policy_available: bool, high: int, medium: int, low: int) -> str:
    if not policy_available:
        return "Không có chính sách bảo mật — không thể đánh giá tính nhất quán."
    parts = []
    if high:
        parts.append(f"{high} vi phạm nghiêm trọng")
    if medium:
        parts.append(f"{medium} thiếu minh bạch")
    if low:
        parts.append(f"{low} mơ hồ")
    return (", ".join(parts) + ".") if parts else "Chính sách bảo mật nhất quán."


def _build_c1_explanation(total: int, dangerous: int, risky_count: int, categories: Set[str]) -> str:
    lines = [
        f"Ứng dụng yêu cầu {total} quyền, trong đó {dangerous} là quyền nguy hiểm "
        "(Dangerous Permission) — loại quyền có thể ảnh hưởng trực tiếp đến quyền riêng tư."
    ]
    if risky_count > 0:
        cat_list = ", ".join(sorted(categories))
        lines.append(
            f"Phát hiện {risky_count} tracker rủi ro thuộc loại: {cat_list}. "
            "Fingerprinting và Profiling nguy hiểm nhất vì có thể định danh thiết bị ẩn danh."
        )
    else:
        lines.append("Không phát hiện tracker nào đáng lo ngại.")
    return " ".join(lines)


def _build_c2_explanation(total_types: int, dangerous: int, high_types: List[str], medium_types: List[str]) -> str:
    lines = [f"Ứng dụng truy cập {total_types} loại dữ liệu thông qua {dangerous} quyền nguy hiểm."]
    if high_types:
        lines.append(f"Dữ liệu nhạy cảm cao (8đ/loại): {', '.join(high_types)}.")
    if medium_types:
        lines.append(f"Dữ liệu nhạy cảm trung bình (4đ/loại): {', '.join(medium_types)}.")
    if not high_types and not medium_types:
        lines.append("Các dữ liệu truy cập đều ở mức nhạy cảm thấp.")
    return " ".join(lines)


def _build_c3_explanation(policy_available: bool, total_labels: int, high: int, medium: int, low: int) -> str:
    if not policy_available:
        return "Không tìm thấy chính sách bảo mật. Không thể đánh giá tính nhất quán giữa policy và quyền thực tế."
    lines = [f"Đã phân tích {total_labels} nhóm dữ liệu từ chính sách bảo mật."]
    if high > 0:
        lines.append(f"Phát hiện {high} vi phạm nghiêm trọng (Severity HIGH): chính sách phủ nhận thu thập nhưng ứng dụng lại yêu cầu quyền tương ứng.")
    if medium > 0:
        lines.append(f"Phát hiện {medium} trường hợp thiếu minh bạch (Severity MEDIUM): quyền được yêu cầu không được đề cập trong chính sách.")
    if low > 0:
        lines.append(f"Phát hiện {low} trường hợp khai báo mơ hồ (Severity LOW).")
    if high == 0 and medium == 0 and low == 0:
        lines.append("Chính sách bảo mật nhất quán với tất cả quyền ứng dụng yêu cầu.")
    return " ".join(lines)


# ─── Enrichers ────────────────────────────────────────────────────────────────

def _enrich_tracker(tracker: TrackerItem) -> TrackerDisplay:
    cat_key = tracker.category.lower().replace(" ", "_")
    return TrackerDisplay(
        name=tracker.name,
        category=tracker.category,
        website=tracker.website,
        signatures_matched=tracker.signatures_matched,
        risk_score=TRACKER_TYPE_SCORES.get(cat_key, 0),
        is_counted=cat_key not in ("crash_reporting", "unknown"),
    )


def _enrich_permission_finding(pf: PermissionFinding) -> PermissionFindingDisplay:
    return PermissionFindingDisplay(
        permission=pf.permission,
        short_name=_short_name(pf.permission),
        policy_status=pf.policy_status,
        app_has_permission=pf.app_has_permission,
        consistency=pf.consistency,
        severity=pf.severity,
        severity_score=SEVERITY_SCORES.get(pf.severity, 0),
        confidence=pf.confidence,
        evidence=pf.evidence,
        negated_evidence=pf.negated_evidence,
        explanation=FINDING_EXPLANATIONS.get(
            (pf.policy_status, pf.app_has_permission),
            "Không có thông tin đủ để giải thích kết quả này.",
        ),
    )


def _enrich_label_finding(
    label_key: str,
    lf: LabelFinding,
    app_perm_set: Set[str],
    label_perm_map: Dict[str, List[str]],
) -> LabelFindingDisplay:
    label_name = _get_label_name(label_key)

    if lf.permissions:
        enriched_perms = [_enrich_permission_finding(pf) for pf in lf.permissions]
        max_sev = _max_severity_from_findings(lf.permissions)
        return LabelFindingDisplay(
            label_key=label_key,
            label_name=label_name,
            detected=lf.detected,
            confidence=lf.confidence,
            policy_status=lf.policy_status,
            evidence=lf.evidence,
            negated_evidence=lf.negated_evidence,
            analysis_mode="permission_level",
            consistency=lf.consistency,
            severity=lf.severity,
            max_severity=max_sev,
            permission_findings=enriched_perms,
        )
    else:
        known_perms = label_perm_map.get(label_key, [])
        app_has_any = any(p in app_perm_set for p in known_perms)
        return LabelFindingDisplay(
            label_key=label_key,
            label_name=label_name,
            detected=lf.detected,
            confidence=lf.confidence,
            policy_status=lf.policy_status,
            evidence=lf.evidence,
            negated_evidence=lf.negated_evidence,
            analysis_mode="label_fallback",
            consistency=lf.consistency,
            severity=lf.severity,
            max_severity=lf.severity,
            app_has_any_permission=app_has_any,
            label_explanation=LABEL_FALLBACK_EXPLANATIONS.get(
                (lf.policy_status, app_has_any),
                "Không có thông tin đủ để giải thích kết quả này.",
            ),
        )


# ─── Criterion detail builders ────────────────────────────────────────────────

def _build_criterion1_detail(
    score: RiskScoreResult,
    all_permissions: List[PermissionItem],
    trackers: List[TrackerItem],
) -> Criterion1Detail:
    risky_categories: Set[str] = set()
    risky_count = 0
    for t in trackers:
        cat_key = t.category.lower().replace(" ", "_")
        if cat_key not in ("crash_reporting", "unknown"):
            risky_count += 1
            risky_categories.add(t.category)

    total = score.criterion_1.permission.total_permissions
    dangerous = score.criterion_1.permission.dangerous_permissions

    return Criterion1Detail(
        score=score.criterion_1.score,
        permission_score=score.criterion_1.permission.score,
        tracker_score=score.criterion_1.tracker.score,
        total_permissions=total,
        dangerous_permissions=dangerous,
        permission_list=[
            PermissionItemDisplay(name=p.name, short_name=_short_name(p.name), is_dangerous=p.is_dangerous)
            for p in all_permissions
        ],
        trackers=[_enrich_tracker(t) for t in trackers],
        explanation=_build_c1_explanation(total, dangerous, risky_count, risky_categories),
    )


def _build_criterion2_detail(score: RiskScoreResult, data_mapper: DataMapperOutput) -> Criterion2Detail:
    bd = score.criterion_2.breakdown
    high_labels = [dt.label for dt in data_mapper.aggregated_data_types if dt.sensitivity == "high"]
    medium_labels = [dt.label for dt in data_mapper.aggregated_data_types if dt.sensitivity == "medium"]

    return Criterion2Detail(
        score=score.criterion_2.score,
        high_count=bd.high_count,
        medium_count=bd.medium_count,
        low_count=bd.low_count,
        aggregated_data_types=data_mapper.aggregated_data_types,
        mapped_permissions=data_mapper.mapped,
        explanation=_build_c2_explanation(
            total_types=len(data_mapper.aggregated_data_types),
            dangerous=data_mapper.total_permissions_mapped,
            high_types=high_labels,
            medium_types=medium_labels,
        ),
    )


def _build_criterion3_detail(
    score: RiskScoreResult,
    consistency: ConsistencyResult,
    app_perm_set: Set[str],
    label_perm_map: Dict[str, List[str]],
    policy_available: bool,
    policy_url: Optional[str],
    policy_error: Optional[str],
) -> Criterion3Detail:
    findings = score.criterion_3.findings
    summary = consistency.summary

    enriched_labels = [
        _enrich_label_finding(key, lf, app_perm_set, label_perm_map)
        for key, lf in consistency.labels.items()
    ]
    enriched_labels.sort(key=lambda l: SEV_ORDER.get(l.max_severity, 0), reverse=True)

    return Criterion3Detail(
        score=score.criterion_3.score,
        policy_available=policy_available,
        policy_url=policy_url,
        policy_error=policy_error,
        high_findings=findings.high,
        medium_findings=findings.medium,
        low_findings=findings.low,
        none_findings=findings.none,
        matched=summary.matched_permissions,
        partial=summary.partial_permissions,
        mismatched=summary.mismatched_permissions,
        info=summary.info_permissions,
        labels=enriched_labels,
        explanation=_build_c3_explanation(
            policy_available=policy_available,
            total_labels=len(consistency.labels),
            high=findings.high,
            medium=findings.medium,
            low=findings.low,
        ),
    )


# ─── Public API ───────────────────────────────────────────────────────────────

def build_display(
    all_permissions: List[PermissionItem],
    trackers: List[TrackerItem],
    data_mapper: DataMapperOutput,
    consistency: ConsistencyResult,
    score: RiskScoreResult,
    label_perm_map: Dict[str, List[str]],
    policy_available: bool,
    policy_url: Optional[str],
    policy_error: Optional[str],
) -> ScanReportDisplay:
    """
    Tổng hợp toàn bộ dữ liệu UI-ready từ kết quả pipeline.

    Args:
        all_permissions:  Danh sách PermissionItem từ payload.
        trackers:         Danh sách TrackerItem từ payload.
        data_mapper:      Output từ DataMapper.
        consistency:      Output từ ConsistencyAnalyzer.
        score:            Output từ Scorer.
        label_perm_map:   Dict label_key → [permission_strings] từ keyword map.
        policy_available: Có policy không.
        policy_url:       URL policy (nếu có).
        policy_error:     Lỗi policy (nếu có).

    Returns:
        ScanReportDisplay với toàn bộ thông tin UI-ready.
    """
    app_perm_set: Set[str] = {p.name for p in all_permissions}
    total = len(all_permissions)
    dangerous = sum(1 for p in all_permissions if p.is_dangerous)
    risky_trackers = score.criterion_1.tracker.total_risky_trackers
    bd = score.criterion_2.breakdown
    f = score.criterion_3.findings

    c1_card = CriterionCard(
        id="criterion_1", name="Permissions & Trackers",
        score=score.criterion_1.score, max_score=30,
        definition=CRITERION_DEFINITIONS["criterion_1"],
        summary_text=_build_c1_summary(total, dangerous, risky_trackers, trackers),
        has_issue=score.criterion_1.score > 0,
    )
    c2_card = CriterionCard(
        id="criterion_2", name="Data Sensitivity",
        score=score.criterion_2.score, max_score=30,
        definition=CRITERION_DEFINITIONS["criterion_2"],
        summary_text=_build_c2_summary(bd.high_count, bd.medium_count, bd.low_count),
        has_issue=score.criterion_2.score > 0,
    )
    c3_card = CriterionCard(
        id="criterion_3", name="Policy Consistency",
        score=score.criterion_3.score, max_score=40,
        definition=CRITERION_DEFINITIONS["criterion_3"],
        summary_text=_build_c3_summary(policy_available, f.high, f.medium, f.low),
        has_issue=score.criterion_3.score > 0,
    )

    return ScanReportDisplay(
        risk_description=RISK_DESCRIPTIONS.get(score.risk_level, ""),
        overall_explanation=_build_overall_explanation(
            total, dangerous, trackers, data_mapper, score, policy_available,
        ),
        criteria=[c1_card, c2_card, c3_card],
        criterion_1=_build_criterion1_detail(score, all_permissions, trackers),
        criterion_2=_build_criterion2_detail(score, data_mapper),
        criterion_3=_build_criterion3_detail(
            score, consistency, app_perm_set, label_perm_map,
            policy_available, policy_url, policy_error,
        ),
    )
