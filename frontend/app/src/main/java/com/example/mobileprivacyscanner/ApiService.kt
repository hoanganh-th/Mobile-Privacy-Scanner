package com.example.mobileprivacyscanner

import com.google.gson.Gson
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * HTTP client gửi [ScanPayload] lên backend để phân tích quyền riêng tư.
 *
 * Sử dụng [OkHttpClient] (blocking) – luôn gọi từ coroutine trên Dispatchers.IO.
 *
 * Cấu hình endpoint qua [BASE_URL]. Trong môi trường phát triển, thay bằng
 * địa chỉ LAN của máy chạy backend (e.g. "http://192.168.1.x:8000").
 */
object ApiService {

    // ── Cấu hình ──────────────────────────────────────────────────────────────

    /**
     * URL gốc của backend FastAPI.
     *
     * - Khi chạy trên emulator: "http://10.0.2.2:8000"
     * - Khi chạy trên thiết bị thật kết nối LAN: thay bằng IP máy tính
     */
    private const val BASE_URL = "http://192.168.2.21:8000"

    /**
     * Endpoint nhận payload phân tích.
     * 
     * Nếu gặp HTTP 404, thử các endpoint khác:
     * - "/analyze"
     * - "/api/analyze"
     * - "/scan"
     * - Xem backend logs hoặc curl http://localhost:8000/openapi.json
     */
    private const val ANALYZE_ENDPOINT = "$BASE_URL/api/v1/scan"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val gson = Gson()

    private val httpClient = OkHttpClient.Builder()
        // HTTP/2 ưu tiên hơn HTTP/1.1 — multiplexing giảm latency trên LAN
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        // Connection pool: tái sử dụng socket, tránh TCP handshake mỗi request
        .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
        // Timeout rút ngắn hơn vì backend xử lý nhanh
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        // Header để backend biết client hỗ trợ GZIP (nén response)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("Accept-Encoding", "gzip")
                .build()
            chain.proceed(request)
        }
        .build()

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Sealed class đại diện cho kết quả của một lần gọi API.
     */
    sealed class ApiResult {
        /** Gọi thành công – [body] là response body dạng chuỗi JSON (nếu có). */
        data class Success(val body: String?) : ApiResult()

        /** Gọi thất bại – [message] mô tả lỗi. */
        data class Error(val message: String, val cause: Throwable? = null) : ApiResult()
    }

    /**
     * Serialize [payload] thành JSON và POST lên [ANALYZE_ENDPOINT].
     *
     * **Phải gọi từ background thread / coroutine Dispatchers.IO.**
     *
     * @param payload Dữ liệu tổng hợp cần gửi
     * @return [ApiResult.Success] với response body, hoặc [ApiResult.Error] nếu thất bại
     */
    fun sendScanPayload(payload: ScanPayload): ApiResult {
        return try {
            // ── Đo thời gian serialize ─────────────────────────────────────────
            val t0 = System.currentTimeMillis()
            val json = gson.toJson(payload)
            val tSerialize = System.currentTimeMillis() - t0

            android.util.Log.d("ApiService", "═══════════════════════════════════════")
            android.util.Log.d("ApiService", "🔹 Sending API Request")
            android.util.Log.d("ApiService", "📍 URL: $ANALYZE_ENDPOINT")
            android.util.Log.d("ApiService", "📦 Payload size: ${json.length} bytes (~${json.length / 1024}KB)")
            android.util.Log.d("ApiService", "⏱️  Serialize time: ${tSerialize}ms")
            android.util.Log.d("ApiService", "═══════════════════════════════════════")

            val requestBody = json.toRequestBody(JSON_MEDIA_TYPE)
            val request = Request.Builder()
                .url(ANALYZE_ENDPOINT)
                .post(requestBody)
                .addHeader("Accept", "application/json")
                // Gợi ý backend nén response
                .addHeader("Accept-Encoding", "gzip")
                .build()

            // ── Đo thời gian network (connect + write + read) ─────────────────
            val tNet0 = System.currentTimeMillis()
            httpClient.newCall(request).execute().use { response ->
                val tConnect = System.currentTimeMillis() - tNet0
                val body = response.body?.string()
                val tTotal = System.currentTimeMillis() - tNet0

                if (response.isSuccessful) {
                    android.util.Log.d("ApiService", "✅ Success - HTTP ${response.code}")
                    android.util.Log.d("ApiService", "📊 Network breakdown:")
                    android.util.Log.d("ApiService", "   • Total RTT   : ${tTotal}ms")
                    android.util.Log.d("ApiService", "   • Response sz : ${body?.length ?: 0} bytes")
                    android.util.Log.d("ApiService", "   • Protocol    : ${response.protocol}")
                    ApiResult.Success(body)
                } else {
                    val msg = "HTTP ${response.code}: ${response.message}"
                    android.util.Log.w("ApiService", "❌ Error - $msg (after ${tTotal}ms)")
                    android.util.Log.w("ApiService", "⚠️  If HTTP 404: endpoint may be incorrect")
                    android.util.Log.w("ApiService", "💡 Check backend logs or curl $ANALYZE_ENDPOINT")
                    ApiResult.Error(msg)
                }
            }
        } catch (e: IOException) {
            android.util.Log.e("ApiService", "Network error", e)
            ApiResult.Error("Network error: ${e.message}", e)
        } catch (e: Exception) {
            android.util.Log.e("ApiService", "Unexpected error", e)
            ApiResult.Error("Unexpected error: ${e.message}", e)
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * Tiện ích để serialize payload thành JSON String mà không gửi,
     * hữu ích khi debug hoặc log.
     */
    fun toJson(payload: ScanPayload): String = gson.toJson(payload)
    
    /**
     * Debug helper: log the current endpoint being used
     * Hữu ích khi troubleshooting HTTP 404 errors
     */
    fun getConfigInfo(): String {
        return """
            ┌─ API Configuration ─────────────────────┐
            │ Base URL: $BASE_URL
            │ Endpoint: $ANALYZE_ENDPOINT
            │ Method: POST
            │ Content-Type: application/json
            └─────────────────────────────────────────┘
        """.trimIndent()
    }
}
