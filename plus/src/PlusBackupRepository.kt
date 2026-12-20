package com.voicerewriter

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

internal class PlusBackupRepository(context: Context) {
    private val app = context.applicationContext
    private val vocabulary = VocabRepository(app)
    private val tones = AppToneRepository(app)
    private val preferences = SettingsRepository(app)
    private val corpus = AtomicFile(File(app.filesDir, "correction_corpus.jsonl"))

    data class Result(val words: Int, val samples: Int, val tones: Int, val settings: Boolean)

    suspend fun export(): String = withContext(Dispatchers.IO) {
        val s = preferences.get()
        val p = JSONObject()
            .put("provider", s.provider).put("model", s.model).put("voice", s.voice)
            .put("antiAI", s.antiAI).put("temperature", s.temperature)
            .put("sttProvider", s.sttProvider).put("sttModel", s.sttModel)
            .put("sttModels", SttProfiles.safeModels(s.sttProfiles))
            .put("sttLanguage", s.sttLanguage).put("defaultMode", s.defaultMode)
            .put("deterministicCleanup", s.deterministicCleanup).put("autoCapitalize", s.autoCapitalize)
            .put("polishLevel", s.polishLevel.key).put("formattingMode", s.formattingMode.key)
            .put("paragraphMaxSentences", s.paragraphMaxSentences).put("spokenBreakCommands", s.spokenBreakCommands)
            .put("vadAutoStop", s.vadAutoStop).put("reviewBeforeInsert", s.reviewBeforeInsert)
            .put("bubbleOnlyOnFields", s.bubbleOnlyOnFields)
            .put("parakeetHotwordsExperimental", s.parakeetHotwordsExperimental)
            .put("bubbleScale", BubblePrefs.scale(app).toDouble())
            .put("bubbleOpacity", BubblePrefs.opacity(app).toDouble())
        val result = PlusBackupCodec.encode(PlusBackupCodec.Data(vocabulary.get(), tones.overrides(),
            CorrectionCorpus.all(app), p))
        require(result.toByteArray(Charsets.UTF_8).size <= PlusBackupCodec.MAX_BYTES) { "Backup troppo grande" }
        result
    }

    private fun writeSamples(list: List<CorrectionSample>) {
        val stream = corpus.startWrite()
        try {
            stream.write(list.joinToString("\n") { it.toJson().toString() }.toByteArray(Charsets.UTF_8))
            corpus.finishWrite(stream)
        } catch (e: Exception) {
            corpus.failWrite(stream)
            throw e
        }
    }

    private fun settingsFrom(s: Settings, p: JSONObject): Settings {
        // A backup never supplies a URL or a secret. Do not send an existing key to a
        // different provider; keep its provider/model until the user switches it manually.
        val requested = p.optString("provider", s.provider)
        val provider = requested.takeIf {
            it in Defaults.PROVIDERS && (it != "custom" || s.customEndpoint.isNotBlank()) &&
                (it == s.provider || s.apiKey.isBlank())
        } ?: s.provider
        val language = if (p.has("sttLanguage")) DictationLanguage.normalize(p.getString("sttLanguage")) else s.sttLanguage
        var profiles = SttProfiles.restoreModels(s.sttProfiles, p.optJSONObject("sttModels"), language)
        val desiredStt = p.optString("sttProvider", s.sttProvider)
        // Old revision 2 backups had only the active model; merge that too.
        if (SttProfiles.isKnown(desiredStt) && p.has("sttModel")) {
            val old = SttProfiles.select(profiles, desiredStt, language)
            profiles = SttProfiles.remember(profiles, desiredStt, old.copy(model = p.getString("sttModel")), language)
        }
        val stt = desiredStt.takeIf {
            SttProfiles.isKnown(it) && (it != "custom" || SttProfiles.select(profiles, it, language).endpoint.isNotBlank())
        } ?: s.sttProvider
        val active = SttProfiles.select(profiles, stt, language)
        return s.copy(
            provider = provider,
            model = if (provider == requested) p.optString("model", s.model) else s.model,
            voice = p.optString("voice", s.voice),
            antiAI = p.optBoolean("antiAI", s.antiAI),
            temperature = p.optDouble("temperature", s.temperature).coerceIn(0.0, 1.0),
            sttProvider = stt,
            sttModel = active.model, sttKey = active.key, sttEndpoint = active.endpoint,
            sttProfiles = profiles, sttLanguage = language,
            paragraphMaxSentences = p.optInt("paragraphMaxSentences", s.paragraphMaxSentences).coerceIn(2, 4),
            spokenBreakCommands = p.optBoolean("spokenBreakCommands", s.spokenBreakCommands),
            defaultMode = p.optString("defaultMode", s.defaultMode).takeIf { it == "dictate" || it == "rewrite" } ?: s.defaultMode,
            deterministicCleanup = p.optBoolean("deterministicCleanup", s.deterministicCleanup),
            autoCapitalize = p.optBoolean("autoCapitalize", s.autoCapitalize),
            polishLevel = if (p.has("polishLevel")) PolishLevel.from(p.getString("polishLevel")) else s.polishLevel,
            formattingMode = if (p.has("formattingMode")) FormattingMode.from(p.getString("formattingMode")) else s.formattingMode,
            vadAutoStop = p.optBoolean("vadAutoStop", s.vadAutoStop),
            reviewBeforeInsert = p.optBoolean("reviewBeforeInsert", s.reviewBeforeInsert),
            bubbleOnlyOnFields = p.optBoolean("bubbleOnlyOnFields", s.bubbleOnlyOnFields),
            parakeetHotwordsExperimental = p.optBoolean("parakeetHotwordsExperimental", s.parakeetHotwordsExperimental),
        )
    }

