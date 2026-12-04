package com.example.mobileprivacyscanner.repository

import android.content.Context
import android.util.Log
import com.example.mobileprivacyscanner.network.ApiService
import com.example.mobileprivacyscanner.data.ScanPayload
import com.example.mobileprivacyscanner.data.ScanReport
import com.google.gson.Gson
import java.io.File


// Repository chịu trách nhiệm:
//  1. Gửi [ScanPayload] lên backend qua [ApiService]
//  2. Parse JSON response thành [ScanReport]
//  3. Lưu response thô vào file cache (filesDir)

class ScanRepository(private val context: Context) {

    companion object {
        private const val TAG = "ScanRepository"
    }

    private val gson = Gson()

    sealed class ScanResult {
        data class Success(val report: ScanReport) : ScanResult()
        data class Error(val message: String) : ScanResult()
    }

    // Gửi payload lên backend
    fun scan(payload: ScanPayload): ScanResult {
        return try {
            when (val apiResult = ApiService.sendScanPayload(payload)) {
                is ApiService.ApiResult.Success -> {
                    val body = apiResult.body ?: "{}"
                    cacheResponse(payload.application.packageName, body)
                    val report = gson.fromJson(body, ScanReport::class.java)
                    Log.d(TAG, "Scan success for ${payload.application.packageName}")
                    ScanResult.Success(report)
                }
                is ApiService.ApiResult.Error -> {
                    Log.e(TAG, "Backend error: ${apiResult.message}")
                    ScanResult.Error(apiResult.message)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Scan failed", e)
            ScanResult.Error(e.message ?: "Unknown error")
        }
    }


    //Lưu response JSON thô vào cacheDir để debug hoặc offline review.
    private fun cacheResponse(packageName: String, body: String) {
        try {
            val file = File(context.cacheDir, "response_${packageName}.json")
            file.writeText(body)
            Log.d(TAG, "Cached response to ${file.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to cache response for $packageName", e)
        }
    }
}
