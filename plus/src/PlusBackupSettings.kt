package com.voicerewriter

import org.json.JSONObject

/** Pure mapping from validated backup preferences, independent of Android storage. */
internal object PlusBackupSettings {
    fun restore(s: Settings, p: JSONObject): Settings {
        // A restored provider/endpoint must never inherit a credential intended for another server.
        val requested = p.optString("provider", s.provider)
        val provider = requested.takeIf { it in Defaults.PROVIDERS } ?: s.provider
        val polishEndpoint = p.optString("customEndpoint", s.customEndpoint)
        val polishKey = if (provider == s.provider && (provider != "custom" || polishEndpoint == s.customEndpoint)) s.apiKey else ""
        val language = if (p.has("sttLanguage")) DictationLanguage.normalize(p.getString("sttLanguage")) else s.sttLanguage
        var profiles = SttProfiles.restoreModels(s.sttProfiles, p.optJSONObject("sttModels"), language)
        val desiredStt = p.optString("sttProvider", s.sttProvider)
        // Old revision 2 backups had only the active model; merge that too.
        if (SttProfiles.isKnown(desiredStt) && p.has("sttModel")) {
            val old = SttProfiles.select(profiles, desiredStt, language)
            profiles = SttProfiles.remember(profiles, desiredStt, old.copy(model = p.getString("sttModel")), language)
        }
        if (p.has("sttCustomEndpoint")) {
            val old = SttProfiles.select(profiles, "custom", language)
            val endpoint = p.getString("sttCustomEndpoint")
            profiles = SttProfiles.remember(profiles, "custom", old.copy(
                endpoint = endpoint, key = if (endpoint == old.endpoint) old.key else ""), language)
        }
        val stt = desiredStt.takeIf { SttProfiles.isKnown(it) } ?: s.sttProvider
        val active = SttProfiles.select(profiles, stt, language)
        return s.copy(
            provider = provider, customEndpoint = polishEndpoint, apiKey = polishKey,
            model = if (provider == requested) p.optString("model", s.model) else s.model,
            voice = p.optString("voice", s.voice),
            antiAI = p.optBoolean("antiAI", s.antiAI),
            temperature = p.optDouble("temperature", s.temperature).coerceIn(0.0, 1.0),
            sttProvider = stt,
            sttModel = active.model, sttKey = active.key, sttEndpoint = active.endpoint,
            sttProfiles = profiles, sttLanguage = language,
            paragraphMaxSentences = p.optInt("paragraphMaxSentences", s.paragraphMaxSentences).coerceIn(2, 4),
            italianPrecision = p.optBoolean("italianPrecision", s.italianPrecision),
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

}
