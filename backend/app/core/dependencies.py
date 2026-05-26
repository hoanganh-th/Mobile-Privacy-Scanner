"""
app/core/dependencies.py

FastAPI dependency injection — quản lý các singleton nặng (model, detector).

DataCategoryDetector được khởi tạo 1 lần lúc app startup và inject vào
các route cần dùng qua Depends(get_detector).
"""
import logging
from typing import Optional

from app.processor.data_category_detector import DataCategoryDetector
from app.core.config import MODEL_DIR, KEYWORD_MAP_PATH

logger = logging.getLogger(__name__)

# Singleton holder
_detector: Optional[DataCategoryDetector] = None


def get_detector() -> Optional[DataCategoryDetector]:
    """
    FastAPI dependency: trả về singleton DataCategoryDetector.
    Trả về None nếu model chưa được load (startup chưa chạy hoặc lỗi).
    """
    return _detector


def load_detector() -> None:
    """
    Gọi trong app lifespan startup để load BERT model vào bộ nhớ.
    Chỉ load 1 lần duy nhất.
    """
    global _detector
    if _detector is not None:
        logger.info("Detector already loaded, skipping.")
        return

    try:
        logger.info("Loading DataCategoryDetector (BERT model)...")
        _detector = DataCategoryDetector(
            model_path=str(MODEL_DIR),
            keyword_map_path=str(KEYWORD_MAP_PATH),
        )
        logger.info("DataCategoryDetector loaded successfully.")
    except Exception as e:
        logger.error("Failed to load DataCategoryDetector: %s", e, exc_info=True)
        _detector = None


def load_nlp() -> None:
    """
    Gọi trong app lifespan startup để pre-load spaCy model.
    """
    try:
        from app.processor.policy_processor import load_nlp as _load_nlp
        _load_nlp()
    except Exception as e:
        logger.error("Failed to pre-load spaCy: %s", e, exc_info=True)


def load_data_maps() -> None:
    """
    Gọi trong app lifespan startup để pre-load JSON data maps.
    Fail-fast nếu file thiếu hoặc hỏng.
    """
    try:
        from app.processor.data_mapper import preload_data_maps
        preload_data_maps()
    except Exception as e:
        logger.error("Failed to pre-load data maps: %s", e, exc_info=True)
