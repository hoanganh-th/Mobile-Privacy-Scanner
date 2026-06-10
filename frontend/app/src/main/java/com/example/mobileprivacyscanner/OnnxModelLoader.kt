package com.example.mobileprivacyscanner

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File

/**
 * Utility class for loading and managing ONNX Runtime models
 *
 * Handles:
 *  - Loading ONNX models from assets folder
 *  - Copying model files to app cache directory
 *  - Managing ORT sessions for inference
 */
class OnnxModelLoader(private val context: Context) {

    companion object {
        private const val TAG = "OnnxModelLoader"
        private const val MODELS_CACHE_DIR = "onnx_models"
    }

    private var ortEnvironment: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private val modelsCacheDir: File
        get() = File(context.cacheDir, MODELS_CACHE_DIR).apply {
            if (!exists()) mkdirs()
        }

    /**
     * Initialize ORT Environment (call once at app startup)
     */
    fun initializeEnvironment() {
        if (ortEnvironment == null) {
            ortEnvironment = OrtEnvironment.getEnvironment()
            android.util.Log.d(TAG, "ORT Environment initialized")
        }
    }

    /**
     * Load ONNX model from assets
     *
     * @param modelFileName Name of the model file in assets folder
     * @return OrtSession for running inference, or null if loading fails
     */
    fun loadModel(modelFileName: String): OrtSession? {
        return try {
            if (ortEnvironment == null) initializeEnvironment()

            // Copy model from assets to cache
            val modelFile = copyModelFromAssets(modelFileName)
            if (modelFile == null || !modelFile.exists()) {
                android.util.Log.e(TAG, "Model file not found: $modelFileName")
                return null
            }

            // Create ORT session — CPU-only (không dùng NNAPI)
            // Lý do: TinyBERT/BERT có nhiều ops không được NNAPI hỗ trợ (LayerNorm, attention ops…)
            // → NNAPI phải tách graph, copy data giữa NPU↔CPU hàng trăm lần/câu → CHẬM HƠN CPU thuần
            val env = ortEnvironment ?: return null
            val sessionOptions = OrtSession.SessionOptions()
            // Dùng tối đa 4 thread cho phép tính nội bộ của từng op
            sessionOptions.setIntraOpNumThreads(4)
            // Tối ưu memory allocation
            sessionOptions.setMemoryPatternOptimization(true)

            ortSession = env.createSession(modelFile.absolutePath, sessionOptions)
            android.util.Log.d(TAG, "Model loaded: $modelFileName (CPU, 4 threads)")
            ortSession
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to load model: $modelFileName", e)
            null
        }
    }

    /**
     * Copy model file from assets to cache directory
     */
    private fun copyModelFromAssets(modelFileName: String): File? {
        return try {
            val assetManager = context.assets
            val cacheFile = File(modelsCacheDir, modelFileName)

            // If already copied, return it
            if (cacheFile.exists()) {
                return cacheFile
            }

            // Copy from assets
            assetManager.open(modelFileName).use { inputStream ->
                cacheFile.outputStream().use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
            }

            android.util.Log.d(TAG, "Model file copied: ${cacheFile.absolutePath}")
            cacheFile
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Failed to copy model from assets: $modelFileName", e)
            null
        }
    }

    /**
     * Run inference on input data
     *
     * @param inputName Input node name
     * @param inputData Input tensor data
     * @param outputName Output node name
     * @return Output tensor result, or null if inference fails
     */
    fun runInference(
        inputs: Map<String, OnnxTensor>,
        outputName: String
    ): FloatArray? {
        return try {
            val session = ortSession ?: run {
                android.util.Log.e(TAG, "Session not initialized")
                return null
            }

            // QUAN TRỌNG: KHÔNG dùng .use{} vì sẽ đóng Result và làm tensor bên trong invalid.
            // Phải đọc data trước, sau đó đóng Result thủ công.
            val results = session.run(inputs)
            val outputData = try {
                val optionalValue = results.get(outputName)
                val tensor = (if (optionalValue.isPresent) optionalValue.get() else null) as? OnnxTensor
                if (tensor == null) {
                    android.util.Log.e(TAG, "Output tensor '$outputName' is null or wrong type")
                    null
                } else {
                    // Đọc toàn bộ dữ liệu ra FloatArray TRƯỚC khi đóng
                    val buf = tensor.floatBuffer
                    FloatArray(buf.remaining()).also { buf.get(it) }
                }
            } finally {
                results.close()
            }

            android.util.Log.d(TAG, "Inference completed, output size=${outputData?.size}")
            outputData
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Inference failed", e)
            null
        }
    }

    /**
     * Get ORT environment (for creating tensors)
     */
    fun getEnvironment(): OrtEnvironment? = ortEnvironment

    /**
     * Get current session
     */
    fun getSession(): OrtSession? = ortSession

    /**
     * Release resources
     */
    fun release() {
        try {
            ortSession?.close()
            ortEnvironment?.close()
            ortSession = null
            ortEnvironment = null
            android.util.Log.d(TAG, "ORT resources released")
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Error releasing resources", e)
        }
    }
}

