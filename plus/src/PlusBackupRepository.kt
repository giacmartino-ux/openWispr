package com.voicerewriter

import android.content.Context
import android.content.Intent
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
            .put("italianPrecision", s.italianPrecision)
            .put("vadAutoStop", s.vadAutoStop).put("reviewBeforeInsert", s.reviewBeforeInsert)
            .put("bubbleOnlyOnFields", s.bubbleOnlyOnFields)
            .put("parakeetHotwordsExperimental", s.parakeetHotwordsExperimental)
            .put("bubbleScale", BubblePrefs.scale(app).toDouble())
            .put("bubbleOpacity", BubblePrefs.opacity(app).toDouble())
            .put("bubbleEnabled", BubblePrefs.enabled(app))
            .put("bubbleSuspendedForBanking", BubblePrefs.suspendedForBanking(app))
            .put("bubbleX", BubblePrefs.x(app)).put("bubbleY", BubblePrefs.y(app))
            .put("keepHistory", DictationHistory.keepHistory(app))
            .put("audioKeepDays", PendingAudio.keepDays(app))
        PlusBackupCodec.safeEndpoint(s.customEndpoint)?.let { p.put("customEndpoint", it) }
        PlusBackupCodec.safeEndpoint(SttProfiles.select(s.sttProfiles, "custom", s.sttLanguage).endpoint)
            ?.let { p.put("sttCustomEndpoint", it) }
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

    /** Merge by canonical term and exact example; validate before any write, preserve existing data. */
    suspend fun restore(data: PlusBackupCodec.Data, restoreSettings: Boolean, recoverWords: Boolean): Result =
        withContext(Dispatchers.IO) {
            val oldWords = vocabulary.get()
            val oldTones = tones.overrides()
            val oldSamples = CorrectionCorpus.all(app)
            val oldSettings = preferences.get()
            val oldScale = BubblePrefs.scale(app)
            val oldOpacity = BubblePrefs.opacity(app)
            val oldX = BubblePrefs.x(app); val oldY = BubblePrefs.y(app)
            val oldEnabled = BubblePrefs.enabled(app)
            val oldSuspended = BubblePrefs.suspendedForBanking(app)
            val oldHistory = DictationHistory.keepHistory(app)
            val oldAudioDays = PendingAudio.keepDays(app)
            val recovered = if (recoverWords && data.legacy) PlusBackupCodec.recoveredWords(data.samples) else emptyList()
            val newWords = PlusBackupCodec.mergeVocab(oldWords, data.vocab + recovered)
            val newSamples = PlusBackupCodec.mergeSamples(oldSamples, data.samples)
            val newTones = oldTones + data.tones
            val p = data.settings?.takeIf { restoreSettings }
            val newSettings = if (p != null) PlusBackupSettings.restore(oldSettings, p) else oldSettings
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
                    if (p.has("bubbleX") && p.has("bubbleY")) BubblePrefs.setPosition(app, p.getInt("bubbleX"), p.getInt("bubbleY"))
                    if (p.has("bubbleEnabled")) BubblePrefs.setEnabled(app, p.getBoolean("bubbleEnabled"))
                    if (p.has("bubbleSuspendedForBanking")) BubblePrefs.setSuspendedForBanking(app, p.getBoolean("bubbleSuspendedForBanking"))
                    if (BubblePrefs.suspendedForBanking(app)) BubblePrefs.setEnabled(app, false)
                    if (p.has("keepHistory")) DictationHistory.setKeepHistory(app, p.getBoolean("keepHistory"))
                    if (p.has("audioKeepDays")) {
                        val days = p.getInt("audioKeepDays")
                        if (days in setOf(0, 7, 30, 90)) PendingAudio.setKeepDays(app, days, pruneNow = false)
                    }
                }
                if (!DictationHistory.keepHistory(app)) PlusArchive.clear(app)
            } catch (e: Exception) {
                // Best-effort rollback across the independent existing stores.
                withContext(NonCancellable) {
                    if (wordsWritten) runCatching { vocabulary.save(oldWords) }
                    if (tonesWritten) runCatching { tones.save(oldTones) }
                    if (samplesWritten) runCatching { writeSamples(oldSamples) }
                    if (settingsWritten) runCatching {
                        preferences.save(oldSettings)
                        BubblePrefs.setScale(app, oldScale); BubblePrefs.setOpacity(app, oldOpacity)
                        BubblePrefs.setPosition(app, oldX, oldY)
                        BubblePrefs.setEnabled(app, oldEnabled); BubblePrefs.setSuspendedForBanking(app, oldSuspended)
                        DictationHistory.setKeepHistory(app, oldHistory)
                        PendingAudio.setKeepDays(app, oldAudioDays, pruneNow = false)
                    }
                }
                throw e
            }
            if (p != null && (p.has("bubbleX") || p.has("bubbleEnabled") || p.has("bubbleSuspendedForBanking"))) {
                withContext(Dispatchers.Main) { app.stopService(Intent(app, BubbleService::class.java)) }
            }
            Result(newWords.size, if (samplesWritten) newSamples.size else oldSamples.size, newTones.size, p != null)
        }
}