    /** Merge by canonical term and exact example; validate before any write, preserve existing data. */
    suspend fun restore(data: PlusBackupCodec.Data, restoreSettings: Boolean, recoverWords: Boolean): Result =
        withContext(Dispatchers.IO) {
            val oldWords = vocabulary.get()
            val oldTones = tones.overrides()
            val oldSamples = CorrectionCorpus.all(app)
            val oldSettings = preferences.get()
            val oldScale = BubblePrefs.scale(app)
            val oldOpacity = BubblePrefs.opacity(app)
            val recovered = if (recoverWords && data.legacy) PlusBackupCodec.recoveredWords(data.samples) else emptyList()
            val newWords = PlusBackupCodec.mergeVocab(oldWords, data.vocab + recovered)
            val newSamples = PlusBackupCodec.mergeSamples(oldSamples, data.samples)
            val newTones = oldTones + data.tones
            val p = data.settings?.takeIf { restoreSettings }
            val newSettings = if (p != null) settingsFrom(oldSettings, p) else oldSettings
            var wordsWritten = false
            var tonesWritten = false
            var samplesWritten = false
            var settingsWritten = false
            try {
                if (data.vocab.isNotEmpty() || recovered.isNotEmpty()) {
                    wordsWritten = true; vocabulary.save(newWords)
                }
                if (data.tones.isNotEmpty()) { tonesWritten = true; tones.save(newTones) }
                if (data.samples.isNotEmpty()) { samplesWritten = true; writeSamples(newSamples) }
                if (p != null) {
                    settingsWritten = true
                    preferences.save(newSettings)
                    if (p.has("bubbleScale")) BubblePrefs.setScale(app, p.getDouble("bubbleScale").toFloat())
                    if (p.has("bubbleOpacity")) BubblePrefs.setOpacity(app, p.getDouble("bubbleOpacity").toFloat())
                }
            } catch (e: Exception) {
                // Best-effort rollback across the independent existing stores.
                withContext(NonCancellable) {
                    if (wordsWritten) runCatching { vocabulary.save(oldWords) }
                    if (tonesWritten) runCatching { tones.save(oldTones) }
                    if (samplesWritten) runCatching { writeSamples(oldSamples) }
                    if (settingsWritten) runCatching {
                        preferences.save(oldSettings)
                        BubblePrefs.setScale(app, oldScale); BubblePrefs.setOpacity(app, oldOpacity)
                    }
                }
                throw e
            }
            Result(newWords.size, if (samplesWritten) newSamples.size else oldSamples.size, newTones.size, p != null)
        }
}
