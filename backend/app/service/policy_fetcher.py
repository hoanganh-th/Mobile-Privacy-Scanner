import asyncio
import logging
import random

import httpx
from bs4 import BeautifulSoup
import re
from urllib.parse import urljoin
from google_play_scraper import app as gplay_app
from google_play_scraper.exceptions import NotFoundError

logger = logging.getLogger(__name__)

USER_AGENTS = [
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_4) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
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
    async with httpx.AsyncClient(
        follow_redirects=True, 
        timeout=httpx.Timeout(10.0, read=20.0),
        http2=False
    ) as client:
        current_url = url
        # Limit meta redirects to avoid infinite loops
        for redirect_depth in range(3):
            for i in range(retries):
                try:
                    headers = {
                        "User-Agent": random.choice(USER_AGENTS),
                        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                        "Accept-Language": "en-US,en;q=0.5",
                    }
                    r = await client.get(current_url, headers=headers)
                    r.raise_for_status()
                    html = r.text
                    
                    # Kiểm tra meta refresh redirect
                    soup = BeautifulSoup(html, "lxml")
                    meta_refresh = soup.find("meta", attrs={"http-equiv": lambda x: x and x.lower() == "refresh"}) or \
                                   soup.find("meta", attrs={"content": lambda x: x and "url=" in x.lower()})
                    
                    if meta_refresh:
                        content = meta_refresh.get("content", "")
                        match = re.search(r'url=[\'"]?([^\'">]+)[\'"]?', content, re.IGNORECASE)
                        if match:
                            redirect_url = match.group(1)
                            if not redirect_url.startswith("http"):
                                redirect_url = urljoin(current_url, redirect_url)
                            logger.info(f"[fetch] Meta redirect found: {current_url} -> {redirect_url}")
                            current_url = redirect_url
                            break # Break retry loop, go to next redirect depth
                    
                    return html
                except Exception as e:
                    logger.warning("[fetch] attempt %d failed for %s: %s", i + 1, current_url, e)
                    await asyncio.sleep(0.5 * (2 ** i))
            else:
                # Retries exhausted for current_url
                return None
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