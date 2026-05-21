import asyncio
import logging
import random

import httpx
from bs4 import BeautifulSoup
from google_play_scraper import app as gplay_app
from google_play_scraper.exceptions import NotFoundError

logger = logging.getLogger(__name__)

USER_AGENTS = [
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64)",
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_4)",
    "Mozilla/5.0 (X11; Linux x86_64)",
]

# 1. Get policy URL
async def get_policy_url(package_name: str) -> str | None:
    try:
        loop = asyncio.get_running_loop()
        data = await loop.run_in_executor(None, gplay_app, package_name, "en", "us")
        return data.get("privacyPolicy")
    except NotFoundError:
        logger.warning("[%s] Not found", package_name)
    except Exception as e:
        logger.error("[%s] Error: %s", package_name, e)
    return None


# 2. Fetch HTML
async def fetch_html(url: str, retries: int = 3) -> str | None:
    async with httpx.AsyncClient(follow_redirects=True, timeout=10) as client:
        for i in range(retries):
            try:
                headers = {"User-Agent": random.choice(USER_AGENTS)}
                r = await client.get(url, headers=headers)
                r.raise_for_status()
                return r.text
            except Exception as e:
                logger.warning("[fetch] attempt %d failed: %s", i + 1, e)
                await asyncio.sleep(0.5 * (2 ** i))
    return None


# 3. Extract text
def extract_text(html: str) -> str:
    soup = BeautifulSoup(html, "lxml")

    for tag in soup.find_all(["script", "style", "nav", "header", "footer", "aside", "form", "button", "img", "svg"]):
        tag.decompose()

    candidates = soup.find_all(["p", "li", "h1", "h2", "h3", "h4", "h5", "h6"])

    texts = []
    for el in candidates:
        t = el.get_text(" ", strip=True)
        if t:
            texts.append(" ".join(t.split()))

    unique_texts = list(dict.fromkeys(texts))
    content = "\n".join(unique_texts)[:150000]
    return content

# 4. Main pipeline
async def get_policy(package_name: str):
    url = await get_policy_url(package_name)
    if not url:
        return None

    html = await fetch_html(url)
    if not html:
        return None

    return {
        "package": package_name,
        "url": url,
        "content": extract_text(html),
    }