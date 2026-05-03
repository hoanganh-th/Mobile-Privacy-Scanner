import asyncio
import logging

from google_play_scraper import app as gplay_app
from google_play_scraper.exceptions import NotFoundError

logger = logging.getLogger(__name__)


async def get_policy_url(package_name: str) -> str | None:

    loop = asyncio.get_event_loop()

    data = await loop.run_in_executor(
        None,
        lambda: gplay_app(package_name, lang="en", country="us"),
    )

    policy_url = data.get("privacyPolicy") or None
    if policy_url:
        logger.info("[%s] Policy URL: %s", package_name, policy_url)
    else:
        logger.warning("[%s] No policy URL found on Play Store.", package_name)

    return policy_url