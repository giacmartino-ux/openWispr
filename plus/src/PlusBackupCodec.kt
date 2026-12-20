package com.voicerewriter

import com.voicerewriter.textproc.VocabEntry
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.net.URI

/** Portable, versioned, explicitly allowlisted data: no API keys, credential-bearing endpoints, audio or model files. */
internal object PlusBackupCodec {
    const val FORMAT = "openwispr-plus-personalization"
    const val MAX_BYTES = 16 * 1024 * 1024
    private const val MAX_WORDS = 15000
    const val MAX_SAMPLES = 500
    private const val MAX_TEXT = 65536
    private const val MAX_ALIASES = 500
    private val categories = setOf("email", "chat", "social", "notes", "generic", "code")

    data class Data(
        val vocab: List<VocabEntry> = emptyList(),
        val tones: Map<String, String> = emptyMap(),
        val samples: List<CorrectionSample> = emptyList(),
        val settings: JSONObject? = null,
        val legacy: Boolean = false,
    )

    fun encode(data: Data): String = JSONObject()
        .put("format", FORMAT).put("version", 1)
        .put("vocabulary", JSONArray(data.vocab.map { entryJson(it) }))
        .put("tones", JSONObject(data.tones))
        .put("corrections", JSONArray(data.samples.take(MAX_SAMPLES).map { it.toJson() }))
        .apply { data.settings?.let { put("settings", sanitizeSettings(it)) } }
        .toString()

    // Fixed allowlist. Even an unexpected credential field is discarded.
    private val strings = setOf("provider", "model", "voice", "sttProvider", "sttModel",
        "sttLanguage", "defaultMode", "polishLevel", "formattingMode")
    private val booleans = setOf("antiAI", "deterministicCleanup", "autoCapitalize", "vadAutoStop",
        "reviewBeforeInsert", "bubbleOnlyOnFields", "parakeetHotwordsExperimental", "spokenBreakCommands", "italianPrecision",
        "bubbleEnabled", "bubbleSuspendedForBanking", "keepHistory")
    private val numbers = setOf("temperature", "bubbleScale", "bubbleOpacity", "paragraphMaxSentences", "bubbleX", "bubbleY", "audioKeepDays")

    /**
     * Only conventional API URLs, without userinfo, query, fragments or arbitrary secret-bearing paths.
     * Blank is intentional (clear a configured endpoint); unsafe URLs are omitted.
     */
    fun safeEndpoint(value: String): String? {
        if (value.isBlank()) return ""
        if (value.length > 2048) return null
        return runCatching {
            val u = URI(value)
            val path = u.rawPath.orEmpty().trimEnd('/')
            if (u.scheme !in setOf("https", "http") || u.host.isNullOrBlank() ||
                u.rawUserInfo != null || u.rawQuery != null || u.rawFragment != null ||
                path !in setOf("", "/v1", "/openai/v1", "/v1/audio/transcriptions", "/audio/transcriptions",
                    "/openai/v1/audio/transcriptions", "/v1/chat/completions", "/chat/completions",
                    "/openai/v1/chat/completions")) null else value
        }.getOrNull()
    }

    private fun sanitizeSettings(raw: JSONObject): JSONObject = JSONObject().apply {
        for (k in strings) if (raw.has(k)) put(k, boundedString(raw, k, MAX_TEXT))
        for (k in booleans) if (raw.has(k)) {
            require(raw.opt(k) is Boolean) { "Impostazione non valida: $k" }
            put(k, raw.getBoolean(k))
        }
        for (k in numbers) if (raw.has(k)) {
            val value = raw.opt(k)
            require(value is Number && value.toDouble().isFinite()) { "Impostazione non valida: $k" }
            put(k, value.toDouble())
        }
        // Preserve the usual endpoint settings without accepting credentials embedded in a URL.
        for (k in listOf("customEndpoint", "sttCustomEndpoint")) if (raw.has(k)) {
            safeEndpoint(boundedString(raw, k, 2048))?.let { put(k, it) }
        }
        if (raw.has("sttModels")) {
            val modelMap = raw.getJSONObject("sttModels")
            val safe = JSONObject()
            for (id in listOf("local", "openai", "groq", "custom")) if (modelMap.has(id)) {
                safe.put(id, boundedString(modelMap, id, 512))
            }
            put("sttModels", safe)
        }
    }

    private fun boundedString(o: JSONObject, key: String, max: Int, fallback: String? = null): String {
        if (!o.has(key) && fallback != null) return fallback
        val s = o.opt(key)
        require(s is String && s.length <= max) { "Campo non valido: $key" }
        return s
    }

    private fun array(o: JSONObject, key: String, max: Int): JSONArray {
        val arr = if (o.has(key)) o.optJSONArray(key) else JSONArray()
        require(arr != null && arr.length() <= max) { "Elenco non valido: $key" }
        return arr
    }

