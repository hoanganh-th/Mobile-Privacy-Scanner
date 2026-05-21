from pydantic import BaseModel
from typing import List, Dict, Optional

# Module: Data Mapper (permission → data type mapping)
class DataTypeDetail(BaseModel):
    key: str
    label: str
    sensitivity: str   # "high" | "medium" | "low"
    score: int         # 3 | 2 | 1


class MappedPermission(BaseModel):
    permission: str
    short_name: str
    description: str
    data_types: List[DataTypeDetail]
    dominant_sensitivity: str
    dominant_score: int


class AggregatedDataType(BaseModel):
    key: str
    label: str
    sensitivity: str
    score: int
    permissions: List[str]   # reverse mapping


class DataMapperOutput(BaseModel):
    mapped: List[MappedPermission]
    aggregated_data_types: List[AggregatedDataType]
    total_permissions_received: int
    total_permissions_mapped: int


# Module: Data Category Detector (NLP policy analysis)
class PermissionResult(BaseModel):
    # Kết quả phân tích cho 1 Android permission cụ thể.
    name: str
    status: str                        # "collected" | "denied" | "unclear"
    confidence: float
    evidence: List[str] = []           # câu positive (chỉ khi status="collected")
    negated_evidence: List[str] = []   # câu negative (chỉ khi status="denied")


class LabelLevelResult(BaseModel):
    # Kết quả coarse-level (fallback khi không có permission-level).
    status: str                        # "mentioned" | "denied" | "unclear" | "not_mentioned"
    evidence: List[str] = []
    negated_evidence: List[str] = []


class LabelResult(BaseModel):
    # Kết quả phân tích cho 1 data category label.
    label: str
    detected: bool
    confidence: float
    permissions: List[PermissionResult] = []
    label_level: LabelLevelResult


class DataCategoryResult(BaseModel):
    detected_labels: Dict[str, LabelResult]


# Module: Consistency Analyzer (policy ↔ permission consistency check)
class PermissionFinding(BaseModel):
    # Kết quả consistency cho 1 Android permission.
    permission: str
    policy_status: str              # "collected" | "denied" | "unclear" | "not_mentioned"
    app_has_permission: bool
    consistency: str                # "MATCH" | "MISMATCH" | "PARTIAL" | "INFO"
    severity: str                   # "HIGH" | "MEDIUM" | "LOW" | "NONE"
    confidence: float
    evidence: List[str] = []
    negated_evidence: List[str] = []


class LabelFinding(BaseModel):
    # Kết quả consistency cho 1 data category label.
    detected: bool
    confidence: float
    policy_status: str              # "mentioned" | "denied" | "unclear" | "not_mentioned"
    evidence: List[str] = []
    negated_evidence: List[str] = []
    consistency: Optional[str] = None   # null khi có permission-level findings
    severity: Optional[str] = None      # null khi có permission-level findings
    permissions: List[PermissionFinding] = []


class ConsistencySummary(BaseModel):
    # Thống kê tổng hợp risk từ consistency check.
    high_risk_permissions: int = 0
    medium_risk_permissions: int = 0
    low_risk_permissions: int = 0
    matched_permissions: int = 0
    partial_permissions: int = 0
    mismatched_permissions: int = 0
    info_permissions: int = 0


class ConsistencyResult(BaseModel):
    # Output chính của consistency analyzer.
    labels: Dict[str, LabelFinding]
    summary: ConsistencySummary


# ──────────────────────────────────────────────
# Module: Scorer (risk scoring)
# ──────────────────────────────────────────────

class PermissionScore(BaseModel):
    """Điểm tiêu chí 1.1 — Permission count."""
    total_permissions: int
    dangerous_permissions: int
    raw_score: float          # trước khi cap
    score: float              # sau khi cap tại 10


class TrackerScore(BaseModel):
    """Điểm tiêu chí 1.2 — Tracker count & type."""
    total_risky_trackers: int
    count_score: float        # +1/tracker (max 5)
    type_score: float         # theo loại (max 15)
    raw_score: float
    score: float              # cap tại 20


class PermissionTrackerScore(BaseModel):
    """Điểm tiêu chí 1 — Permission & Tracker tổng hợp (max 30)."""
    permission: PermissionScore
    tracker: TrackerScore
    score: float              # permission.score + tracker.score, cap 30


class SensitivityBreakdown(BaseModel):
    """Breakdown theo mức độ nhạy cảm."""
    high_count: int
    medium_count: int
    low_count: int


class DataSensitivityScore(BaseModel):
    """Điểm tiêu chí 2 — Data Sensitivity (max 30)."""
    breakdown: SensitivityBreakdown
    raw_score: float
    score: float              # cap tại 30


class ConsistencyFindingCount(BaseModel):
    """Số lượng finding theo severity."""
    high: int    # +15/finding
    medium: int  # +10/finding
    low: int     # +5/finding
    none: int    # +0/finding


