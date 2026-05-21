"""
processor/pipeline.py

Orchestrator: Điều phối toàn bộ pipeline phân tích và tổng hợp kết quả
để trả về frontend.

Trách nhiệm:
  1. Nhận ScanPayloadRequest raw từ API layer.
  2. Gọi từng processor theo thứ tự phụ thuộc.
  3. Truyền kết quả trung gian sang Scorer để tính điểm.
  4. Gọi Explainer để sinh dữ liệu UI-ready.
  5. Đóng gói toàn bộ thành ScanReport — response duy nhất cho frontend.

Thiết kế:
  - pipeline.py  = Orchestrator.
  - scorer.py    = Pure calculator.
  - explainer.py = UI data builder.
  - Tách rõ: API layer chỉ gọi run_pipeline().
"""

import logging
from pathlib import Path
from typing import Optional

from pydantic import BaseModel

from app.schemas.request import ScanPayloadRequest
from app.schemas.response import (
    DataMapperOutput,
    ConsistencyResult,
    ConsistencySummary,
    RiskScoreResult,
    DataCategoryResult,
    ScanReportDisplay,
)
from app.processor.data_mapper import map_permissions
from app.processor.policy_processor import process_policy_text
from app.processor.consistency_analyzer import check_consistency, _load_label_permission_map
from app.processor.scorer import calculate_risk_score
from app.processor.explainer import build_display
from app.service.policy_fetcher import get_policy

# DataCategoryDetector được inject qua dependency (singleton)
from app.processor.data_category_detector import DataCategoryDetector

logger = logging.getLogger(__name__)

_PROJECT_ROOT = Path(__file__).resolve().parents[2]
_DEFAULT_KEYWORD_MAP_PATH = _PROJECT_ROOT / "data" / "nlp_keyword_map.json"


# ─── Response model cho toàn bộ pipeline ─────────────────────────────────────

class ScanReport(BaseModel):
    """
    Kết quả phân tích tổng hợp trả về frontend.

    Chứa raw output của từng module (data_mapper, consistency, score)
    và display — dữ liệu UI-ready đã được explainer tổng hợp sẵn.
    """
    # Metadata ứng dụng (echo lại từ request)
    package_name: str
    app_name: str
    version_name: str
    version_code: int

    # Raw output từng module (giữ để debug / frontend nâng cao)
    data_mapper: DataMapperOutput
    consistency: ConsistencyResult
    score: RiskScoreResult

    # Trạng thái pipeline
    policy_available: bool
    policy_url: Optional[str] = None
    policy_error: Optional[str] = None

    # UI-ready data (explainer tổng hợp)
    display: ScanReportDisplay


# ─── Helpers ──────────────────────────────────────────────────────────────────

def _empty_consistency() -> ConsistencyResult:
    """Tạo ConsistencyResult rỗng khi không có policy."""
    return ConsistencyResult(
        labels={},
        summary=ConsistencySummary(),
    )


# ─── Pipeline ─────────────────────────────────────────────────────────────────

