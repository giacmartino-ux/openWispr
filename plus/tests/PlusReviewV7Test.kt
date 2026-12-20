package com.voicerewriter

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import com.voicerewriter.textproc.VocabEntry

class PlusReviewV7Test {
    @Test fun exportFiltersArePerEntry() {
        val old=JSONObject().put("corrected","Testo corretto")
        val selected=JSONObject().put("reviewed",true).put("selected",true).put("includeAudio",true)
        val pending=JSONObject()
        assertTrue(PlusArchive.matches(old,PlusArchive.ExportMode.REVIEWED))
        assertFalse(PlusArchive.matches(old,PlusArchive.ExportMode.SELECTED))
        assertFalse(PlusArchive.audioAllowed(old))
        assertTrue(PlusArchive.matches(selected,PlusArchive.ExportMode.SELECTED))
        assertTrue(PlusArchive.audioAllowed(selected))
        assertFalse(PlusArchive.matches(pending,PlusArchive.ExportMode.REVIEWED))
        assertTrue(PlusArchive.matches(pending,PlusArchive.ExportMode.ALL))
    }
    @Test fun protectedVocabularyAndNoFuzzyInItalian() {
        val vocab=listOf(
            VocabEntry("Mandorlo",listOf("mandi"),learnedAliases=listOf("mandi")),
            VocabEntry("robertino",listOf("Roberto"),learnedAliases=listOf("Roberto")),
            VocabEntry("Torino"),
            VocabEntry("Marcella",listOf("Marchela")),
            VocabEntry("sigla prova",expansion="Test esteso")
        )
        assertEquals("Che mandi qualcuno. Roberto arriva.",PlusVocab.correct("Che mandi qualcuno. Roberto arriva.",vocab,false,true))
        assertEquals("Torino. Marcella. Test esteso.",PlusVocab.correct("voltaggio. Marchela. sigla prova.",vocab,false,true))
        assertEquals("Marchella.",PlusVocab.correct("Marchella.",vocab,false,true))
    }
}
