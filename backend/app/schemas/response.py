from pydantic import BaseModel
from typing import List, Dict, Optional


# ---------------------------------------------------------------------------
# Module: Data Mapper (permission → data type mapping)
# ---------------------------------------------------------------------------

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
    dominant_sensitivty: str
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


# ---------------------------------------------------------------------------
# Module: Data Category Detector (NLP policy analysis)
# ---------------------------------------------------------------------------

class PermissionResult(BaseModel):
    """Kết quả phân tích cho 1 Android permission cụ thể."""
    name: str
    status: str                        # "collected" | "denied" | "unclear"
    confidence: float
    evidence: List[str] = []           # câu positive (chỉ khi status="collected")
    negated_evidence: List[str] = []   # câu negative (chỉ khi status="denied")


class LabelLevelResult(BaseModel):
    """Kết quả coarse-level (fallback khi không có permission-level)."""
    status: str                        # "mentioned" | "denied" | "unclear" | "not_mentioned"
    evidence: List[str] = []
    negated_evidence: List[str] = []


class LabelResult(BaseModel):
    """Kết quả phân tích cho 1 data category label."""
    label: str
    detected: bool
    confidence: float
    permissions: List[PermissionResult] = []
    label_level: LabelLevelResult


class DataCategoryResult(BaseModel):
    detected_labels: Dict[str, LabelResult]