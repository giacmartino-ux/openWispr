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


