from pydantic import BaseModel
from typing import List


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


# 🔥 NEW: aggregation level
class AggregatedDataType(BaseModel):
    key: str
    label: str
    sensitivity: str
    score: int
    permissions: List[str]   # reverse mapping


class DataMapperOutput(BaseModel):
    mapped: List[MappedPermission]
    aggregated_data_types: List[AggregatedDataType]   # ⭐ thêm dòng này
    total_permissions_received: int
    total_permissions_mapped: int
