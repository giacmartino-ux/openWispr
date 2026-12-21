package com.voicerewriter
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PlusLabTest {
    @Test fun comparison() {
        assertEquals(2 to 2,PlusLab.distance("ciao Luca.","Ciao Luca!"))
        assertEquals(1 to 2,PlusLab.distance("Ciao Luca","Ciao\nLuca"))
        assertNull(PlusLab.distance("Ciao",""))
        val row=JSONObject().put("profile","Voce locale · Polish locale").put("corrected","Ciao").put("raw","ciao")
        assertFalse(PlusLab.eligible(row))
        assertTrue(PlusLab.eligible(row.put("selected",true)))
        assertFalse(PlusLab.eligible(row.put("profile","Voce cloud · Polish locale")))
    }
    @Test fun incompleteWeekCannotBeSilentlyExported() {
        val row=JSONObject().put("profile","Voce locale · Polish locale · Medium").put("raw","Ciao.")
            .put("result","Ciao.").put("corrected","Ciao!").put("reviewed",true).put("selected",true)
            .put("labWeek",true).put("labIntent",false).put("includeAudio",false).put("labRevision",12)
        assertTrue(PlusLab.eligible(row))
        assertTrue(PlusArchive.audioAllowed(row))
        assertTrue(PlusLab.pendingComparison(row,true))
        assertTrue(PlusLab.pendingComparison(row,false))
        assertTrue(PlusArchiveImport.recoverable(row,true))
        val results=JSONObject().put("ibrida","Ciao!").put("online","Ciao!")
        row.put("labResults",results).put("labReference","Ciao!").put("labReferenceSource","audio")
        assertTrue(PlusLab.pendingComparison(row,true)) // audit missing
        row.put("labGrammarAudit",JSONObject().put("offline",org.json.JSONArray()).put("ibrida",org.json.JSONArray()).put("online",org.json.JSONArray()))
        assertFalse(PlusLab.pendingComparison(row,true))
        assertTrue(PlusLab.pendingComparison(row,false))
        assertFalse(PlusArchiveImport.recoverable(row,true))
        assertFalse(PlusLab.pendingComparison(row.put("exported",true),false))
    }
    @Test fun newQueuedIntentDoesNotRequireExistingResults() {
        val row=JSONObject().put("profile","Voce locale · Polish locale").put("raw","Ciao")
            .put("corrected","Ciao.").put("selected",true).put("labIntent",true).put("labRevision",14)
        assertTrue(PlusLab.pendingComparison(row,false))
        assertFalse(PlusLab.pendingComparison(row.put("labIntent",false),false))
    }
    @Test fun archivedProofDoesNotReenterQueue() {
        val row=JSONObject().put("id","test").put("timeMs",1L).put("selected",true)
            .put("corrected","Ciao.").put("raw","ciao").put("profile","Voce locale · Polish locale")
            .put("result","ciao").put("labResults",JSONObject().put("offline","ciao").put("ibrida","Ciao.").put("online","Ciao."))
            .put("labRatings",JSONObject().put("offline",0).put("ibrida",8).put("online",10))
        assertEquals(listOf("offline","ibrida","online"),PlusLab.ratingModes(row))
        assertTrue(PlusLab.ratingsComplete(row))
        assertFalse(PlusLab.needsRating(row))
        val notRated=JSONObject(row.toString()).apply{remove("labRatings")}
        assertTrue(PlusLab.needsRating(notRated))
        val before=PlusLab.summary(listOf(row))
        assertTrue(before.startsWith("Parità: Ibrido e Online"))
        assertTrue(PlusLab.summary(listOf(notRated)).startsWith("Parità: Ibrido e Online"))
        assertFalse(PlusLab.needsRating(notRated.put("skipVote",true)))
        val reverse=JSONObject(row.toString()).put("labRatings",JSONObject().put("offline",10).put("ibrida",1).put("online",0))
        assertTrue(PlusLab.summary(listOf(reverse)).startsWith("Parità: Ibrido e Online"))
        val pair=JSONObject(row.toString())
        pair.getJSONObject("labResults").remove("online")
        assertTrue(PlusLab.summary(listOf(row,pair)).contains("Stessi brani: 1 "))
        assertTrue(before.contains("Offline: 0,0/10"))
        assertTrue(before.contains("Online: 10,0/10"))
        val receipt=PlusLab.receipt(row)
        assertTrue(PlusArchive.exported(receipt))
        assertTrue(PlusArchive.reviewed(receipt))
        assertFalse(PlusArchive.include(receipt))
        assertFalse(PlusLab.eligible(receipt))
        assertFalse(PlusArchive.matches(receipt,PlusArchive.ExportMode.SELECTED))
        assertFalse(receipt.has("corrected"))
        assertFalse(receipt.has("raw"))
        assertEquals(before,PlusLab.summary(listOf(receipt)))
        assertFalse(PlusLab.eligible(row.put("labIntent",false)))
    }
}
