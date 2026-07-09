package com.example.mobileprivacyscanner.domain.policy

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

/**
 * Lấy URL privacy policy của app từ Google Play Store.
 * Port từ get_policy_url() + fetch_html() trong policy_fetcher.py (Python):
 *  - python dùng google_play_scraper → Kotlin scrape trực tiếp trang Play Store
 *  - python dùng httpx async         → Kotlin dùng OkHttp trên Dispatchers.IO
 *  - python dùng BeautifulSoup       → Kotlin dùng Jsoup
 */
object PolicyUrlResolver {

    private const val TAG = "PolicyUrlResolver"
    private const val PLAY_STORE_BASE = "https://play.google.com/store/apps/datasafety"

    // Random User-Agent pool để giảm nguy cơ bị block khi scrape Play Store
    private val USER_AGENTS = listOf(
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_4) AppleWebKit/537.36 Chrome/124.0 Safari/537.36",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36",
    )

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // Tra cứu URL policy từ Play Store
    suspend fun resolve(packageName: String): String? = withContext(Dispatchers.IO) {
        try {
            val html = fetchPlayStorePage(packageName) ?: return@withContext null
            extractPrivacyPolicyUrl(html, packageName)
        } catch (e: Exception) {
            Log.e(TAG, "[$packageName] Failed to resolve policy URL", e)
            null
        }
    }

    // Fetch HTML từ Play Store với retry 3 lần và random User Agent
    private fun fetchPlayStorePage(packageName: String): String? {
        val url = "$PLAY_STORE_BASE?id=$packageName&hl=en"
        val userAgent = USER_AGENTS.random()

        repeat(3) { attempt ->
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        return response.body?.string()
                    }
                    Log.w(TAG, "[$packageName] HTTP ${response.code} on attempt ${attempt + 1}")
                }
            } catch (e: Exception) {
                Log.w(TAG, "[$packageName] Attempt ${attempt + 1} failed: ${e.message}")
                if (attempt < 2) Thread.sleep(500L * (1L shl attempt)) // 500ms, 1000ms
            }
        }
        return null
    }

    // Parse HTML và trích xuất URL policy từ thẻ <a> có text "Privacy Policy"
    private fun extractPrivacyPolicyUrl(html: String, packageName: String): String? {
        val doc = Jsoup.parse(html)

        // Lấy tất cả các thẻ <a>
        val allAnchors = doc.select("a")

        val byText = allAnchors
            .filter { el ->
                val text = el.text()
                text.contains("privacy", ignoreCase = true) &&
                text.contains("policy", ignoreCase = true)
            }
            .map { it.absUrl("href").ifBlank { it.attr("href") } }
            .firstOrNull { href ->
                href.isNotBlank() && 
                href.startsWith("http") && 
                // Play Store luôn có 1 link "Privacy Policy" trỏ về Google ở cuối trang.
                // Để tránh lấy nhầm link đó cho các app bên thứ 3, ta bỏ qua policies.google.com.
                // Tuy nhiên, nếu chính app đó là của Google (bắt đầu bằng com.google.*) thì ta cho phép lấy.
                (!href.contains("policies.google.com") || packageName.startsWith("com.google.") || packageName.startsWith("com.android."))
            }

        if (byText != null) {
            Log.d(TAG, "[$packageName] Found policy URL via text: $byText")
            return byText
        }

        Log.w(TAG, "[$packageName] No privacy policy URL found on Play Store datasafety page")
        return null
    }
}
