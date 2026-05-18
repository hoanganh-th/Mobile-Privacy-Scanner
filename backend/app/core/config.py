"""
app/core/config.py

Cấu hình tập trung cho ứng dụng.
"""
from pathlib import Path

# Đường dẫn gốc project (backend/)
PROJECT_ROOT = Path(__file__).resolve().parents[2]

# Model & Data
MODEL_DIR         = PROJECT_ROOT / "model"
DATA_DIR          = PROJECT_ROOT / "data"
KEYWORD_MAP_PATH  = DATA_DIR / "nlp_keyword_map.json"

# API
API_V1_PREFIX = "/api/v1"
APP_TITLE     = "Mobile Privacy Scanner API"
APP_VERSION   = "1.0.0"

# Pipeline
POLICY_FETCH_TIMEOUT = 15   # giây
