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
    @Test fun archivedProofDoesNotReenterQueue() {
        val row=JSONObject().put("id","test").put("timeMs",1L).put("selected",true)
            .put("corrected","Ciao.").put("raw","ciao").put("profile","Voce locale · Polish locale")
            .put("labResults",JSONObject().put("offline","ciao").put("ibrida","Ciao.").put("online","Ciao."))
        val before=PlusLab.summary(listOf(row))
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
