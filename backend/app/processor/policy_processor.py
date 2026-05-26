import re
import asyncio
import unicodedata
import logging
from typing import List

import spacy
from langdetect import detect_langs, DetectorFactory, LangDetectException

DetectorFactory.seed = 0
logger = logging.getLogger(__name__)

MAX_SENTENCES     = 500
MIN_SENT_CHARS    = 20
MIN_SENT_WORDS    = 5
MAX_SENT_CHARS    = 1000
MIN_EN_CONFIDENCE = 0.75
MIN_LATIN_RATIO   = 0.7

BOILERPLATE_RE = re.compile(r"""
    ^(last\s+updated|effective\s+date).{0,60}$
  | ^(all\s+rights\s+reserved|copyright\s*©?.{0,30})$
  | ^(follow\s+us|back\s+to\s+top|table\s+of\s+contents)$
  | ^©\s*\d{4}
  | ^(click\s+here|read\s+more|learn\s+more)$
  | ^(™|®|version\s+\d)
""", re.IGNORECASE | re.VERBOSE)

RE_BULLET     = re.compile(r"^[\s]*[\-•●→*▪+➢➤➥]+\s+")
RE_NUMBERING  = re.compile(r"^[\(\[]?\s*\d+(?:\.\d+)*\.?\s*[\)\]]?\s+")
RE_ROMAN_LEAD = re.compile(r"^(?:I{1,3}|IV|VI{0,3}|IX|XI{0,3})\.\s+")
RE_URL        = re.compile(r"https?://\S+|www\.\S+")
RE_EMAIL      = re.compile(r"\S+@\S+\.\S+")
RE_SPACE      = re.compile(r"\s+")

_nlp = None


def load_nlp() -> None:
    """Pre-load spaCy model lúc startup. Gọi trong lifespan."""
    global _nlp
    if _nlp is not None:
        logger.info("spaCy already loaded, skipping.")
        return
    logger.info("Loading spaCy en_core_web_sm...")
    _nlp = spacy.load("en_core_web_sm")
    if "sentencizer" not in _nlp.pipe_names:
        _nlp.add_pipe("sentencizer")
    logger.info("spaCy loaded successfully.")


def get_nlp():
    global _nlp
    if _nlp is None:
        load_nlp()
    return _nlp


def latin_ratio(text: str) -> float:
    letters = [c for c in text if c.isalpha()]
    if not letters:
        return 0.0
    latin = sum(1 for c in letters if unicodedata.name(c, "").startswith("LATIN"))
    return latin / len(letters)


def is_english(text: str) -> bool:
    if latin_ratio(text) < MIN_LATIN_RATIO:
        return False
    try:
        langs = detect_langs(text)
        return langs and langs[0].lang == "en" and langs[0].prob >= MIN_EN_CONFIDENCE
    except LangDetectException:
        return False


def clean_sentence(text: str) -> str | None:
    s = text.strip()
    s = RE_BULLET.sub("", s)
    s = RE_NUMBERING.sub("", s)
    s = RE_ROMAN_LEAD.sub("", s)
    s = RE_URL.sub(" ", s)
    s = RE_EMAIL.sub(" ", s)
    s = RE_SPACE.sub(" ", s).strip()

    if not s:
        return None
    if BOILERPLATE_RE.search(s):
        return None
    if len(s) < MIN_SENT_CHARS or len(s) > MAX_SENT_CHARS:
        return None
    if len(s.split()) < MIN_SENT_WORDS:
        return None

    return s


def process_text(text: str) -> List[str]:
    if not text or len(text.strip()) < MIN_SENT_CHARS:
        return []

    nlp = get_nlp()
    doc = nlp(text)

    results = []
    seen = set()

    for sent in doc.sents:
        s = clean_sentence(sent.text)
        if not s or s in seen:
            continue
        if not is_english(s):
            continue

        seen.add(s)
        results.append(s)

        if len(results) >= MAX_SENTENCES:
            break

    return results


async def process_policy_text(text: str) -> List[str]:
    loop = asyncio.get_running_loop()
    return await loop.run_in_executor(None, process_text, text)
