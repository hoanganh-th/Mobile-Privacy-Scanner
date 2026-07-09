package com.example.mobileprivacyscanner.domain.policy

import android.content.Context
import android.content.pm.PackageManager
import ai.onnxruntime.OnnxTensor
import android.util.Log
import com.example.mobileprivacyscanner.data.TrackerInfo
import com.example.mobileprivacyscanner.domain.ml.OnnxModelLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Phân tích privacy policy bằng TinyBERT ONNX.
 *
 * Pipeline hoàn chỉnh (phía frontend, không cần backend):
 *  1. [PolicyUrlResolver]    → Lấy URL policy từ Play Store
 *  2. [PolicyFetcher]        → Tải HTML, trích xuất raw text (port fetch_html + extract_text)
 *  3. [PolicyTextProcessor]  → Làm sạch, tách câu (port process_policy_text)
 *  4. Tokenize + ONNX inference → Dự đoán nhãn privacy
 *
 * Trước đây: buildText() dùng permission/tracker tên → không chính xác.
 * Bây giờ: dùng nội dung policy thật từ PolicyFetcher.
 */
class PolicyAnalyzer(private val context: Context, private val packageManager: PackageManager) {

    companion object {
        private const val TAG = "PolicyAnalyzer"
        private const val POLICY_MODEL = "tinybert_quantized.onnx"

        // Nhãn đầu ra của model — khớp với model_metadata.json
        private val LABELS = listOf("location", "contacts", "camera", "microphone", "storage", "phone", "call_log", "calendar")

        // Số lượng câu xử lý trong một mẻ (batch).
        // Lưu ý: Mô hình hiện tại được export với batch_size cố định là 1.
        private const val BATCH_SIZE = 1
    }

    private val modelLoader = OnnxModelLoader(context)
    /** Map token → index cho lookup O(1) (BERT vocab ~30k tokens). */
    private var vocabMap: HashMap<String, Int> = HashMap()

    /**
     * Khởi tạo ONNX environment và load vocab.txt từ assets.
     * Phải được gọi trước [analyzePolicy].
     */
    suspend fun initialize(): Boolean = withContext(Dispatchers.IO) {
        try {
            modelLoader.initializeEnvironment()
            vocabMap = loadVocabulary()
            val session = modelLoader.loadModel(POLICY_MODEL)
            val ok = session != null
            if (ok) Log.d(TAG, "PolicyAnalyzer initialized, vocab size=${vocabMap.size}")
            else Log.w(TAG, "ONNX model not found — will return empty result")
            ok
        } catch (e: Exception) {
            Log.e(TAG, "Initialization failed", e)
            false
        }
    }

    /**
     * Pipeline phân tích policy đầy đủ cho [packageName].
     *
     * Luồng:
     *  1. Resolve URL → PolicyUrlResolver
     *  2. Fetch + extract text → PolicyFetcher
     *  3. Process text (tách câu, làm sạch) → PolicyTextProcessor
     *  4. Tokenize + ONNX inference trên từng câu riêng lẻ
     *  5. Tổng hợp kết quả
     *
     * @return [QuickPolicyAnalysis] — luôn trả về, không throw exception
     */
    suspend fun analyzePolicy(
        packageName: String,
        permissions: List<String>,      // Giữ tham số để tương thích với MainAnalysisViewModel
        trackers: List<TrackerInfo>     // Giữ tham số để tương thích với MainAnalysisViewModel
    ): QuickPolicyAnalysis = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()

