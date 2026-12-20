package com.voicerewriter

import org.junit.Assert.*
import org.junit.Test

class ItalianProfileTest {
    private val profile = Settings(sttLanguage = "it", formattingMode = FormattingMode.PARAGRAPHS,
        paragraphMaxSentences = 2, polishLevel = PolishLevel.FULL)
    @Test fun controlsAndPrompt() {
        assertTrue(profile.useItalianPrecision(false))
        assertFalse(profile.useItalianPrecision(true))
        assertFalse(profile.copy(sttLanguage = "fr").useItalianPrecision(false))
        assertFalse(profile.copy(italianPrecision = false).useItalianPrecision(false))
        assertFalse(profile.copy(formattingMode = FormattingMode.ORIGINAL).useItalianPrecision(false))
        val prompt = profile.italianPrompt("Prova di tono", "Prova di esempio")
        assertTrue(prompt.startsWith(ItalianPunctuation.PROMPT))
        assertTrue(prompt.contains("Prova di tono"))
        assertTrue(prompt.contains("Prova di esempio"))
    }
    @Test fun repairBeforeParagraphGrouping() {
        val raw = "Pensavo. Di avere tempo. Vado. Come stai."
        assertEquals("Pensavo di avere tempo. Vado.\nCome stai?", profile.plusFormat(raw, false, false))
        assertEquals(raw, profile.plusFormat(raw, true, false))
        assertEquals(raw, profile.copy(formattingMode = FormattingMode.ORIGINAL).plusFormat(raw, false, false))
        assertEquals("Pensavo. Di avere tempo.\nVado. Come stai.", profile.copy(italianPrecision = false).plusFormat(raw, false, false))
    }
    @Test fun keepRealRepetitions() {
        val raw = "Voglio sapere dove vai. Voglio sapere dove vai. Non ora."
        assertEquals(raw, RewriteEngine.cleanOutput(raw, true))
        assertFalse(ItalianPunctuation.faithful(raw, "Voglio sapere dove vai."))
    }
    @Test fun commandPriority() {
        val edited = PlusFormatter.spokenBreaks("Mi senti punto interrogativo vai a capo. ciao punto esclamativo.", true, false)
        assertEquals("Mi senti?\nCiao!", profile.plusFormat(edited, false, true))
    }
}
