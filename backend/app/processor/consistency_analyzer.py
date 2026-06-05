# Module kiểm tra consistency giữa privacy policy analysis và app permissions.

# Triết lý:
#   - Permission-level là nơi đánh giá consistency chính.
#   - Label-level chỉ dùng: grouping, fallback (khi không detect permission cụ thể),
#     và chứa coarse evidence.
#   - Không aggregate consistency cho label khi detect được nhiều permissions.
#   - Chỉ gán consistency ở label-level khi label KHÔNG detect được permission cụ thể
#     nhưng app có permission thuộc label đó.
import json
import logging
from pathlib import Path
from typing import Dict, List, Optional, Set

from app.schemas.response import (
    DataCategoryResult,
    LabelResult,
    PermissionResult,
    PermissionFinding,
    LabelFinding,
    ConsistencySummary,
    ConsistencyResult,
)

logger = logging.getLogger(__name__)

# Constants
PROJECT_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_KEYWORD_MAP_PATH = PROJECT_ROOT / "data" / "nlp_keyword_map.json"


# Hàm load keyword map JSON và trích xuất mapping: label → list of permissions.
# Dùng để xác định permissions thuộc mỗi label, phục vụ cho việc đánh giá consistency.
def load_label_permission_map(path: Path) -> Dict[str, List[str]]:
    if not path.exists():
        raise FileNotFoundError(f"Keyword map not found: {path}")

    with path.open(encoding="utf-8") as f:
        raw = json.load(f)

    label_perm_map: Dict[str, List[str]] = {}
    for key, value in raw.items():
        if key.startswith("_"):
            continue
        perms = []
        for entry in value.get("analysis_permissions", []):
            perms.append(entry["permission"])
        label_perm_map[key] = perms

    return label_perm_map


# Permission-level consistency rules
def evaluate_permission_consistency(
    policy_status: str,
    app_has_permission: bool,
) -> tuple:

    # Đánh giá consistency cho 1 permission dựa trên policy status và app permission.
    # Returns: (consistency, severity)
    # Internal (auto-add cho permission thuộc label nhưng policy không detect): not_mentioned + app has -> MISMATCH, MEDIUM

    if app_has_permission:
        if policy_status == "collected":
            return "MATCH", "NONE"
        elif policy_status == "denied":
            return "MISMATCH", "HIGH"
        elif policy_status == "unclear":
            return "PARTIAL", "LOW"
        elif policy_status == "not_mentioned":
            return "MISMATCH", "MEDIUM"
    else:
        if policy_status == "collected":
            return "INFO", "NONE"
        elif policy_status == "denied":
            return "MATCH", "NONE"

    # Fallback (should not reach here)
    logger.warning(
        "Unknown permission consistency case: status=%s, app_has=%s",
        policy_status, app_has_permission,
    )
    return "INFO", "NONE"



# Label-level fallback consistency rules 

def evaluate_label_fallback_consistency(
    label_status: str,
    app_has_any_permission: bool,
) -> tuple:

    # Đánh giá consistency ở label-level (fallback).
    # Chỉ dùng khi label KHÔNG detect được permission cụ thể.

    if app_has_any_permission:
        if label_status == "denied":
            return "MISMATCH", "HIGH"
        elif label_status == "not_mentioned":
            return "MISMATCH", "MEDIUM"
        elif label_status == "unclear":
            return "PARTIAL", "LOW"
        elif label_status == "mentioned":
            return "PARTIAL", "LOW"
    else:
        if label_status == "denied":
            return "MATCH", "NONE"
        elif label_status == "mentioned":
            return "INFO", "NONE"

    # Fallback
    logger.warning(
        "Unknown label fallback case: status=%s, app_has=%s",
        label_status, app_has_any_permission,
    )
    return "INFO", "NONE"


# Summary builder
def build_summary(labels: Dict[str, LabelFinding]) -> ConsistencySummary:
    # Tổng hợp thống kê từ kết quả consistency.
    # Đếm từ permission-level findings và label-level fallback findings.
    high_risk = 0
    medium_risk = 0
    low_risk = 0
    matched = 0
    partial = 0
    mismatched = 0
    info = 0

    for label_data in labels.values():
        perm_findings = label_data.permissions

        if perm_findings:
            # Đếm từ permission-level
            for pf in perm_findings:
                if pf.severity == "HIGH":
                    high_risk += 1
                elif pf.severity == "MEDIUM":
                    medium_risk += 1
                elif pf.severity == "LOW":
                    low_risk += 1

                if pf.consistency == "MATCH":
                    matched += 1
                elif pf.consistency == "MISMATCH":
                    mismatched += 1
                elif pf.consistency == "PARTIAL":
                    partial += 1
                elif pf.consistency == "INFO":
                    info += 1
        else:
            # Label-level fallback
            if label_data.severity == "HIGH":
                high_risk += 1
            elif label_data.severity == "MEDIUM":
                medium_risk += 1
            elif label_data.severity == "LOW":
                low_risk += 1

            if label_data.consistency == "MATCH":
                matched += 1
            elif label_data.consistency == "MISMATCH":
                mismatched += 1
            elif label_data.consistency == "PARTIAL":
                partial += 1
            elif label_data.consistency == "INFO":
                info += 1

    return ConsistencySummary(
        high_risk_permissions=high_risk,
        medium_risk_permissions=medium_risk,
        low_risk_permissions=low_risk,
        matched_permissions=matched,
        partial_permissions=partial,
        mismatched_permissions=mismatched,
        info_permissions=info,
    )