    private fun aliases(o: JSONObject, key: String): List<String> {
        val a = array(o, key, MAX_ALIASES)
        return (0 until a.length()).map {
            val s = a.opt(it)
            require(s is String && s.length <= 2048) { "Alias non valido" }
            s.trim()
        }.filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }
    }

    private fun entryJson(e: VocabEntry): JSONObject = JSONObject()
        .put("canonical", e.canonical)
        .put("aliases", JSONArray(e.aliases))
        .put("source", e.source)
        .put("learnedAliases", JSONArray(e.learnedAliases))
        .apply { e.expansion?.let { put("expansion", it) } }

    private fun decodeEntries(a: JSONArray): List<VocabEntry> {
        require(a.length() <= MAX_WORDS) { "Dizionario troppo grande" }
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val word = boundedString(o, "canonical", 2048).trim()
            require(word.isNotEmpty()) { "Parola mancante" }
            val source = boundedString(o, "source", 64, "manual")
            VocabEntry(word, aliases(o, "aliases"),
                boundedString(o, "expansion", MAX_TEXT, "").ifBlank { null },
                source, aliases(o, "learnedAliases"))
        }
    }

    private fun category(value: String): String = if (value in categories) value else "generic"

    private fun decodeSample(o: JSONObject): CorrectionSample {
        val a = boundedString(o, "cleaned", MAX_TEXT)
        val b = boundedString(o, "final", MAX_TEXT)
        require(b.isNotBlank()) { "Correzione vuota" }
        return CorrectionSample(o.optLong("ts", 0), category(boundedString(o, "category", 64, "generic")),
            a, b, o.optBoolean("edited", a != b))
    }

    /** Accept our backup, original vocab.json if available, or upstream finetune.jsonl (incl. share text). */
    fun decode(raw: String): Data {
        require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "File troppo grande" }
        val text = raw.trim().removePrefix("\uFEFF").trim()
        require(text.isNotBlank()) { "File vuoto" }
        if (text.startsWith("[")) return Data(vocab = decodeEntries(JSONArray(text)))
        val objectAttempt = runCatching { JSONObject(text) }.getOrNull()
        if (objectAttempt?.has("format") == true) {
            val o = objectAttempt
            require(o.optString("format") == FORMAT && o.optInt("version", -1) == 1) {
                "Formato o versione del backup non supportati"
            }
            val entries = decodeEntries(array(o, "vocabulary", MAX_WORDS))
            val toneObject = if (o.has("tones")) o.getJSONObject("tones") else JSONObject()
            val toneMap = toneObject.keys().asSequence().filter { it in categories }
                .associateWith { boundedString(toneObject, it, MAX_TEXT) }
            val a = array(o, "corrections", MAX_SAMPLES)
            val samples = (0 until a.length()).map { decodeSample(a.getJSONObject(it)) }
            val prefs = if (o.has("settings")) sanitizeSettings(o.getJSONObject("settings")) else null
            return Data(entries, toneMap, samples, prefs)
        }
        // JSONObject may accept trailing objects; check EACH nonempty line of the legacy JSONL.
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        require(lines.isNotEmpty() && lines.size <= MAX_SAMPLES) { "Memoria stile troppo grande" }
        val base = System.currentTimeMillis()
        val samples = lines.mapIndexed { i, line ->
            val row = JSONObject(line)
            val a = boundedString(row, "input", MAX_TEXT)
            val b = boundedString(row, "output", MAX_TEXT)
            require(a.isNotBlank() && b.isNotBlank() && a != b) { "Esempio non valido, riga ${i+1}" }
            CorrectionSample(base - i, category(boundedString(row, "context", 64, "generic")), a, b, true)
        }
        return Data(samples = samples, legacy = true)
    }

    /** One canonical term per line, optionally aliases and replacement separated by |. */
    fun parseWordList(text: String): Data {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "Elenco troppo grande" }
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        require(lines.isNotEmpty() && lines.size <= MAX_WORDS) { "Elenco vuoto o troppo grande" }
        val entries = lines.map { line ->
            val p = line.split('|', limit = 3).map { it.trim() }
            require(p.first().isNotBlank() && p.first().length <= 2048) { "Nome non valido" }
            val a = p.getOrNull(1)?.split(',')?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
            require(a.size <= MAX_ALIASES && a.all { it.length <= 2048 }) { "Alias non valido" }
            val exp = p.getOrNull(2)?.ifBlank { null }
            require(exp == null || exp.length <= MAX_TEXT) { "Espansione troppo lunga" }
            VocabEntry(p.first(), a, exp, "manual", emptyList())
        }
        return Data(vocab = entries)
    }

    fun mergeVocab(current: List<VocabEntry>, incoming: List<VocabEntry>): List<VocabEntry> {
        val map = linkedMapOf<Pair<String, Boolean>, VocabEntry>()
        for (e in current + incoming) {
            val key = e.canonical.lowercase(Locale.ROOT) to e.isSnippet
            val old = map[key]
            map[key] = if (old == null) e else old.copy(
                aliases = (old.aliases + e.aliases).distinctBy { it.lowercase(Locale.ROOT) },
                learnedAliases = (old.learnedAliases + e.learnedAliases).distinctBy { it.lowercase(Locale.ROOT) },
                expansion = old.expansion ?: e.expansion,
            )
        }
        require(map.size <= MAX_WORDS) { "Il dizionario risultante è troppo grande" }
        return map.values.toList()
    }

    fun mergeSamples(current: List<CorrectionSample>, incoming: List<CorrectionSample>): List<CorrectionSample> =
        (current + incoming).distinctBy { Triple(it.category, it.cleaned, it.final) }
            .sortedByDescending { it.ts }.take(MAX_SAMPLES)

    /** Conservative reconstruction from old corrected examples, only when exactly one word changed. */
    fun recoveredWords(samples: List<CorrectionSample>): List<VocabEntry> {
        val token = Regex("[\\p{L}\\p{N}'’.@/-]+")
        val letters = Regex("[\\p{L}][\\p{L}'’-]{2,}")
        return samples.mapNotNull { s ->
            val a = token.findAll(s.cleaned).map { it.value }.toList()
            val b = token.findAll(s.final).map { it.value }.toList()
            if (!s.edited || a.size != b.size || a.isEmpty()) return@mapNotNull null
            val diff = a.indices.filter { !a[it].equals(b[it], ignoreCase = true) }
            if (diff.size != 1) return@mapNotNull null
            val i = diff.single()
            if (!letters.matches(a[i]) || !letters.matches(b[i])) return@mapNotNull null
            VocabEntry(b[i], listOf(a[i]), null, "learned", listOf(a[i]))
        }
    }
}
