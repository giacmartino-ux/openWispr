package com.voicerewriter

import org.json.JSONObject

/** The active upstream fields remain intact; Plus remembers a different profile for every engine. */
data class SttProfile(val model: String = "", val key: String = "", val endpoint: String = "")

object SttProfiles {
    private val ids = setOf("local", "openai", "groq", "custom")

    fun isKnown(provider: String): Boolean = provider in ids

    private fun isOfflineModel(model: String): Boolean =
        ParakeetModelManager.forId(model) != null || WhisperModelManager.MODELS.any { it.id == model } ||
            model.startsWith("parakeet", ignoreCase = true)

    fun normalize(provider: String, p: SttProfile, language: String): SttProfile {
        val model = p.model.trim()
        if (provider == "local") return SttProfile(OnDeviceStt.resolveModel(model, language))
        val fallback = Defaults.STT_PROVIDERS[provider]?.defaultModel.orEmpty()
        val invalid = isOfflineModel(model) ||
            (provider == "openai" && model.startsWith("whisper-large-v3")) ||
            (provider == "groq" && model.startsWith("gpt-"))
        val chosen = if (model.isEmpty() || invalid) fallback else model
        return SttProfile(chosen, p.key.trim(), if (provider == "custom") p.endpoint.trim() else "")
    }

    fun select(profiles: Map<String, SttProfile>, provider: String, language: String): SttProfile =
        normalize(provider, profiles[provider] ?: SttProfile(), language)

    fun remember(profiles: Map<String, SttProfile>, provider: String, p: SttProfile, language: String): Map<String, SttProfile> =
        if (isKnown(provider)) profiles + (provider to normalize(provider, p, language)) else profiles

    /**
     * Revision 1/2 only saved the active engine fields. Migrate ONLY to that provider.
     * Never assume a legacy key belongs to a different cloud service.
     */
    fun load(json: String?, active: String, legacy: SttProfile, language: String): Map<String, SttProfile> {
        val parsed = runCatching {
            val o = JSONObject(json.orEmpty())
            ids.mapNotNull { id ->
                val row = o.optJSONObject(id) ?: return@mapNotNull null
                id to normalize(id, SttProfile(row.optString("model"), row.optString("key"), row.optString("endpoint")), language)
            }.toMap()
        }.getOrDefault(emptyMap())
        return if (active in parsed) parsed else remember(parsed, active, legacy, language)
    }

    fun encode(profiles: Map<String, SttProfile>): String = JSONObject().apply {
        for ((id, p) in profiles) if (isKnown(id)) put(id, JSONObject()
            .put("model", p.model).put("key", p.key).put("endpoint", p.endpoint))
    }.toString()

    /** Portable model choices only. Never copy a key or endpoint into an export. */
    fun safeModels(profiles: Map<String, SttProfile>): JSONObject = JSONObject().apply {
        for ((id, p) in profiles) if (isKnown(id)) put(id, p.model)
    }

    fun restoreModels(profiles: Map<String, SttProfile>, models: JSONObject?, language: String): Map<String, SttProfile> {
        var result = profiles
        if (models != null) for (id in ids) if (models.has(id)) {
            val old = select(result, id, language)
            result = remember(result, id, old.copy(model = models.getString(id)), language)
        }
        return result
    }
}
