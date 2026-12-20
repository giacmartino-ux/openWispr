package com.voicerewriter

import com.voicerewriter.textproc.VocabEntry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PlusBackupCodecTest {
    @Test fun backupRoundTripAndSecretsOmitted() {
        val prefs = JSONObject().put("sttLanguage", "it").put("formattingMode", "paragraphs")
            .put("temperature", 0.2).put("paragraphMaxSentences", 2).put("spokenBreakCommands", true).put("italianPrecision", false)
            .put("sttModels", JSONObject().put("local", "parakeet-ml").put("openai", "gpt-transcribe").put("apiKey", "secret-model"))
            .put("apiKey", "secret123").put("sttKey", "secret456")
            .put("customEndpoint", "https://private.example/?key=secret789")
        val data = PlusBackupCodec.Data(
            vocab = listOf(VocabEntry("Giacomo Martino", listOf("Giaco Martino"), source = "manual",
                learnedAliases = listOf("Giaco Martino")), VocabEntry("email", expansion = "nome@example.it")),
            tones = mapOf("generic" to "Non aggiungere parole."),
            samples = listOf(CorrectionSample(42, "chat", "dittatura", "dettatura", true)),
            settings = prefs,
        )
        val encoded = PlusBackupCodec.encode(data)
        assertFalse(encoded.contains("secret123")); assertFalse(encoded.contains("secret456"))
        assertFalse(encoded.contains("secret789")); assertFalse(encoded.contains("secret-model"))
        val decoded = PlusBackupCodec.decode(encoded)
        assertEquals(data.vocab, decoded.vocab); assertEquals(data.tones, decoded.tones)
        assertEquals(data.samples, decoded.samples)
        assertEquals("it", decoded.settings!!.getString("sttLanguage"))
        assertEquals("paragraphs", decoded.settings.getString("formattingMode"))
        assertFalse(decoded.settings.has("apiKey"))
        assertEquals(2, decoded.settings.getInt("paragraphMaxSentences"))
        assertTrue(decoded.settings.getBoolean("spokenBreakCommands"))
        assertFalse(decoded.settings.getBoolean("italianPrecision"))
        assertFalse(PlusBackupSettings.restore(Settings(italianPrecision = true), decoded.settings).italianPrecision)
        assertTrue(PlusBackupSettings.restore(Settings(italianPrecision = true), JSONObject()).italianPrecision)
        assertEquals("parakeet-ml", decoded.settings.getJSONObject("sttModels").getString("local"))
    }

    @Test fun legacyShareMultipleLinesAndRecoveredWords() {
        val first = JSONObject().put("context", "chat").put("input", "La dittatura funziona.").put("output", "La dettatura funziona.")
        val second = JSONObject().put("context", "email").put("input", "Buon giorno").put("output", "Buongiorno")
        val data = PlusBackupCodec.decode(first.toString() + "\n" + second.toString())
        assertTrue(data.legacy); assertEquals(2, data.samples.size)
        val recovered = PlusBackupCodec.recoveredWords(data.samples)
        assertEquals(1, recovered.size)
        assertEquals("dettatura", recovered[0].canonical)
        assertEquals(listOf("dittatura"), recovered[0].learnedAliases)
    }

    @Test fun singleLegacyAndVocabJsonAreAccepted() {
        val single = PlusBackupCodec.decode("""{"context":"generic","input":"un nome","output":"un Nome"}""")
        assertTrue(single.legacy); assertEquals(1, single.samples.size)
        val dict = PlusBackupCodec.decode("""[{"canonical":"don Giacomo","aliases":["don Gi"]}]""")
        assertEquals("don Giacomo", dict.vocab.single().canonical)
    }

    @Test fun mergingIsIdempotentAndDoesNotLoseExistingAliases() {
        val original = listOf(VocabEntry("Giacomo", listOf("Giacomo M"), source = "manual"))
        val extra = listOf(VocabEntry("giacomo", listOf("Giacomo M", "Giacommo"), source = "learned",
            learnedAliases = listOf("Giacommo")))
        val merged = PlusBackupCodec.mergeVocab(original, extra)
        assertEquals(1, merged.size); assertEquals("Giacomo", merged.single().canonical)
        assertEquals(listOf("Giacomo M", "Giacommo"), merged.single().aliases)
        assertEquals(merged, PlusBackupCodec.mergeVocab(merged, extra))
        val s = CorrectionSample(4, "chat", "a", "b", true)
        assertEquals(1, PlusBackupCodec.mergeSamples(listOf(s), listOf(s.copy(ts = 5))).size)
    }

    @Test fun wordListAndMalformedInputs() {
        val list = PlusBackupCodec.parseWordList("Don Giacomo | don Gi, Giacomo\nLoreto\nmail | | nome@example.it")
        assertEquals(3, list.vocab.size); assertEquals(listOf("don Gi", "Giacomo"), list.vocab[0].aliases)
        assertEquals("nome@example.it", list.vocab[2].expansion)
        for (invalid in listOf("", "not json", """{"format":"openwispr-plus-personalization","version":2}""",
            """[{"canonical":42}]""", """{"context":"chat","input":"a"}""")) {
            assertTrue("Should reject: $invalid", runCatching { PlusBackupCodec.decode(invalid) }.isFailure)
        }
    }

    @Test fun fullPreferencesAndSafeEndpointsRoundTrip() {
        val prefs = JSONObject().put("bubbleEnabled", true).put("bubbleSuspendedForBanking", false)
            .put("bubbleX", 123).put("bubbleY", 456).put("bubbleScale", 0.875)
            .put("bubbleOpacity", 0.95).put("keepHistory", false).put("audioKeepDays", 30)
            .put("sttCustomEndpoint", "https://api.openai.com/v1/audio/transcriptions")
            .put("customEndpoint", "https://private.example/v1/chat/completions")
        val data = PlusBackupCodec.decode(PlusBackupCodec.encode(PlusBackupCodec.Data(settings = prefs)))
        val p = data.settings!!
        assertTrue(p.getBoolean("bubbleEnabled"))
        assertFalse(p.getBoolean("keepHistory"))
        assertEquals(123, p.getInt("bubbleX")); assertEquals(456, p.getInt("bubbleY"))
        assertEquals(30, p.getInt("audioKeepDays"))
        assertEquals(0.875, p.getDouble("bubbleScale"), 0.0001)
        assertEquals("https://api.openai.com/v1/audio/transcriptions", p.getString("sttCustomEndpoint"))
        assertEquals("https://private.example/v1/chat/completions", p.getString("customEndpoint"))
        for (unsafe in listOf("https://name:secret@example.com/v1", "https://example.com/v1?key=secret",
            "https://example.com/secret", "https://example.com/v1#secret", "file:///v1")) {
            assertNull(PlusBackupCodec.safeEndpoint(unsafe))
        }
    }

    @Test fun restoredEndpointNeverReusesKeyFromAnotherServer() {
        val profiles = mapOf("custom" to SttProfile("old", "old-stt-secret", "https://old.example/v1/audio/transcriptions"))
        val old = Settings(provider = "custom", customEndpoint = "https://old.example/v1/chat/completions",
            apiKey = "old-polish-secret", sttProvider = "custom", sttProfiles = profiles, sttLanguage = "it")
        val p = JSONObject().put("provider", "custom").put("model", "new-polish-model")
            .put("customEndpoint", "https://new.example/v1/chat/completions")
            .put("sttProvider", "custom").put("sttModel", "new-stt-model")
            .put("sttCustomEndpoint", "https://new.example/v1/audio/transcriptions")
        val new = PlusBackupSettings.restore(old, p)
        assertEquals("", new.apiKey); assertEquals("", new.sttKey)
        assertEquals("new-polish-model", new.model); assertEquals("new-stt-model", new.sttModel)
        assertEquals("https://new.example/v1/audio/transcriptions", new.sttEndpoint)
        val same = PlusBackupSettings.restore(old, JSONObject())
        assertEquals("old-polish-secret", same.apiKey); assertEquals("old-stt-secret", same.sttKey)
    }

    @Test fun unknownCredentialFieldsIgnoredOnImport() {
        val data = PlusBackupCodec.decode("""{"format":"openwispr-plus-personalization","version":1,"settings":{"apiKey":"secret","sttEndpoint":"https://bad.example","provider":"local"}}""")
        assertFalse(data.settings!!.has("apiKey"))
        assertFalse(data.settings.has("sttEndpoint"))
        assertEquals("local", data.settings.getString("provider"))
    }
}
