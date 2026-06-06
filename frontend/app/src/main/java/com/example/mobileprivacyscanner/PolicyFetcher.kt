package com.example.mobileprivacyscanner

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

// Fetch url policy và trích xuất nội dung văn bản
object PolicyFetcher {

    private const val TAG = "PolicyFetcher"
    private const val MAX_CONTENT_CHARS = 150_000

    // Tags bị loại bỏ
    private val REMOVE_TAGS = setOf(
        "script", "style", "nav", "header", "footer",
        "aside", "form", "button", "img", "svg"
    )

    // Tags cần trích xuất text
    private val EXTRACT_TAGS = setOf("p", "li", "h1", "h2", "h3", "h4", "h5", "h6")

    private val USER_AGENTS = listOf(
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_4) AppleWebKit/537.36 Chrome/124.0 Safari/537.36",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/124.0 Safari/537.36",
    )

    private val httpClient = OkHttpClient.Builder()
        .protocols(listOf(okhttp3.Protocol.HTTP_1_1)) // Force HTTP/1.1 to bypass WAF HTTP/2 fingerprinting
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // Kết quả fetch policy
    data class FetchResult(
        val packageName: String,
        val url: String,
        val rawText: String
    )

   // Pipeline fetch + extract text
    suspend fun fetch(packageName: String, url: String): FetchResult? =
        withContext(Dispatchers.IO) {
            try {
                val html = fetchHtml(url) ?: run {
                    Log.w(TAG, "[$packageName] Failed to fetch HTML from $url")
                    return@withContext null
                }
                val text = extractText(html)
                if (text.isBlank()) {
                    Log.w(TAG, "[$packageName] No content extracted from $url")
                    return@withContext null
                }
                Log.d(TAG, "[$packageName] Extracted ${text.length} chars from policy")
                FetchResult(packageName = packageName, url = url, rawText = text)
            } catch (e: Exception) {
                Log.e(TAG, "[$packageName] Fetch pipeline failed", e)
                null
            }
        }

    // Fetch HTML từ URL
    private fun fetchHtml(url: String): String? {
        val userAgent = USER_AGENTS.random()

        repeat(3) { attempt ->
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    // Bỏ các headers "Accept" cứng nhắc, để OkHttp tự quản lý hoặc mô phỏng giống Python
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        return response.body?.string()
                    }
                    Log.w(TAG, "HTTP ${response.code} on attempt ${attempt + 1} for $url")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Attempt ${attempt + 1} failed: ${e.message}")
                // Exponential backoff: 500ms → 1000ms — tương đương asyncio.sleep(0.5 * (2 ** i))
                if (attempt < 2) Thread.sleep(500L * (1L shl attempt))
            }
        }
        return null
    }

    // Parse HTML và trích xuất văn bản
    private fun extractText(html: String): String {
        val doc = Jsoup.parse(html)

        // Bước 1: loại bỏ tag nhiễu
        REMOVE_TAGS.forEach { tag ->
            doc.select(tag).remove()
        }

        // Bước 2: trích xuất text từ candidates
        val texts = mutableListOf<String>()
        doc.select(EXTRACT_TAGS.joinToString(",")).forEach { el ->
            val t = el.text().trim()
            if (t.isNotBlank()) {
                // Chuẩn hoá khoảng trắng
                texts.add(t.replace(Regex("\\s+"), " "))
            }
        }

        // Bước 3: dedup các đoạn text trùng lặp (thường do cấu trúc HTML lặp lại)
        val unique = LinkedHashSet(texts).toList()

        // Bước 4: join và giới hạn 150.000 ký tự
        return unique.joinToString("\n").take(MAX_CONTENT_CHARS)
    }
}