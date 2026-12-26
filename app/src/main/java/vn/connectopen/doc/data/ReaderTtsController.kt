package vn.connectopen.doc.data

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class ReaderTtsController(context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady = false
    private val appContext = context.applicationContext

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speechRate = MutableStateFlow(1.0f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private var pendingChunks: List<String> = emptyList()
    private var currentChunkIndex = 0

    fun speakText(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return

        pendingChunks = splitIntoChunks(cleaned)
        currentChunkIndex = 0

        if (tts == null) {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isReady = true
                    configureLocaleAndRate(cleaned)
                    attachListener()
                    speakCurrentChunk()
                }
            }
        } else if (isReady) {
            configureLocaleAndRate(cleaned)
            speakCurrentChunk()
        }
    }

    fun setSpeechRate(rate: Float) {
        _speechRate.value = rate.coerceIn(0.75f, 1.75f)
        tts?.setSpeechRate(_speechRate.value)
    }

    fun stop() {
        pendingChunks = emptyList()
        currentChunkIndex = 0
        _isSpeaking.value = false
        tts?.stop()
    }

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
        isReady = false
    }

    private fun configureLocaleAndRate(sample: String) {
        val engine = tts ?: return
        val hasVietnamese = sample.any { it in '\u00C0'..'\u1EF9' }
        val targetLocale = if (hasVietnamese) Locale("vi", "VN") else Locale.US
        val res = engine.setLanguage(targetLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.language = Locale.getDefault()
        }
        engine.setSpeechRate(_speechRate.value)
    }

    private fun attachListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                currentChunkIndex += 1
                if (currentChunkIndex < pendingChunks.size) {
                    speakCurrentChunk()
                } else {
                    _isSpeaking.value = false
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _isSpeaking.value = false
            }
        })
    }

    private fun speakCurrentChunk() {
        val engine = tts ?: return
        if (currentChunkIndex !in pendingChunks.indices) {
            _isSpeaking.value = false
            return
        }
        _isSpeaking.value = true
        val chunk = pendingChunks[currentChunkIndex]
        engine.speak(chunk, TextToSpeech.QUEUE_FLUSH, null, "doc_chunk_$currentChunkIndex")
    }

    private fun splitIntoChunks(text: String): List<String> {
        val maxLen = 1200
        if (text.length <= maxLen) return listOf(text)
        val chunks = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            val end = minOf(start + maxLen, text.length)
            val breakAt = if (end < text.length) {
                text.lastIndexOf('\n', end).takeIf { it > start }
                    ?: text.lastIndexOf('.', end).takeIf { it > start }
                    ?: end
            } else {
                end
            }
            chunks.add(text.substring(start, breakAt).trim())
            start = breakAt
            while (start < text.length && text[start].isWhitespace()) start += 1
        }
        return chunks.filter { it.isNotEmpty() }
    }
}
