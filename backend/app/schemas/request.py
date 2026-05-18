from pydantic import BaseModel
from typing import List

class PermissionItem(BaseModel):
    name: str
    is_dangerous: bool

class PermissionsData(BaseModel):
    total_count: int
    list: List[PermissionItem]

class TrackerItem(BaseModel):
    name: str
    category: str
    signatures_matched: List[str]
    website: str

class TrackersData(BaseModel):
    total_count: int
    list: List[TrackerItem]

class ApplicationData(BaseModel):
    package_name: str
    app_name: str
    version_name: str
    version_code: int
    permissions: PermissionsData
    trackers: TrackersData

class ScanPayloadRequest(BaseModel):
    application: ApplicationData
