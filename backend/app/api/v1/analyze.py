import time
import logging
from typing import Optional
from fastapi import APIRouter, Depends, HTTPException

from app.core.dependencies import get_detector
from app.processor.data_category_detector import DataCategoryDetector
from app.processor.pipeline import run_pipeline, ScanReport
from app.schemas.request import ScanPayloadRequest

router = APIRouter()
logger = logging.getLogger(__name__)


@router.post("/scan", response_model=ScanReport)
async def analyze_app(
    payload: ScanPayloadRequest,
    detector: Optional[DataCategoryDetector] = Depends(get_detector),
):
    # Phân tích ứng dụng và trả về báo cáo rủi ro quyền riêng tư.

    # Pipeline:
    #   1. Data Mapper         — permission → data type mapping
    #   2. Policy Fetcher      — lấy privacy policy từ Google Play
    #   3. Policy Processor    — tokenize & clean sentences (spaCy)
    #   4. DataCategoryDetector— BERT NLP phân tích policy
    #   5. Consistency Analyzer— đối chiếu policy vs permissions
    #   6. Scorer              — tính điểm rủi ro (0–100)

    # Nếu không fetch được policy, các bước 3–5 bị skip, điểm tiêu chí 3 (Consistency) = 0.

    start_time = time.time()
    try:
        report = await run_pipeline(payload, detector=detector)
        elapsed_time = time.time() - start_time
        logger.info(f"Analysis completed for {payload.application.package_name} in {elapsed_time:.3f} seconds.")
        return report
    except Exception as e:
        elapsed_time = time.time() - start_time
        logger.error(f"Analysis failed for {payload.application.package_name} after {elapsed_time:.3f} seconds. Error: {e}")
        raise HTTPException(status_code=500, detail=str(e))
