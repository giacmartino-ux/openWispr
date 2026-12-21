package com.voicerewriter

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PlusArchiveImportTest {
    @Test fun noTraversalAndNoAutoSharing() {
        val id="1700000000000-00000000-0000-0000-0000-000000000001"
        assertTrue(PlusArchiveImport.validName("$id.json"))
        for(n in listOf("../$id.wav","folder/$id.json","$id.apk","/tmp/$id.wav")) assertFalse(PlusArchiveImport.validName(n))
        val row=JSONObject().put("id",id).put("timeMs",1700000000000L)
        for(k in listOf("category","raw","vocab","status","result","delivery","profile","rules")) row.put(k,"test")
        row.put("corrected","Testo corretto").put("learned",true).put("selected",true).put("includeAudio",true)
        row.put("reviewNote","Qui non ho fatto pause.")
        row.put("labResults",JSONObject().put("ibrida","Versione ibrida").put("online","Versione online"))
        row.put("labRatings",JSONObject().put("ibrida",8)).put("labRevision",11)
        row.put("labUsage",JSONObject().put("ibridaInput",123))
        val clean=PlusArchiveImport.sanitize(row,id)
        assertEquals("Versione ibrida",clean.getJSONObject("labResults").getString("ibrida"))
        assertEquals(8,clean.getJSONObject("labRatings").getInt("ibrida"))
        assertEquals(123,clean.getJSONObject("labUsage").getInt("ibridaInput"))
        assertEquals("Qui non ho fatto pause.",clean.getString("reviewNote"))
        assertTrue(PlusArchiveImport.sanitize(JSONObject(row.toString()).put("reviewNote",""),id).let { !it.has("reviewNote") })
        assertTrue(runCatching { PlusArchiveImport.sanitize(JSONObject(row.toString()).put("reviewNote","a".repeat(8001)),id) }.isFailure)
        assertTrue(clean.getBoolean("reviewed"))
        assertTrue(clean.getBoolean("learned"))
        assertFalse(clean.getBoolean("selected"))
        assertFalse(clean.getBoolean("includeAudio"))
        assertEquals("Testo corretto",clean.getString("corrected"))
    }
    @Test fun wavValidation() {
        val f=File.createTempFile("test-audio",".wav")
        try {
            f.outputStream().use { PlusArchive.wave(it,ShortArray(1600)) }
            assertTrue(PlusArchiveImport.validWave(f))
            f.appendBytes(byteArrayOf(1))
            assertFalse(PlusArchiveImport.validWave(f))
        } finally { f.delete() }
    }
}
