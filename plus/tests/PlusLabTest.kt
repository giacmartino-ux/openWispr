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
}