# Main function
# Kiểm tra consistency giữa policy analysis và app permissions
def check_consistency(
    policy_result: DataCategoryResult,
    app_permissions: List[str],
    keyword_map_path: Optional[str] = None,
) -> ConsistencyResult:

    # Load label → permissions mapping
    kw_path = Path(keyword_map_path) if keyword_map_path else DEFAULT_KEYWORD_MAP_PATH
    label_perm_map = load_label_permission_map(kw_path)

    # Lấy app permissions thành set (lookup nhanh)
    # Permissions từ app đã ở full format (vd: android.permission.CAMERA)
    app_perm_set: Set[str] = {perm.strip() for perm in app_permissions}

    # Xử lý từng label
    labels_output: Dict[str, LabelFinding] = {}

    # Lấy tất cả labels từ cả policy_result và keyword_map
    all_labels = set(policy_result.detected_labels.keys()) | set(label_perm_map.keys())

    for label in sorted(all_labels):
        # Lấy policy analysis cho label (nếu có)
        label_result: Optional[LabelResult] = policy_result.detected_labels.get(label)

        # Lấy danh sách permissions thuộc label (từ keyword map)
        known_permissions = label_perm_map.get(label, [])

        # Kiểm tra app có permission nào thuộc label không
        app_perms_in_label = [p for p in known_permissions if p in app_perm_set]

        # Nếu không có policy result cho label → tạo default
        # Nếu có label trong keyword map nhưng không detect được trong policy
        if label_result is None:
            labels_output[label] = handle_missing_label(
                label, app_perms_in_label, known_permissions
            )
            continue

        # Lấy detected permissions từ policy
        detected_perms: List[PermissionResult] = label_result.permissions

        if detected_perms:
            # RULE 1: Có permission-level → chỉ đánh giá ở permission-level
            labels_output[label] = handle_permission_level(
                label_result, detected_perms, app_perm_set,
                known_permissions, app_perms_in_label,
            )
        else:
            # RULE 2: Không có permission-level → fallback label-level
            labels_output[label] = handle_label_fallback(
                label_result, app_perms_in_label, known_permissions,
            )

    # Build summary
    summary = build_summary(labels_output)

    return ConsistencyResult(
        labels=labels_output,
        summary=summary,
    )

# Handler: Permission-level (Rule 1)
def handle_permission_level(
    label_result: LabelResult,
    detected_perms: List[PermissionResult],
    app_perm_set: Set[str],
    known_permissions: List[str],
    app_perms_in_label: List[str],
) -> LabelFinding:

    # Xử lý label có detected permissions (RULE 1).
    #
    # - Đánh giá consistency cho mỗi detected permission.
    # - Tìm permissions thuộc label nhưng KHÔNG được detect (not_mentioned).
    # - KHÔNG gán consistency cho label (consistency=null, severity=null).

    perm_findings: List[PermissionFinding] = []

    # Set các permissions đã detect trong policy
    detected_perm_names: Set[str] = {p.name for p in detected_perms}

    # Đánh giá consistency cho mỗi detected permission
    for perm_result in detected_perms:
        # ✅ Normalize detected permission name để match với app_perm_set
        perm_normalized = perm_result.name
        if "." not in perm_normalized:
            perm_normalized = f"android.permission.{perm_normalized}"

        app_has = perm_normalized in app_perm_set

        consistency, severity = evaluate_permission_consistency(
            perm_result.status, app_has,
        )

        perm_findings.append(PermissionFinding(
            permission=perm_result.name,
            policy_status=perm_result.status,
            app_has_permission=app_has,
            consistency=consistency,
            severity=severity,
            confidence=perm_result.confidence,
            evidence=perm_result.evidence,
            negated_evidence=perm_result.negated_evidence,
        ))

    # Tìm permissions thuộc label nhưng KHÔNG detect
    # Chỉ quan tâm nếu app CÓ permission đó (tạo finding not_mentioned)
    for perm_name in known_permissions:
        if perm_name in detected_perm_names:
            continue  # đã xử lý

        app_has = perm_name in app_perm_set
        if not app_has:
            continue  # app không có, policy không nhắc → skip (MATCH implicit)

        # App có permission nhưng policy không detect → MISMATCH MEDIUM
        consistency, severity = evaluate_permission_consistency(
            "not_mentioned", app_has,
        )

        perm_findings.append(PermissionFinding(
            permission=perm_name,
            policy_status="not_mentioned",
            app_has_permission=True,
            consistency=consistency,
            severity=severity,
            confidence=0.0,
            evidence=[],
            negated_evidence=[],
        ))

    return LabelFinding(
        detected=label_result.detected,
        confidence=label_result.confidence,
        policy_status=label_result.label_level.status,
        evidence=label_result.label_level.evidence,
        negated_evidence=label_result.label_level.negated_evidence,
        consistency=None,   # KHÔNG aggregate consistency cho label
        severity=None,      # KHÔNG aggregate severity cho label
        permissions=perm_findings,
    )

