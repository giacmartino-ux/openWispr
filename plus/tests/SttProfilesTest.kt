package com.voicerewriter

import org.junit.Assert.*
import org.junit.Test

class SttProfilesTest {
    @Test fun independentModelsAndKeys() {
        var map = SttProfiles.remember(emptyMap(), "local", SttProfile("parakeet-ml", "should-not-save"), "it")
        map = SttProfiles.remember(map, "openai", SttProfile("gpt-transcribe", "sk-fake-openai"), "it")
        map = SttProfiles.remember(map, "groq", SttProfile("whisper-large-v3-turbo", "gsk-fake-groq"), "it")
        map = SttProfiles.remember(map, "custom", SttProfile("self-hosted", "private", "https://example.invalid/transcribe"), "it")
        val restored = SttProfiles.load(SttProfiles.encode(map), "local", SttProfile(), "it")
        assertEquals("parakeet-ml", SttProfiles.select(restored, "local", "it").model)
        assertEquals("", SttProfiles.select(restored, "local", "it").key)
        assertEquals("gpt-transcribe", SttProfiles.select(restored, "openai", "it").model)
        assertEquals("sk-fake-openai", SttProfiles.select(restored, "openai", "it").key)
        assertEquals("gsk-fake-groq", SttProfiles.select(restored, "groq", "it").key)
        assertEquals("https://example.invalid/transcribe", SttProfiles.select(restored, "custom", "it").endpoint)
    }

    @Test fun migrationFixesOfflineModelInCloud() {
        val migrated = SttProfiles.load(null, "openai", SttProfile("parakeet-ml", "sk-fake"), "it")
        assertEquals("gpt-transcribe", SttProfiles.select(migrated, "openai", "it").model)
        assertEquals("sk-fake", SttProfiles.select(migrated, "openai", "it").key)
        assertEquals("", SttProfiles.select(migrated, "groq", "it").key)
        assertEquals("parakeet-ml", SttProfiles.select(migrated, "local", "it").model)
        assertEquals("", SttProfiles.normalize("custom", SttProfile("parakeet-ml", "custom-key"), "it").model)
    }

    @Test fun legacyLocalDoesNotLeakKeyToCloud() {
        val map = SttProfiles.load(null, "local", SttProfile("parakeet-ml", "old-key", "https://example.invalid"), "it")
        assertEquals("", SttProfiles.select(map, "local", "it").key)
        assertEquals("", SttProfiles.select(map, "openai", "it").key)
        assertEquals("", SttProfiles.select(map, "custom", "it").key)
    }

    @Test fun backupModelChoicesNeverIncludeKeysAndPreserveLocalKeysOnRestore() {
        var map = SttProfiles.remember(emptyMap(), "openai", SttProfile("gpt-transcribe", "secret-openai"), "it")
        map = SttProfiles.remember(map, "custom", SttProfile("self-hosted", "secret-custom", "https://private.invalid"), "it")
        val models = SttProfiles.safeModels(map)
        assertFalse(models.toString().contains("secret")); assertFalse(models.toString().contains("private.invalid"))
        models.put("openai", "other-model")
        val restored = SttProfiles.restoreModels(map, models, "it")
        assertEquals("other-model", SttProfiles.select(restored, "openai", "it").model)
        assertEquals("secret-openai", SttProfiles.select(restored, "openai", "it").key)
        assertEquals("https://private.invalid", SttProfiles.select(restored, "custom", "it").endpoint)
    }
}
