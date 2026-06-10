import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.core.config import APP_TITLE, APP_VERSION, API_V1_PREFIX
from app.core.dependencies import load_detector, load_nlp, load_data_maps
from app.api.v1 import analyze

logging.basicConfig(
    level=logging.INFO,
    # level=logging.DEBUG,
    format="%(asctime)s %(levelname)s %(name)s: %(message)s",
)
logger = logging.getLogger(__name__)


@asynccontextmanager
async def lifespan(app: FastAPI):
    # ── Startup ──────────────────────────────────────────
    logger.info("=== App starting up ===")
    load_data_maps()  # Pre-load JSON data maps (fail-fast nếu thiếu file)
    load_nlp()        # Pre-load spaCy model (sentence tokenizer)
    load_detector()   # Load BERT model vào bộ nhớ (blocking, 1 lần duy nhất)
    logger.info("=== App ready ===")

    yield

    # ── Shutdown ─────────────────────────────────────────
    logger.info("=== App shutting down ===")


app = FastAPI(
    title=APP_TITLE,
    version=APP_VERSION,
    lifespan=lifespan,
)

# ── Routers ───────────────────────────────────────────────────────────────────
app.include_router(analyze.router, prefix=API_V1_PREFIX, tags=["Analysis"])


# ── Health check ──────────────────────────────────────────────────────────────
@app.get("/", tags=["Health"])
async def root():
    return {"status": "ok", "version": APP_VERSION}


@app.get("/health", tags=["Health"])
async def health():
    from app.core.dependencies import get_detector
    detector_ready = get_detector() is not None
    return {
        "status": "ok",
        "detector_ready": detector_ready,
        "version": APP_VERSION,
    }