async def run_pipeline(
    payload: ScanPayloadRequest,
    detector: Optional[DataCategoryDetector] = None,
) -> ScanReport:
    """
    Chạy toàn bộ pipeline phân tích cho một lượt scan.

    Thứ tự:
      Step 1 — Data Mapper         : dangerous permission → data type + sensitivity
      Step 2 — Policy Fetcher      : lấy nội dung privacy policy từ Google Play
      Step 3 — Policy Processor    : tokenize + clean sentences (spaCy)
      Step 4 — DataCategoryDetector: BERT NLP phân tích policy sentences
      Step 5 — Consistency Analyzer: đối chiếu policy vs app permissions
      Step 6 — Scorer              : tính điểm rủi ro (3 tiêu chí)

    Args:
        payload:  Request payload từ Android app.
        detector: Singleton DataCategoryDetector (inject từ FastAPI dependency).
                  Nếu None, step 4 & 5 bị skip, điểm consistency = 0.

    Returns:
        ScanReport chứa toàn bộ kết quả để trả về frontend.
    """
    app_data     = payload.application
    package_name = app_data.package_name
    app_name     = app_data.app_name

    all_permission_names       = [p.name for p in app_data.permissions.list]
    dangerous_permission_names = [
        p.name for p in app_data.permissions.list if p.is_dangerous
    ]
    trackers = app_data.trackers.list

    logger.info("Pipeline started: %s (%d perms, %d trackers)",
                package_name, len(all_permission_names), len(trackers))

    # ── Step 1: Data Mapper ──────────────────────────────────────────────────
    # Chỉ map dangerous permissions → DataType (theo scoring_framework.md)
    logger.debug("Step 1: DataMapper — %d dangerous permissions", len(dangerous_permission_names))
    data_mapper_output: DataMapperOutput = map_permissions(
        permissions=dangerous_permission_names,
        total_permissions_count=len(all_permission_names)
    )

    # ── Step 2: Policy Fetcher ───────────────────────────────────────────────
    policy_available = False
    policy_url: Optional[str] = None
    policy_error: Optional[str] = None
    raw_policy_content: Optional[str] = None

    logger.debug("Step 2: PolicyFetcher — fetching policy for %s", package_name)
    try:
        policy_data = await get_policy(package_name)
        if policy_data and policy_data.get("content"):
            raw_policy_content = policy_data["content"]
            policy_url = policy_data.get("url")
            policy_available = True
            logger.debug("Step 2: Policy fetched (%d chars)", len(raw_policy_content))
        else:
            policy_error = "No privacy policy URL found on Google Play"
            logger.warning("Step 2: No policy for %s", package_name)
    except Exception as e:
        policy_error = f"Policy fetch error: {e}"
        logger.error("Step 2: Policy fetch failed: %s", e)

    # ── Step 3 & 4 & 5: NLP Pipeline (chỉ chạy nếu có policy & detector) ───
    consistency_result: ConsistencyResult

    if policy_available and raw_policy_content and detector is not None:
        try:
            # Step 3: Clean & tokenize sentences
            logger.debug("Step 3: PolicyProcessor — cleaning sentences")
            sentences = await process_policy_text(raw_policy_content)
            logger.debug("Step 3: %d sentences extracted", len(sentences))

            if sentences:
                # Step 4: NLP detection
                logger.debug("Step 4: DataCategoryDetector — BERT inference")
                policy_analysis: DataCategoryResult = detector.analyze(sentences)

                # Step 5: Consistency check
                logger.debug("Step 5: ConsistencyAnalyzer")
                consistency_result = check_consistency(
                    policy_result=policy_analysis,
                    app_permissions=all_permission_names,
                )
            else:
                policy_error = "Policy text too short or no valid sentences extracted"
                consistency_result = _empty_consistency()
                logger.warning("Step 3: No valid sentences extracted")

        except Exception as e:
            policy_error = f"NLP pipeline error: {e}"
            consistency_result = _empty_consistency()
            logger.error("Steps 3-5: NLP pipeline failed: %s", e, exc_info=True)

    else:
        if detector is None:
            policy_error = (policy_error or "") + " | NLP model not loaded"
            logger.warning("Steps 4-5: Skipped — detector not available")
        consistency_result = _empty_consistency()

    # ── Step 6: Scorer ───────────────────────────────────────────────────────
    logger.debug("Step 6: Scorer — calculating risk score")
    risk_score: RiskScoreResult = calculate_risk_score(
        data_mapper_output=data_mapper_output,
        all_permission_names=all_permission_names,
        dangerous_permission_names=dangerous_permission_names,
        trackers=trackers,
        consistency_result=consistency_result,
    )

    # ── Step 7: Explainer — build UI-ready display data ──────────────────────
    logger.debug("Step 7: Explainer — building display data")
    try:
        label_perm_map = _load_label_permission_map(_DEFAULT_KEYWORD_MAP_PATH)
    except Exception as e:
        logger.warning("Explainer: could not load label_perm_map: %s", e)
        label_perm_map = {}

    display_data: ScanReportDisplay = build_display(
        all_permissions=app_data.permissions.list,
        trackers=trackers,
        data_mapper=data_mapper_output,
        consistency=consistency_result,
        score=risk_score,
        label_perm_map=label_perm_map,
        policy_available=policy_available,
        policy_url=policy_url,
        policy_error=policy_error,
    )

    logger.info(
        "Pipeline done: %s | score=%.2f (%s) | policy=%s",
        package_name, risk_score.total_score, risk_score.risk_level,
        "OK" if policy_available else "N/A",
    )

    return ScanReport(
        package_name=package_name,
        app_name=app_name,
        version_name=app_data.version_name,
        version_code=app_data.version_code,
        data_mapper=data_mapper_output,
        consistency=consistency_result,
        score=risk_score,
        policy_available=policy_available,
        policy_url=policy_url,
        policy_error=policy_error,
        display=display_data,
    )