class ConsistencyScore(BaseModel):
    """Điểm tiêu chí 3 — Consistency (max 40)."""
    findings: ConsistencyFindingCount
    raw_score: float
    score: float              # cap tại 40


class RiskScoreResult(BaseModel):
    """Kết quả chấm điểm tổng hợp trả về từ scorer."""
    criterion_1: PermissionTrackerScore
    criterion_2: DataSensitivityScore
    criterion_3: ConsistencyScore
    total_score: float        # criterion_1 + 2 + 3, range 0–100
    risk_level: str           # "Low" | "Medium" | "High"


# ──────────────────────────────────────────────
# Display Layer — UI-ready models (generated by explainer.py)
# ──────────────────────────────────────────────

class TrackerDisplay(BaseModel):
    """Tracker enriched với risk_score và is_counted cho UI."""
    name: str
    category: str
    website: str
    signatures_matched: List[str]
    risk_score: int   # điểm loại: fingerprinting=5, ..., crash_reporting=0
    is_counted: bool  # False nếu crash_reporting hoặc unknown


class PermissionItemDisplay(BaseModel):
    """Permission item enriched cho danh sách hiển thị."""
    name: str
    short_name: str
    is_dangerous: bool


class PermissionFindingDisplay(BaseModel):
    """PermissionFinding enriched với severity_score và explanation."""
    permission: str
    short_name: str
    policy_status: str          # "collected"|"denied"|"unclear"|"not_mentioned"
    app_has_permission: bool
    consistency: str            # "MATCH"|"MISMATCH"|"PARTIAL"|"INFO"
    severity: str               # "HIGH"|"MEDIUM"|"LOW"|"NONE"
    severity_score: int         # HIGH=15, MEDIUM=10, LOW=5, NONE=0
    confidence: float
    evidence: List[str] = []
    negated_evidence: List[str] = []
    explanation: str            # câu giải thích template cho người dùng


class LabelFindingDisplay(BaseModel):
    """LabelFinding enriched với label_name, analysis_mode, explanation."""
    label_key: str
    label_name: str             # tên tiếng Việt
    detected: bool
    confidence: float
    policy_status: str
    evidence: List[str] = []
    negated_evidence: List[str] = []
    analysis_mode: str          # "permission_level" | "label_fallback"
    # Permission-level (khi analysis_mode="permission_level")
    consistency: Optional[str] = None
    severity: Optional[str] = None
    max_severity: Optional[str] = None   # severity cao nhất trong permission findings
    permission_findings: List[PermissionFindingDisplay] = []
    # Label-level fallback (khi analysis_mode="label_fallback")
    app_has_any_permission: Optional[bool] = None
    label_explanation: Optional[str] = None


class CriterionCard(BaseModel):
    """Dữ liệu cho 1 criterion card ở màn Overview."""
    id: str               # "criterion_1" | "criterion_2" | "criterion_3"
    name: str
    score: float
    max_score: int        # 30 | 30 | 40
    definition: str       # định nghĩa ngắn gọn
    summary_text: str     # 1 câu tóm tắt kết quả
    has_issue: bool


class Criterion1Detail(BaseModel):
    """Dữ liệu đầy đủ cho màn chi tiết Tiêu chí 1."""
    score: float
    permission_score: float
    tracker_score: float
    total_permissions: int
    dangerous_permissions: int
    permission_list: List[PermissionItemDisplay]
    trackers: List[TrackerDisplay]
    explanation: str


class Criterion2Detail(BaseModel):
    """Dữ liệu đầy đủ cho màn chi tiết Tiêu chí 2."""
    score: float
    high_count: int
    medium_count: int
    low_count: int
    aggregated_data_types: List[AggregatedDataType]
    mapped_permissions: List[MappedPermission]
    explanation: str


class Criterion3Detail(BaseModel):
    """Dữ liệu đầy đủ cho màn chi tiết Tiêu chí 3."""
    score: float
    policy_available: bool
    policy_url: Optional[str] = None
    policy_error: Optional[str] = None
    high_findings: int
    medium_findings: int
    low_findings: int
    none_findings: int
    matched: int
    partial: int
    mismatched: int
    info: int
    labels: List[LabelFindingDisplay]   # sorted: severity cao nhất lên đầu
    explanation: str


class ScanReportDisplay(BaseModel):
    """Toàn bộ dữ liệu UI-ready, backend đã tổng hợp sẵn."""
    risk_description: str       # mô tả risk level cho người dùng phổ thông
    overall_explanation: str    # đoạn văn tổng hợp tự động
    criteria: List[CriterionCard]       # 3 cards cho Overview
    criterion_1: Criterion1Detail
    criterion_2: Criterion2Detail
    criterion_3: Criterion3Detail