package com.voicerewriter
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class PlusArchiveTest {
    @Test fun punctuationAndBoundaries() {
        val rules=PlusRules.parse("""{"schema":1,"version":"test","rules":[{"from":"Ti va.","to":"Ti va?"},{"from":"casa","to":"Casa"},{"from":"Casa","to":"CASA"}]}""")
        assertEquals("Ti va? casaio Casa",rules.transform("Ti va. casaio casa"))
        assertTrue(runCatching { PlusRules.parse("""{"schema":1,"version":"x","rules":[{"from":"","to":"a"}]}""") }.isFailure)
        assertTrue(runCatching { PlusRules.parse("""{"schema":2,"version":"test","rules":[]}""") }.isFailure)
    }
    @Test fun resetDoesNotTouchOtherFiles() {
        val root=java.nio.file.Files.createTempDirectory("plus-reset").toFile()
        try {
            val review=java.io.File(root,"voice-review").apply{mkdirs()}
            java.io.File(review,"test.wav").writeText("audio")
            val pending=java.io.File(root,"pending_audio").apply{mkdirs()}
            java.io.File(pending,"test.json").writeText("pending")
            val feed=java.io.File(root,"dictation_history.jsonl").apply{writeText("history")}
            val learned=java.io.File(root,"learned.json").apply{writeText("learned")}
            val model=java.io.File(root,"model.bin").apply{writeText("model")}
            PlusArchive.resetFiles(review,pending,feed)
            assertFalse(review.exists());assertFalse(pending.exists());assertFalse(feed.exists())
            assertEquals("learned",learned.readText());assertEquals("model",model.readText())
            PlusArchive.resetFiles(review,pending,feed)
        } finally {root.deleteRecursively()}
    }
    @Test fun waveHeaderAndPayload() {
        val out=ByteArrayOutputStream()
        PlusArchive.wave(out,ShortArray(5000){it.toShort()})
        val bytes=out.toByteArray()
        assertEquals(10044,bytes.size)
        assertEquals("RIFF",String(bytes,0,4))
        assertEquals("WAVE",String(bytes,8,4))
        assertEquals(1,bytes[46].toInt())
    }
}


