package com.nikarmo.autoweather.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Unified Gemini Voice Forecast & Rain Briefing engine shared by Android Auto and the phone UI.
 *
 * When a Gemini API key is configured (via BuildConfig or Phone Settings), this manager:
 *  1. Calls `gemini-4-hydrogen` to craft a concise, natural, driver-safe 2–3 sentence EN/PL briefing
 *     covering current conditions, 60-minute rain/snow/sleet/fog timing, and road/visibility safety.
 *  2. Calls `gemini-3.8-flash-lite-tts` to synthesize natural speech WAV audio (`Kore` voice).
 *  3. Requests Android Auto navigation-guidance transient ducking audio focus so car music/radio
 *     ducks smoothly while speaking and resumes immediately afterward.
 *
 * If offline, unconfigured, or if Gemini TTS is unavailable, it gracefully falls back to Android's
 * built-in TextToSpeech engine using the exact same car audio focus ducking.
 */
object GeminiVoiceBriefingManager {

    enum class BriefingState {
        IDLE,
        LOADING,
        SPEAKING,
    }

    private const val GEMINI_TEXT_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent"
    private const val GEMINI_TTS_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash-lite-tts:generateContent"
    private const val USER_AGENT = "aistudio-build"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(BriefingState.IDLE)
    val state: StateFlow<BriefingState> = _state.asStateFlow()

    private val _activeScript = MutableStateFlow<String?>(null)
    val activeScript: StateFlow<String?> = _activeScript.asStateFlow()

    private val stateListeners = CopyOnWriteArraySet<(BriefingState) -> Unit>()

    private val playbackLock = Any()
    private var activeJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var ttsEngine: TextToSpeech? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null

    private val navSpeechAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    fun addStateListener(listener: (BriefingState) -> Unit) {
        stateListeners.add(listener)
    }

    fun removeStateListener(listener: (BriefingState) -> Unit) {
        stateListeners.remove(listener)
    }

    private fun updateState(next: BriefingState, script: String? = _activeScript.value) {
        val changed = _state.value != next
        _state.value = next
        _activeScript.value = script
        if (changed) {
            mainHandler.post {
                stateListeners.forEach { listener ->
                    runCatching { listener(next) }
                }
            }
        }
    }

    fun isActive(): Boolean = _state.value != BriefingState.IDLE

    fun toggleBriefing(
        context: Context,
        city: WeatherCityData,
        units: UnitSystem,
        geminiApiKey: String,
        onFeedback: ((String) -> Unit)? = null,
    ) {
        if (_state.value != BriefingState.IDLE) {
            stop()
            notifyFeedback(onFeedback, AppStrings.tr("Briefing stopped", "Zatrzymano komunikat"))
            return
        }

        val appCtx = context.applicationContext
        val apiKey = geminiApiKey.trim()
        val locatingMsg = AppStrings.tr(
            "Updating location & forecast…",
            "Aktualizowanie lokalizacji i prognozy…",
        )

        updateState(BriefingState.LOADING, locatingMsg)
        notifyFeedback(onFeedback, locatingMsg)

        activeJob?.cancel()
        activeJob = scope.launch {
            var targetCity = city
            try {
                targetCity = runCatching {
                    MockWeatherRepository.refreshLocationAndWeatherForVoiceSync(appCtx)
                }.getOrNull() ?: city

                if (!isActive) return@launch

                val preparingMsg = if (apiKey.isNotEmpty()) {
                    AppStrings.tr(
                        "Preparing Gemini briefing for ${targetCity.name}…",
                        "Przygotowywanie komunikatu Gemini: ${targetCity.name}…",
                    )
                } else {
                    AppStrings.tr(
                        "Reading forecast for ${targetCity.name}…",
                        "Czytanie prognozy dla: ${targetCity.name}…",
                    )
                }
                updateState(BriefingState.LOADING, preparingMsg)
                notifyFeedback(onFeedback, preparingMsg)

                var script: String? = null
                var wavBytes: ByteArray? = null

                if (apiKey.isNotEmpty() && targetCity.hasLiveData) {
                    script = runCatching { requestGeminiScript(targetCity, units, apiKey) }.getOrNull()
                    if (!isActive) return@launch
                    if (!script.isNullOrBlank()) {
                        wavBytes = runCatching { requestGeminiTtsAudio(script, apiKey) }.getOrNull()
                    }
                }

                if (!isActive) return@launch

                val finalScript = if (!script.isNullOrBlank()) script else buildFallbackScript(targetCity, units)

                if (wavBytes != null && wavBytes.isNotEmpty()) {
                    playWavAudio(appCtx, wavBytes, finalScript, onFeedback)
                } else {
                    speakWithDeviceTts(appCtx, finalScript, onFeedback)
                }
            } catch (_: Throwable) {
                if (isActive) {
                    val fallback = buildFallbackScript(targetCity, units)
                    speakWithDeviceTts(appCtx, fallback, onFeedback)
                }
            }
        }
    }