        try {
            // ── Bước 1: Lấy URL policy ───────────────────────────────────────
            val policyUrl = PolicyUrlResolver.resolve(packageName)
            if (policyUrl == null) {
                Log.w(TAG, "[$packageName] No policy URL found, returning empty result")
                return@withContext emptyResult(packageName, startTime)
            }
            Log.d(TAG, "[$packageName] Policy URL: $policyUrl")

            // ── Bước 2: Fetch HTML + extract raw text ─────────────────────────
            // Ưu tiên dùng Headless WebView để lách WAF và render nội dung SPA (như Instagram)
            val fetchResult = PolicyFetcher.fetchWithWebView(context, packageName, policyUrl)
                ?: PolicyFetcher.fetch(packageName, policyUrl) // Fallback OkHttp nếu WebView lỗi

            if (fetchResult == null) {
                Log.w(TAG, "[$packageName] Failed to fetch policy content")
                return@withContext emptyResult(packageName, startTime)
            }

            // ── Bước 3: Process text (tách câu, làm sạch, lọc boilerplate) ───
            val processResult = PolicyTextProcessor.process(fetchResult.rawText)
            val sentences = processResult.sentences
            Log.d(TAG, "[$packageName] Processed: ${sentences.size} clean sentences from ${processResult.totalRaw} raw")

            if (sentences.isEmpty()) {
                Log.w(TAG, "[$packageName] No usable sentences after processing")
                return@withContext emptyResult(packageName, startTime)
            }

            // ── Bước 4: ONNX inference ───────────────────────────────────────
            val session = modelLoader.getSession()
            val env = modelLoader.getEnvironment()
            if (session == null || env == null || vocabMap.isEmpty()) {
                Log.w(TAG, "[$packageName] ONNX not ready, skipping inference")
                return@withContext emptyResult(packageName, startTime)
            }

            Log.d(TAG, "[$packageName] Running inference on ${sentences.size} sentences in batches of $BATCH_SIZE")

            val maxLabelScores = mutableMapOf<String, Float>()
            val maxLabelEvidence = mutableMapOf<String, String>()
            LABELS.forEach {
                maxLabelScores[it] = 0f 
                maxLabelEvidence[it] = ""
            }

            var validSentences = 0
            val maxSeqLength = 128
            
            val sentenceBatches = sentences.chunked(BATCH_SIZE)
            for (batch in sentenceBatches) {
                val batchSize = batch.size
                val flatInputIds = LongArray(batchSize * maxSeqLength)
                val flatAttentionMask = LongArray(batchSize * maxSeqLength)
                val flatTokenType = LongArray(batchSize * maxSeqLength) { 0L }
                
                var hasValidSentence = false
                
                for (i in batch.indices) {
                    val inputIds = tokenizeText(batch[i])
                    if (inputIds.isNotEmpty()) {
                        hasValidSentence = true
                        for (j in 0 until maxSeqLength) {
                            val idx = i * maxSeqLength + j
                            flatInputIds[idx] = inputIds[j]
                            flatAttentionMask[idx] = if (inputIds[j] != 0L) 1L else 0L
                        }
                    }
                }
                
                if (!hasValidSentence) continue

                val shape = longArrayOf(batchSize.toLong(), maxSeqLength.toLong())
                
                val inputTensor = OnnxTensor.createTensor(env, java.nio.LongBuffer.wrap(flatInputIds), shape)
                val attentionMaskTensor = OnnxTensor.createTensor(env, java.nio.LongBuffer.wrap(flatAttentionMask), shape)
                val tokenTypeTensor = OnnxTensor.createTensor(env, java.nio.LongBuffer.wrap(flatTokenType), shape)
                
                val inputs = mapOf(
                    "input_ids" to inputTensor,
                    "attention_mask" to attentionMaskTensor,
                    "token_type_ids" to tokenTypeTensor
                )
                
                val outputName = session.outputNames.firstOrNull() ?: "output"

                val outputData = modelLoader.runInference(inputs, outputName)
                
                inputTensor.close()
                attentionMaskTensor.close()
                tokenTypeTensor.close()

                if (outputData != null) {
                    updateMaxScores(outputData, maxLabelScores, maxLabelEvidence, batch)
                    validSentences += batchSize
                }
            }

            // ── Bước 5: Tổng hợp kết quả từ tất cả câu ─────────────────────
            val elapsed = System.currentTimeMillis() - startTime
            if (validSentences == 0) return@withContext emptyResult(packageName, startTime)

            // Lấy nhãn nếu max score của nhãn đó > threshold (bất kỳ câu nào vượt ngưỡng)
            val (predictedLabels, confidence) = selectLabels(maxLabelScores, maxLabelEvidence)

            Log.d(TAG, "[$packageName] Done in ${elapsed}ms — labels=$predictedLabels conf=%.2f".format(confidence))
            QuickPolicyAnalysis(
                packageName   = packageName,
                predictedLabels = predictedLabels,
                confidence    = confidence,
                analysisTime  = elapsed
            )

        } catch (e: Exception) {
            Log.e(TAG, "[$packageName] Analysis failed", e)
            emptyResult(packageName, startTime)
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ──────────────────────────────────────────────────────────────────────────

    /**
     * Tokenize text dùng WordPiece-style matching:
     *  1. Tách từ bằng khoảng trắng / dấu câu
     *  2. Tìm token đầy đủ trong vocab
     *  3. Nếu không có → thử WordPiece subword (prefix + ##suffix)
     *  4. Nếu vẫn không có → [UNK]
     */
    private fun tokenizeText(text: String): List<Long> {
        val maxSeqLength = 128
        val unkId = (vocabMap["[UNK]"] ?: 100).toLong()

        // Tách từ thô
        val words = text.lowercase()
            .split(Regex("[\\s.,:;/?!\\-()\\[\\]{}\"'`]+"))
            .filter { it.isNotEmpty() }

        val inputIds = mutableListOf<Long>()
        inputIds.add(101L) // [CLS]

        for (word in words) {
            if (inputIds.size >= maxSeqLength - 1) break

            // Thử tra từ đầy đủ trước (O(1))
            val fullIdx = vocabMap[word]
            if (fullIdx != null) {
                inputIds.add(fullIdx.toLong())
                continue
            }

            // WordPiece greedy: chia word thành subwords
            val subIds = wordPieceTokenize(word, unkId)
            for (id in subIds) {
                if (inputIds.size >= maxSeqLength - 1) break
                inputIds.add(id)
            }
        }

        inputIds.add(102L) // [SEP]

        // Padding đến maxSeqLength
        while (inputIds.size < maxSeqLength) {
            inputIds.add(0L) // [PAD]
        }

        return inputIds
    }

    /**
     * Greedy WordPiece tokenization cho một word.
     * Trả về list sub-token IDs.
     */
    private fun wordPieceTokenize(word: String, unkId: Long): List<Long> {
        if (word.isEmpty()) return emptyList()
        val result = mutableListOf<Long>()
        var start = 0
        while (start < word.length) {
            var end = word.length
            var found = false
            while (start < end) {
                val sub = if (start == 0) word.substring(start, end)
                          else "##${word.substring(start, end)}"
                val idx = vocabMap[sub]
                if (idx != null) {
                    result.add(idx.toLong())
                    start = end
                    found = true
                    break
                }
                end--
            }
            if (!found) {
                return listOf(unkId)
            }
        }
        return result
    }

    /**
     * Load vocab.txt từ assets, trả về HashMap<token, index> để tra cứu O(1).
     */
    private fun loadVocabulary(): HashMap<String, Int> {
        return try {
            val lines = context.assets.open("vocab.txt")
                .bufferedReader()
                .use { it.readText() }
                .split("\n")
                .filter { it.isNotBlank() }
            val map = HashMap<String, Int>(lines.size * 2)
            lines.forEachIndexed { idx, token -> map[token.trim()] = idx }
            Log.d(TAG, "Vocab loaded: ${map.size} tokens")
            map
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load vocab.txt", e)
            HashMap()
        }
    }

    /**
     * Cập nhật xác suất cao nhất cho mỗi nhãn qua từng câu và lưu câu có xác suất cao nhất.
     * Model output là logits (chưa qua sigmoid).
     * Áp dụng sigmoid để chuẩn hoá về [0,1].
     */
    private fun updateMaxScores(output: FloatArray, maxScores: MutableMap<String, Float>, maxEvidence: MutableMap<String, String>, batch: List<String>) {
        output.forEachIndexed { idx, value ->
            val sentenceIdx = idx / LABELS.size
            val labelIdx = idx % LABELS.size
            // Sigmoid: chuyển logit → probability
            val prob = (1f / (1f + Math.exp(-value.toDouble()))).toFloat()
            if (prob > (maxScores[LABELS[labelIdx]] ?: 0f)) {
                maxScores[LABELS[labelIdx]] = prob
                maxEvidence[LABELS[labelIdx]] = if (sentenceIdx < batch.size) batch[sentenceIdx] else ""
            }
        }
    }

    /**
     * Chọn nhãn dựa trên max scores — threshold 0.5.
     * Trả về (Map<label, evidence>, max_confidence).
     */
    private fun selectLabels(maxScores: Map<String, Float>, maxEvidence: Map<String, String>): Pair<Map<String, String>, Double> {
        val predicted = mutableMapOf<String, String>()
        var maxConf = 0.0
        maxScores.forEach { (label, score) ->
            if (score > 0.5f) {
                predicted[label] = maxEvidence[label] ?: ""
            }
            if (score > maxConf) maxConf = score.toDouble()
        }
        return Pair(predicted, maxConf)
    }

    private fun emptyResult(packageName: String, startTime: Long) =
        QuickPolicyAnalysis(packageName, emptyMap(), 0.0, System.currentTimeMillis() - startTime)

    fun release() = modelLoader.release()
}

/**
 * Kết quả phân tích policy nhanh.
 *
 * @param packageName     Package của app đã phân tích
 * @param predictedLabels Nhãn privacy được dự đoán (e.g. COLLECTION, SHARING)
 * @param confidence      Độ tin cậy cao nhất (0.0–1.0)
 * @param analysisTime    Thời gian inference tổng (ms)
 */
data class QuickPolicyAnalysis(
    val packageName: String,
    val predictedLabels: Map<String, String>,
    val confidence: Double,
    val analysisTime: Long
)
