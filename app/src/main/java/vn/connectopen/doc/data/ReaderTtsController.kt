package vn.connectopen.doc.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

data class TtsUiState(
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val speechRate: Float = 1.0f,
    val availableVoices: List<SystemVoiceOption> = emptyList(),
    val activeVoiceName: String = "",
    val activeVoiceLabel: String = "",
    val segments: List<TtsSegment> = emptyList(),
    val currentSegmentIndex: Int = 0,
    val wordStart: Int = 0,
    val wordEnd: Int = 0,
    val utteranceSeq: Long = 0L,
    val sleepTimerMinutes: Int = 0,
    val sleepRemainingSeconds: Int = 0,
    val previewingVoiceName: String? = null
) {
    val activeSegment: TtsSegment?
        get() = segments.getOrNull(currentSegmentIndex)
    val isDockVisible: Boolean
        get() = isSpeaking || isPaused
}

class ReaderTtsController(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var tts: TextToSpeech? = null
    private var isReady = false
    private var nativeVoices: List<Voice> = emptyList()

    private val _ttsState = MutableStateFlow(TtsUiState())
    val ttsState: StateFlow<TtsUiState> = _ttsState.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speechRate = MutableStateFlow(1.0f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private var prefAutoDetectLanguage: Boolean = true
    private var prefVoiceVi: String = ""
    private var prefVoiceEn: String = ""
    private var prefVoiceDefault: String = ""
    private var sleepTimerDefaultMin: Int = 0
    private var sleepCountdownJob: Job? = null
    private var onSleepTimerElapsed: (() -> Unit)? = null

    private var pendingActionAfterInit: (() -> Unit)? = null
    private var activeSegmentUtteranceId: String? = null
    private var previewUtteranceId: String? = null

    fun setOnSleepTimerElapsedListener(listener: () -> Unit) {
        onSleepTimerElapsed = listener
    }

    fun applyPreferences(
        speechRate: Float,
        autoDetectLanguage: Boolean,
        voiceNameVi: String,
        voiceNameEn: String,
        voiceNameDefault: String,
        sleepTimerMinutes: Int
    ) {
        val clampedRate = speechRate.coerceIn(0.75f, 1.75f)
        _speechRate.value = clampedRate
        prefAutoDetectLanguage = autoDetectLanguage
        prefVoiceVi = voiceNameVi
        prefVoiceEn = voiceNameEn
        prefVoiceDefault = voiceNameDefault
        sleepTimerDefaultMin = sleepTimerMinutes.coerceAtLeast(0)

        tts?.setSpeechRate(clampedRate)
        _ttsState.update { state ->
            state.copy(
                speechRate = clampedRate,
                sleepTimerMinutes = if (state.isDockVisible) state.sleepTimerMinutes else sleepTimerDefaultMin
            )
        }
        refreshActiveVoiceMeta(_ttsState.value.activeSegment?.text.orEmpty())
    }

    fun ensureVoicesLoaded() {
        ensureEngineInitialized {}
    }

    fun speakText(text: String) {
        val segments = TextReadabilityAnalyzer.splitSentences(text).mapIndexed { i, s ->
            TtsSegment(index = i, text = s, pageOrSlideIndex = -1)
        }
        speakSegments(segments)
    }

    fun speakSegments(segments: List<TtsSegment>, startIndex: Int = 0) {
        val cleanSegments = segments.filter { it.text.isNotBlank() }
        if (cleanSegments.isEmpty()) return
        val safeStart = startIndex.coerceIn(0, cleanSegments.lastIndex)

        _ttsState.update {
            it.copy(
                segments = cleanSegments,
                currentSegmentIndex = safeStart,
                wordStart = 0,
                wordEnd = 0,
                isPaused = false,
                previewingVoiceName = null,
                sleepTimerMinutes = sleepTimerDefaultMin
            )
        }
        startSleepCountdownIfNeeded(sleepTimerDefaultMin)

        ensureEngineInitialized {
            speakCurrentSegment()
        }
    }

    fun previewVoice(option: SystemVoiceOption) {
        val sample = when {
            option.isVietnamese -> "Xin chào, đây là giọng đọc của Doc Connect."
            option.isEnglish -> "Hello, this is a voice preview from Doc Connect."
            else -> "Doc Connect."
        }
        ensureEngineInitialized {
            val engine = tts ?: return@ensureEngineInitialized
            val targetVoice = nativeVoices.firstOrNull { it.name == option.name }
            if (targetVoice != null) {
                runCatching { engine.voice = targetVoice }
            }
            engine.setSpeechRate(_speechRate.value)
            val id = "preview_${System.nanoTime()}"
            previewUtteranceId = id
            _ttsState.update {
                it.copy(
                    isSpeaking = false,
                    isPaused = if (it.segments.isNotEmpty()) true else false,
                    previewingVoiceName = option.name
                )
            }
            _isSpeaking.value = false
            engine.speak(sample, TextToSpeech.QUEUE_FLUSH, null, id)
        }
    }

    fun pause() {
        if (!_ttsState.value.isSpeaking) return
        activeSegmentUtteranceId = null
        previewUtteranceId = null
        _isSpeaking.value = false
        _ttsState.update { it.copy(isSpeaking = false, isPaused = true) }
        tts?.stop()
    }

    fun resume() {
        val state = _ttsState.value
        if (state.segments.isEmpty()) return
        ensureEngineInitialized {
            speakCurrentSegment()
        }
    }

    fun nextSentence() {
        val state = _ttsState.value
        if (state.segments.isEmpty()) return
        val next = (state.currentSegmentIndex + 1).coerceAtMost(state.segments.lastIndex)
        _ttsState.update { it.copy(currentSegmentIndex = next, wordStart = 0, wordEnd = 0, isPaused = false) }
        ensureEngineInitialized { speakCurrentSegment() }
    }

    fun previousSentence() {
        val state = _ttsState.value
        if (state.segments.isEmpty()) return
        val prev = (state.currentSegmentIndex - 1).coerceAtLeast(0)
        _ttsState.update { it.copy(currentSegmentIndex = prev, wordStart = 0, wordEnd = 0, isPaused = false) }
        ensureEngineInitialized { speakCurrentSegment() }
    }

    fun jumpToSegment(index: Int) {
        val state = _ttsState.value
        if (index !in state.segments.indices) return
        _ttsState.update { it.copy(currentSegmentIndex = index, wordStart = 0, wordEnd = 0, isPaused = false) }
        ensureEngineInitialized { speakCurrentSegment() }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.75f, 1.75f)
        _speechRate.value = clamped
        _ttsState.update { it.copy(speechRate = clamped) }
        tts?.setSpeechRate(clamped)
        if (_ttsState.value.isSpeaking) {
            speakCurrentSegment()
        }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        val safe = minutes.coerceAtLeast(0)
        sleepTimerDefaultMin = safe
        _ttsState.update { it.copy(sleepTimerMinutes = safe) }
        if (_ttsState.value.isDockVisible) {
            startSleepCountdownIfNeeded(safe)
        } else {
            sleepCountdownJob?.cancel()
            _ttsState.update { it.copy(sleepRemainingSeconds = 0) }
        }
    }

    fun stop() {
        sleepCountdownJob?.cancel()
        activeSegmentUtteranceId = null
        previewUtteranceId = null
        _isSpeaking.value = false
        _ttsState.update {
            it.copy(
                isSpeaking = false,
                isPaused = false,
                segments = emptyList(),
                currentSegmentIndex = 0,
                wordStart = 0,
                wordEnd = 0,
                sleepRemainingSeconds = 0,
                previewingVoiceName = null
            )
        }
        tts?.stop()
    }

    fun release() {
        stop()
        scope.cancel()
        runCatching { tts?.shutdown() }
        tts = null
        isReady = false
    }

    private fun startSleepCountdownIfNeeded(minutes: Int) {
        sleepCountdownJob?.cancel()
        if (minutes <= 0) {
            _ttsState.update { it.copy(sleepRemainingSeconds = 0) }
            return
        }
        val totalSec = minutes * 60
        _ttsState.update { it.copy(sleepRemainingSeconds = totalSec) }
        sleepCountdownJob = scope.launch {
            var remaining = totalSec
            while (isActive && remaining > 0) {
                delay(1000L)
                if (_ttsState.value.isSpeaking) {
                    remaining -= 1
                    _ttsState.update { it.copy(sleepRemainingSeconds = remaining) }
                }
            }
            if (isActive && remaining <= 0 && _ttsState.value.isDockVisible) {
                stop()
                onSleepTimerElapsed?.invoke()
            }
        }
    }

    private fun ensureEngineInitialized(onReady: () -> Unit) {
        if (tts != null && isReady) {
            refreshVoicesFromEngine()
            onReady()
            return
        }
        pendingActionAfterInit = onReady
        if (tts == null) {
            tts = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        isReady = true
                        attachListener()
                        refreshVoicesFromEngine()
                        val act = pendingActionAfterInit
                        pendingActionAfterInit = null
                        act?.invoke()
                    } else {
                        pendingActionAfterInit = null
                        _isSpeaking.value = false
                        _ttsState.update { it.copy(isSpeaking = false, isPaused = false) }
                    }
                }
            }
        }
    }

    private fun refreshVoicesFromEngine() {
        val engine = tts ?: return
        val raw = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        if (raw.isEmpty()) return
        nativeVoices = raw
        val mapped = buildSortedVoiceOptions(raw)
        _ttsState.update { state ->
            state.copy(availableVoices = mapped)
        }
        refreshActiveVoiceMeta(_ttsState.value.activeSegment?.text.orEmpty())
    }

    private fun attachListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    if (utteranceId == previewUtteranceId) return@post
                    if (utteranceId != activeSegmentUtteranceId) return@post
                    _isSpeaking.value = true
                    _ttsState.update { state ->
                        state.copy(
                            isSpeaking = true,
                            isPaused = false,
                            utteranceSeq = state.utteranceSeq + 1
                        )
                    }
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                mainHandler.post {
                    if (utteranceId != activeSegmentUtteranceId) return@post
                    val textLen = _ttsState.value.activeSegment?.text?.length ?: return@post
                    val safeStart = start.coerceIn(0, textLen)
                    val safeEnd = end.coerceIn(safeStart, textLen)
                    if (safeEnd > safeStart) {
                        _ttsState.update { it.copy(wordStart = safeStart, wordEnd = safeEnd) }
                    }
                }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    if (utteranceId == previewUtteranceId) {
                        previewUtteranceId = null
                        _ttsState.update { it.copy(previewingVoiceName = null) }
                        return@post
                    }
                    if (utteranceId != activeSegmentUtteranceId) return@post
                    val cur = _ttsState.value
                    val nextIdx = cur.currentSegmentIndex + 1
                    if (nextIdx < cur.segments.size) {
                        _ttsState.update {
                            it.copy(
                                currentSegmentIndex = nextIdx,
                                wordStart = 0,
                                wordEnd = 0
                            )
                        }
                        speakCurrentSegment()
                    } else {
                        stop()
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    if (utteranceId == previewUtteranceId) {
                        previewUtteranceId = null
                        _ttsState.update { it.copy(previewingVoiceName = null) }
                    } else if (utteranceId == activeSegmentUtteranceId) {
                        pause()
                    }
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    if (utteranceId == previewUtteranceId) {
                        previewUtteranceId = null
                        _ttsState.update { it.copy(previewingVoiceName = null) }
                    } else if (utteranceId == activeSegmentUtteranceId) {
                        pause()
                    }
                }
            }
        })
    }

    private fun speakCurrentSegment() {
        val engine = tts ?: return
        val state = _ttsState.value
        val seg = state.segments.getOrNull(state.currentSegmentIndex)
        if (seg == null) {
            stop()
            return
        }
        configureVoiceForSample(engine, seg.text)
        engine.setSpeechRate(_speechRate.value)

        val uttId = "doc_seg_${seg.index}_${System.nanoTime()}"
        activeSegmentUtteranceId = uttId
        _isSpeaking.value = true
        _ttsState.update {
            it.copy(
                isSpeaking = true,
                isPaused = false,
                wordStart = 0,
                wordEnd = 0,
                utteranceSeq = it.utteranceSeq + 1
            )
        }
        engine.speak(seg.text, TextToSpeech.QUEUE_FLUSH, null, uttId)
    }

    private fun configureVoiceForSample(engine: TextToSpeech, sample: String) {
        val hasVietnamese = sample.any { it in '\u00C0'..'\u1EF9' }
        val chosenVoiceName = when {
            !prefAutoDetectLanguage && prefVoiceDefault.isNotBlank() -> prefVoiceDefault
            prefAutoDetectLanguage && hasVietnamese && prefVoiceVi.isNotBlank() -> prefVoiceVi
            prefAutoDetectLanguage && !hasVietnamese && prefVoiceEn.isNotBlank() -> prefVoiceEn
            else -> ""
        }

        val options = _ttsState.value.availableVoices
        val fallbackVoiceName = if (chosenVoiceName.isNotBlank()) {
            chosenVoiceName
        } else if (hasVietnamese) {
            options.firstOrNull { it.isVietnamese && !it.isNetworkRequired }?.name
                ?: options.firstOrNull { it.isVietnamese }?.name
                ?: ""
        } else {
            options.firstOrNull { it.isEnglish && !it.isNetworkRequired }?.name
                ?: options.firstOrNull { it.isEnglish }?.name
                ?: ""
        }

        val matchedVoice = if (fallbackVoiceName.isNotBlank()) {
            nativeVoices.firstOrNull { it.name == fallbackVoiceName }
        } else null

        if (matchedVoice != null) {
            runCatching { engine.voice = matchedVoice }
        } else {
            val targetLocale = if (hasVietnamese) Locale("vi", "VN") else Locale.US
            val res = engine.setLanguage(targetLocale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.language = Locale.getDefault()
            }
        }
        refreshActiveVoiceMeta(sample)
    }

    private fun refreshActiveVoiceMeta(sample: String) {
        val hasVietnamese = sample.any { it in '\u00C0'..'\u1EF9' }
        val opts = _ttsState.value.availableVoices
        val activeName = when {
            !prefAutoDetectLanguage && prefVoiceDefault.isNotBlank() -> prefVoiceDefault
            prefAutoDetectLanguage && hasVietnamese && prefVoiceVi.isNotBlank() -> prefVoiceVi
            prefAutoDetectLanguage && !hasVietnamese && prefVoiceEn.isNotBlank() -> prefVoiceEn
            hasVietnamese -> opts.firstOrNull { it.isVietnamese && !it.isNetworkRequired }?.name
                ?: opts.firstOrNull { it.isVietnamese }?.name.orEmpty()
            else -> opts.firstOrNull { it.isEnglish && !it.isNetworkRequired }?.name
                ?: opts.firstOrNull { it.isEnglish }?.name
                ?: opts.firstOrNull()?.name.orEmpty()
        }
        val activeOpt = opts.firstOrNull { it.name == activeName }
        val label = activeOpt?.displayName ?: if (hasVietnamese) "Tiếng Việt" else "Hệ thống"
        _ttsState.update { it.copy(activeVoiceName = activeName, activeVoiceLabel = label) }
    }

    companion object {
        internal fun buildSortedVoiceOptions(voices: List<Voice>): List<SystemVoiceOption> {
            val viCounters = HashMap<String, Int>()
            val unsorted = voices.map { v ->
                val tag = v.locale?.toLanguageTag().orEmpty()
                val lang = v.locale?.language?.lowercase(Locale.ROOT).orEmpty()
                val isVi = lang == "vi"
                val isEn = lang == "en"
                val langLabel = when {
                    isVi -> "Tiếng Việt"
                    isEn -> "English (${v.locale?.country?.ifBlank { "US" } ?: "US"})"
                    else -> v.locale?.getDisplayName(Locale("vi", "VN"))?.ifBlank { tag } ?: tag
                }
                SystemVoiceOption(
                    name = v.name,
                    localeTag = tag,
                    languageLabel = langLabel,
                    displayName = langLabel,
                    isNetworkRequired = v.isNetworkConnectionRequired,
                    qualityScore = v.quality,
                    isVietnamese = isVi,
                    isEnglish = isEn
                )
            }

            val sorted = unsorted.sortedWith(
                compareByDescending<SystemVoiceOption> { it.isVietnamese }
                    .thenByDescending { it.isEnglish }
                    .thenBy { it.isNetworkRequired }
                    .thenByDescending { it.qualityScore }
                    .thenBy { it.localeTag }
                    .thenBy { it.name }
            )

            return sorted.map { item ->
                val key = item.languageLabel
                val idx = (viCounters[key] ?: 0) + 1
                viCounters[key] = idx
                val pretty = "${item.languageLabel} · #$idx"
                item.copy(displayName = pretty)
            }
        }
    }
}