    /**
     * Refreshes live GPS location and weather first, then plays a test voice alert via TTS
     * for the resolved current location.
     */
    fun speakTestAlertWithFreshLocation(context: Context, units: UnitSystem) {
        val appCtx = context.applicationContext
        if (_state.value != BriefingState.IDLE) {
            stop()
        }
        val locatingMsg = AppStrings.tr(
            "Updating location for TTS test…",
            "Aktualizowanie lokalizacji przed testem TTS…",
        )
        updateState(BriefingState.LOADING, locatingMsg)
        activeJob?.cancel()
        activeJob = scope.launch {
            val freshCity = runCatching {
                MockWeatherRepository.refreshLocationAndWeatherForVoiceSync(appCtx)
            }.getOrNull() ?: MockWeatherRepository.selectedCity.value
            if (!isActive) return@launch
            val sample = MockWeatherRepository.buildTestVoiceAlertText(freshCity, units)
            speakWithDeviceTts(appCtx, sample, onFeedback = null)
        }
    }

    /**
     * Speaks a short 1-sentence safety alert directly via device TTS using car navigation-guidance
     * audio ducking. Skips cleanly if a full briefing is already loading or speaking unless
     * [forceInterrupt] is true (e.g., user tapped "Test TTS").
     */
    fun speakShortAlert(context: Context, text: String, forceInterrupt: Boolean = false) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!forceInterrupt && _state.value != BriefingState.IDLE) return
        if (forceInterrupt && _state.value != BriefingState.IDLE) {
            stop()
        }
        val appCtx = context.applicationContext
        scope.launch {
            speakWithDeviceTts(appCtx, clean, onFeedback = null)
        }
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        synchronized(playbackLock) {
            runCatching {
                mediaPlayer?.stop()
            }
            runCatching {
                mediaPlayer?.release()
            }
            mediaPlayer = null

            runCatching {
                ttsEngine?.stop()
                ttsEngine?.shutdown()
            }
            ttsEngine = null

            abandonCarAudioFocusLocked()
        }
        updateState(BriefingState.IDLE, null)
    }

    private fun notifyFeedback(onFeedback: ((String) -> Unit)?, message: String) {
        if (onFeedback == null) return
        mainHandler.post {
            runCatching { onFeedback(message) }
        }
    }

    private fun requestCarAudioFocusLocked(context: Context) {
        val am = (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager) ?: return
        audioManager = am
        abandonCarAudioFocusLocked()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(navSpeechAttributes)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { focusChange ->
                if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                    focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    stop()
                }
            }
            .build()
        focusRequest = req
        runCatching { am.requestAudioFocus(req) }
    }

    private fun abandonCarAudioFocusLocked() {
        val am = audioManager
        val req = focusRequest
        if (am != null && req != null) {
            runCatching { am.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }

    private fun playWavAudio(
        context: Context,
        wavBytes: ByteArray,
        script: String,
        onFeedback: ((String) -> Unit)?,
    ) {
        val audioFile = File(context.cacheDir, "gemini_weather_briefing.wav")
        audioFile.writeBytes(wavBytes)

        synchronized(playbackLock) {
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
            requestCarAudioFocusLocked(context)

            val player = MediaPlayer().apply {
                setAudioAttributes(navSpeechAttributes)
                setDataSource(audioFile.absolutePath)
                setOnCompletionListener {
                    synchronized(playbackLock) {
                        runCatching { release() }
                        if (mediaPlayer === this) {
                            mediaPlayer = null
                        }
                        abandonCarAudioFocusLocked()
                    }
                    updateState(BriefingState.IDLE, null)
                }
                setOnErrorListener { _, _, _ ->
                    synchronized(playbackLock) {
                        runCatching { release() }
                        if (mediaPlayer === this) {
                            mediaPlayer = null
                        }
                        abandonCarAudioFocusLocked()
                    }
                    // Fall back to device TTS with the Gemini-authored script on playback error
                    speakWithDeviceTts(context, script, onFeedback)
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
        }

        updateState(BriefingState.SPEAKING, script)
        notifyFeedback(
            onFeedback,
            AppStrings.tr("Gemini voice briefing", "Komunikat głosowy Gemini"),
        )
    }

    private fun speakWithDeviceTts(
        context: Context,
        script: String,
        onFeedback: ((String) -> Unit)?,
    ) {
        updateState(BriefingState.SPEAKING, script)
        notifyFeedback(
            onFeedback,
            AppStrings.tr("Speaking forecast", "Czytanie prognozy"),
        )

        synchronized(playbackLock) {
            runCatching {
                ttsEngine?.stop()
                ttsEngine?.shutdown()
            }
            ttsEngine = null
            requestCarAudioFocusLocked(context)

            var createdEngine: TextToSpeech? = null
            createdEngine = TextToSpeech(context) { status ->
                val engine = createdEngine ?: return@TextToSpeech
                if (status != TextToSpeech.SUCCESS) {
                    synchronized(playbackLock) {
                        runCatching { engine.shutdown() }
                        if (ttsEngine === engine) ttsEngine = null
                        abandonCarAudioFocusLocked()
                    }
                    updateState(BriefingState.IDLE, null)
                    return@TextToSpeech
                }
                runCatching {
                    engine.setAudioAttributes(navSpeechAttributes)
                    val langResult = engine.setLanguage(AppStrings.locale())
                    if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.language = Locale.getDefault()
                    }
                    engine.setSpeechRate(1.04f)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}

                        override fun onDone(utteranceId: String?) {
                            synchronized(playbackLock) {
                                runCatching { engine.shutdown() }
                                if (ttsEngine === engine) ttsEngine = null
                                abandonCarAudioFocusLocked()
                            }
                            updateState(BriefingState.IDLE, null)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            synchronized(playbackLock) {
                                runCatching { engine.shutdown() }
                                if (ttsEngine === engine) ttsEngine = null
                                abandonCarAudioFocusLocked()
                            }
                            updateState(BriefingState.IDLE, null)
                        }
                    })
                    engine.speak(script, TextToSpeech.QUEUE_FLUSH, null, "auto_weather_briefing")
                }.onFailure {
                    synchronized(playbackLock) {
                        runCatching { engine.shutdown() }
                        if (ttsEngine === engine) ttsEngine = null
                        abandonCarAudioFocusLocked()
                    }
                    updateState(BriefingState.IDLE, null)
                }
            }
            ttsEngine = createdEngine
        }
    }

    private fun requestGeminiScript(
        city: WeatherCityData,
        units: UnitSystem,
        apiKey: String,
    ): String? {
        val isPolish = AppStrings.isPolish
        val tempUnit = if (units == UnitSystem.IMPERIAL) "Fahrenheit" else "Celsius"
        val speedUnit = if (units == UnitSystem.IMPERIAL) "mph" else "km/h"
        val displayTemp = if (units == UnitSystem.IMPERIAL) ((city.tempC * 9.0 / 5.0) + 32.0).roundToInt() else city.tempC
        val displayFeels = if (units == UnitSystem.IMPERIAL) ((city.feelsLikeC * 9.0 / 5.0) + 32.0).roundToInt() else city.feelsLikeC
        val displayHigh = if (units == UnitSystem.IMPERIAL) ((city.highC * 9.0 / 5.0) + 32.0).roundToInt() else city.highC
        val displayLow = if (units == UnitSystem.IMPERIAL) ((city.lowC * 9.0 / 5.0) + 32.0).roundToInt() else city.lowC
        val displayWind = if (units == UnitSystem.IMPERIAL) (city.windKmh * 0.621371).roundToInt() else city.windKmh
        val displayGust = if (units == UnitSystem.IMPERIAL) (city.windGustKmh * 0.621371).roundToInt() else city.windGustKmh
        val displayVis = WeatherFormatters.formatDistance(city.visibilityKm, units)

        val nowcastArray = JSONArray()
        city.nowcast60m.take(12).forEach { slot ->
            nowcastArray.put(
                JSONObject()
                    .put("min", slot.minuteOffset)
                    .put("mmH", (slot.mmPerHour * 10.0).roundToInt() / 10.0)
                    .put("prob", slot.probability)
            )
        }

        val hoursArray = JSONArray()
        city.hourly.take(6).forEach { slot ->
            hoursArray.put(
                JSONObject()
                    .put("time", slot.time)
                    .put("tempC", slot.tempC)
                    .put("condition", slot.condition.name.lowercase(Locale.US))
                    .put("precipProb", slot.rainChance)
                    .put("mmH", (slot.rainMm * 10.0).roundToInt() / 10.0)
            )
        }

        val warningsArray = JSONArray()
        city.imgwWarnings.take(3).forEach { w ->
            warningsArray.put(
                JSONObject()
                    .put("event", w.event)
                    .put("level", w.level)
                    .put("probability", w.probability)
                    .put("validTo", w.validToShort)
                    .put("description", w.description.take(200))
            )
        }

        val telemetryJson = JSONObject()
            .put("city", city.name)
            .put("tempUnit", tempUnit)
            .put("temp", displayTemp)
            .put("feelsLike", displayFeels)
            .put("todayHigh", displayHigh)
            .put("todayLow", displayLow)
            .put("condition", AppStrings.conditionLabel(city.condition, city.conditionLabel))
            .put("rainRateMmH", (city.rainRateMmH * 10.0).roundToInt() / 10.0)
            .put("rainHeadline", AppStrings.localizeRainHeadline(city.rainSummaryHeadline))
            .put("rainSubtext", city.rainSummarySubtext)
            .put("roadCondition", AppStrings.roadCondition(city.roadCondition))
            .put("wiperRecommendation", AppStrings.wiperSpeed(city.wiperRecommendation))
            .put("visibility", displayVis)
            .put("wind", "$displayWind $speedUnit")
            .put("gusts", "$displayGust $speedUnit")
            .put("imgwWarnings", warningsArray)
            .put("nowcast60m", nowcastArray)
            .put("nextHours", hoursArray)

        val langRule = if (isPolish) {
            "Speak naturally in Polish (polski)."
        } else {
            "Speak naturally in English."
        }
        val systemText =
            "You are an in-car Android Auto weather voice copilot. $langRule " +
                "Write ONLY a concise spoken weather and precipitation briefing in 2 to 3 short sentences (max 60 words). " +
                "Cover current temperature and condition, 60-minute rain, snow, sleet, or fog outlook with timing, and any active IMGW meteorological warning (degree and hazard) or a quick road tip. " +
                "Plain spoken text only, no markdown, no bullets, no emojis, no greeting."

        val requestBody = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemText))
                )
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    "Create a concise spoken driving weather and rain briefing from this live telemetry:\n$telemetryJson"
                                )
                            )
                        )
                )
            )
            .put(
                "generationConfig",
                JSONObject().put(
                    "thinkingConfig",
                    JSONObject().put("thinkingLevel", "LOW")
                )
            )

        val responseJson = postGeminiJson(GEMINI_TEXT_URL, apiKey, requestBody, timeoutMs = 15_000)
            ?: return null
        val candidates = responseJson.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return null
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val text = parts.optJSONObject(i)?.optString("text", "").orEmpty()
            if (text.isNotBlank()) {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(text.trim())
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim().takeIf { it.isNotBlank() }
    }

    private fun requestGeminiTtsAudio(script: String, apiKey: String): ByteArray? {
        val requestBody = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", script))
                        )
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", "Kore")
                            )
                        )
                    )
            )

        val responseJson = postGeminiJson(GEMINI_TTS_URL, apiKey, requestBody, timeoutMs = 20_000)
            ?: return null
        val candidates = responseJson.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return null
        for (i in 0 until parts.length()) {
            val inlineData = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
            val b64 = inlineData.optString("data", "")
            if (b64.isNotBlank()) {
                return Base64.decode(b64, Base64.DEFAULT)
            }
        }
        return null
    }

    private fun postGeminiJson(
        endpoint: String,
        apiKey: String,
        body: JSONObject,
        timeoutMs: Int,
    ): JSONObject? {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("x-goog-api-key", apiKey)
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            conn.outputStream.use { out ->
                out.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299 && text.isNotBlank()) {
                JSONObject(text)
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun buildFallbackScript(city: WeatherCityData, units: UnitSystem): String {
        if (!city.hasLiveData) return AppStrings.noLiveForecast(city.name)
        val condLabel = AppStrings.conditionLabel(city.condition, city.conditionLabel)
        val headline = AppStrings.localizeRainHeadline(city.rainSummaryHeadline)
        val roadLabel = AppStrings.roadCondition(city.roadCondition)
        val tempText = WeatherFormatters.formatTemp(city.tempC, units)
        return AppStrings.tr(
            "${city.name} weather. $tempText and $condLabel. $headline. Road surface is $roadLabel.",
            "Pogoda: ${city.name}. $tempText, $condLabel. $headline. Nawierzchnia: $roadLabel.",
        )
    }
}
