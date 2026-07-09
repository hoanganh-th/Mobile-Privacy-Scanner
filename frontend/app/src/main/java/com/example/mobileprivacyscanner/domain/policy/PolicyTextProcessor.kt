package com.example.mobileprivacyscanner.domain.policy

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.BreakIterator
import java.util.Locale


// Tiền xử lý văn bản policy trước khi đưa vào model ONNX.
// * Port từ policy_processor.py (backend):
// *  - python dùng spaCy sentencizer  → Kotlin dùng java.text.BreakIterator (có sẵn trong Android)
// *  - python dùng langdetect          → Kotlin dùng heuristic Latin ratio (không cần thư viện ngoài)
// *  - python dùng BOILERPLATE_RE      → Port sang Regex Kotlin
object PolicyTextProcessor {

    private const val TAG = "PolicyTextProcessor"

    // Constants
    private const val MAX_SENTENCES    = 500
    private const val MIN_SENT_CHARS   = 20
    private const val MIN_SENT_WORDS   = 5
    private const val MAX_SENT_CHARS   = 1000
    private const val MIN_LATIN_RATIO  = 0.7

    // Boilerplate regex
    private val BOILERPLATE_RE = Regex(
        """(?i)^(last\s+updated|effective\s+date).{0,60}$""" +
        """|^(all\s+rights\s+reserved|copyright\s*©?.{0,30})$""" +
        """|^(follow\s+us|back\s+to\s+top|table\s+of\s+contents)$""" +
        """|^©\s*\d{4}""" +
        """|^(click\s+here|read\s+more|learn\s+more)$""" +
        """|^(™|®|version\s+\d)"""
    )

    // Clean patterns
    private val RE_BULLET     = Regex("""^\s*[-•●→*▪+➢➤➥]+\s+""")
    private val RE_NUMBERING  = Regex("""^[(\[]?\s*\d+(?:\.\d+)*\.?\s*[)\]]?\s+""")
    private val RE_ROMAN_LEAD = Regex("""^(?:I{1,3}|IV|VI{0,3}|IX|XI{0,3})\.\s+""")
    private val RE_URL        = Regex("""https?://\S+|www\.\S+""")
    private val RE_EMAIL      = Regex("""\S+@\S+\.\S+""")
    private val RE_SPACE      = Regex("""\s+""")


    //Kết quả xử lý text policy.
    data class ProcessResult(
        val sentences: List<String>,
        val totalRaw: Int
    )

    // Hàm xử lí văn bản thô thành list clean sentence.
    suspend fun process(rawText: String): ProcessResult = withContext(Dispatchers.Default) {
        processSync(rawText)
    }


    // Đồng bộ của process() — chạy trên Dispatchers.Default.
    private fun processSync(text: String): ProcessResult {
        if (text.isBlank() || text.trim().length < MIN_SENT_CHARS) {
            return ProcessResult(emptyList(), 0)
        }

        // Tách câu bằng BreakIterator
        val rawSentences = splitIntoSentences(text)
        val totalRaw = rawSentences.size

        val results = mutableListOf<String>()
        val seen = mutableSetOf<String>()  // Dedup

        for (rawSent in rawSentences) {
            if (results.size >= MAX_SENTENCES) break

            // clean_sentence() — port từ Python
            val cleaned = cleanSentence(rawSent) ?: continue

            // is_english() — port từ Python (dùng Latin ratio thay langdetect)
            if (!isEnglish(cleaned)) continue

            // Dedup
            if (cleaned in seen) continue

            seen.add(cleaned)
            results.add(cleaned)
        }

        Log.d(TAG, "Processed: $totalRaw raw → ${results.size} clean sentences")
        return ProcessResult(sentences = results, totalRaw = totalRaw)
    }

    // Sử dụng BreakIterator để tách văn bản, có sẵn trong Android.
    private fun splitIntoSentences(text: String): List<String> {
        val sentences = mutableListOf<String>()
        val iterator = BreakIterator.getSentenceInstance(Locale.ENGLISH)
        iterator.setText(text)

        var start = iterator.first()
        var end = iterator.next()

        while (end != BreakIterator.DONE) {
            val sentence = text.substring(start, end).trim()
            if (sentence.isNotBlank()) {
                sentences.add(sentence)
            }
            start = end
            end = iterator.next()
        }
        return sentences
    }

    // Làm sạch câu
    private fun cleanSentence(text: String): String? {
        var s = text.trim()

        // Loại bỏ bullet và numbering
        s = RE_BULLET.replace(s, "")
        s = RE_NUMBERING.replace(s, "")
        s = RE_ROMAN_LEAD.replace(s, "")

        // Thay URL và email bằng khoảng trắng
        s = RE_URL.replace(s, " ")
        s = RE_EMAIL.replace(s, " ")

        // Chuẩn hoá khoảng trắng
        s = RE_SPACE.replace(s, " ").trim()

        // Kiểm tra boilerplate
        if (s.isBlank() || BOILERPLATE_RE.containsMatchIn(s)) return null

        // Kiểm tra độ dài
        if (s.length < MIN_SENT_CHARS || s.length > MAX_SENT_CHARS) return null

        // Kiểm tra số từ
        if (s.split(Regex("\\s+")).size < MIN_SENT_WORDS) return null

        return s
    }

    // Kiểm tra tiếng Anh bằng Latin ratio.
    private fun isEnglish(text: String): Boolean {
        return latinRatio(text) >= MIN_LATIN_RATIO
    }

    // Kiểm tra Latin ratio của text.
    private fun latinRatio(text: String): Float {
        val letters = text.filter { it.isLetter() }
        if (letters.isEmpty()) return 0f

        val latinCount = letters.count { c ->
            val block = Character.UnicodeBlock.of(c)
            block == Character.UnicodeBlock.BASIC_LATIN ||
            block == Character.UnicodeBlock.LATIN_1_SUPPLEMENT ||
            block == Character.UnicodeBlock.LATIN_EXTENDED_A ||
            block == Character.UnicodeBlock.LATIN_EXTENDED_B
        }

        return latinCount.toFloat() / letters.length
    }
}