# Handler: Label-level fallback (Rule 2)
def handle_label_fallback(
    label_result: LabelResult,
    app_perms_in_label: List[str],
    known_permissions: List[str],
) -> LabelFinding:

    # Xử lý label KHÔNG có detected permissions (RULE 2).
    #
    # Case A: detected=False (BERT không detect) + app có permissions
    #   → Tạo permission-level findings cho từng permission app có.
    #   → Giúp frontend hiển thị chi tiết permission nào thiếu coverage.
    #
    # Case B: detected=True (BERT detect, label keywords matched) nhưng
    #   không có permission-level keywords
    #   → Giữ label-level fallback (có evidence ở label-level).

    app_perm_set = set(app_perms_in_label)

    # Case A: Label không detect + app có permissions → permission-level findings
    if not label_result.detected and app_perm_set:
        perm_findings: List[PermissionFinding] = []

        for perm_name in known_permissions:
            if perm_name not in app_perm_set:
                continue  # app không có → skip

            consistency, severity = evaluate_permission_consistency(
                "not_mentioned", True,
            )

            perm_findings.append(PermissionFinding(
                permission=perm_name,
                policy_status="not_mentioned",
                app_has_permission=True,
                consistency=consistency,
                severity=severity,
                confidence=0.0,
                evidence=[],
                negated_evidence=[],
            ))

        return LabelFinding(
            detected=False,
            confidence=label_result.confidence,
            policy_status=label_result.label_level.status,
            evidence=[],
            negated_evidence=[],
            consistency=None,
            severity=None,
            permissions=perm_findings,
        )

    # Case B: detected=True → label-level fallback (có evidence)
    app_has_any = len(app_perms_in_label) > 0

    consistency, severity = evaluate_label_fallback_consistency(
        label_result.label_level.status, app_has_any,
    )

    return LabelFinding(
        detected=label_result.detected,
        confidence=label_result.confidence,
        policy_status=label_result.label_level.status,
        evidence=label_result.label_level.evidence,
        negated_evidence=label_result.label_level.negated_evidence,
        consistency=consistency,
        severity=severity,
        permissions=[],
    )

# Handler: Label không có trong policy result
def handle_missing_label(
    label: str,
    app_perms_in_label: List[str],
    known_permissions: List[str],
) -> LabelFinding:

    # Xử lý label có trong keyword map nhưng KHÔNG có trong policy result.
    # Coi như not_mentioned toàn bộ.
    #
    # Nếu app CÓ permissions thuộc label → tạo permission-level findings
    # cho từng permission (not_mentioned + MISMATCH MEDIUM).
    # Nhất quán với handle_permission_level (line 288-312).

    perm_findings: List[PermissionFinding] = []

    for perm_name in known_permissions:
        app_has = perm_name in set(app_perms_in_label)
        if not app_has:
            continue  # app không có → skip (implicit MATCH)

        consistency, severity = evaluate_permission_consistency(
            "not_mentioned", True,
        )

        perm_findings.append(PermissionFinding(
            permission=perm_name,
            policy_status="not_mentioned",
            app_has_permission=True,
            consistency=consistency,
            severity=severity,
            confidence=0.0,
            evidence=[],
            negated_evidence=[],
        ))

    # Label-level: không gán consistency nếu có permission findings
    # (giống handle_permission_level), fallback nếu không có
    if perm_findings:
        return LabelFinding(
            detected=False,
            confidence=0.0,
            policy_status="not_mentioned",
            evidence=[],
            negated_evidence=[],
            consistency=None,
            severity=None,
            permissions=perm_findings,
        )

    # Không có permission nào thuộc app → label-level fallback
    return LabelFinding(
        detected=False,
        confidence=0.0,
        policy_status="not_mentioned",
        evidence=[],
        negated_evidence=[],
        consistency=None,
        severity=None,
        permissions=[],
    )
