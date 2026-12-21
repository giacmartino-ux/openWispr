package com.voicerewriter
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
class PlusComparisonTest {
    @Test fun alignAndReconstruct() {
        val reference="Ciao Luca.\nQuesto è il testo corretto. Come stai?"
        val actual="ciao, Luca. Questo è testo corretto. Come stai!"
        val blocks=PlusComparison.passages(reference,mapOf("offline" to actual))!!
        assertEquals(reference,blocks.joinToString(""){it.reference})
        assertEquals(actual,blocks.flatMap{it.variants.getValue("offline")}.filterNot{it.missing}.joinToString(""){it.text})
        val score=PlusLab.score(actual,reference)!!
        assertEquals(score.edits,blocks.flatMap{it.variants.getValue("offline")}.count{it.change!=null})
        assertEquals(1,score.lexical)
        assertEquals(1,score.casing)
        assertEquals(1,score.breaks)
        assertEquals(2,score.punctuation)
    }
    @Test fun totalsUseMatchedRowsAndNotVotes() {
        val row=JSONObject().put("corrected","Ciao.").put("result","ciao")
            .put("labResults",JSONObject().put("ibrida","Ciao.").put("online","Ciao!"))
            .put("labRatings",JSONObject().put("offline",10).put("ibrida",0).put("online",10))
        val partial=JSONObject().put("corrected","Ciao.").put("result","Ciao.").put("labResults",JSONObject().put("ibrida","ciao"))
        val report=PlusReport.make(listOf(row,partial))
        assertEquals(1,report.count)
        assertEquals(1,report.excluded)
        assertEquals(listOf("ibrida"),report.winners)
        assertEquals(0,report.columns[1].total)
        assertEquals(2,PlusReport.make(listOf(partial),true).columns.size)
    }
    @Test fun grammarIndependentFromReferenceAndVotes() {
        val row=JSONObject().put("corrected","Spero che funziona.").put("result","Spero che funziona.")
            .put("labResults",JSONObject().put("ibrida","Spero che funzioni.").put("online","Spero che funzioni."))
            .put("labRatings",JSONObject().put("offline",10).put("ibrida",2).put("online",3))
        val r=PlusReport.make(listOf(row))
        assertEquals(listOf("offline"),r.winners)
        assertEquals(1,r.grammarCount)
        assertEquals(1,r.columns.first().grammarErrors)
        assertEquals(0,r.columns[1].grammarErrors)
        assertEquals(3,r.columns[1].grammarWords)
        row.put("id","test").put("timeMs",1L)
        val receipt=PlusLab.receipt(row)
        assertEquals(r.columns,PlusReport.make(listOf(receipt)).columns)
        val old=JSONObject(receipt.toString())
        for(m in PlusLab.modes)old.getJSONObject("labScores").getJSONObject(m).remove("grammarVersion")
        assertEquals(0,PlusReport.make(listOf(old)).grammarCount)
        assertEquals("—",PlusReport.make(listOf(old)).columns[0].grammarRate)
        row.put("labExcluded",true)
        assertEquals(0,PlusReport.make(listOf(row)).count)
        assertEquals(1,PlusReport.make(listOf(row),true).count)
    }
    @Test fun assistedReferenceDoesNotChangeCandidates() {
        val row=JSONObject().put("labRevision",12).put("profile","Voce locale · Polish locale").put("raw","Spero che funziona.")
            .put("result","Spero che funziona.").put("labReference","Spero che funzioni.")
            .put("labReferenceSource","audio").put("corrected","Spero che funzioni.")
            .put("labResults",JSONObject().put("ibrida","Spero che funzioni.").put("online","Spero che funzioni."))
        val audit=JSONObject("""{"offline":[{"original":"che funziona","correction":"che funzioni","reason":"Congiuntivo"}],"ibrida":[],"online":[]}""")
        row.put("labGrammarAudit",PlusGrammarAudit.clean(audit,PlusGrammarAudit.candidates(row)))
        assertTrue(PlusGrammarAudit.valid(row))
        assertTrue(PlusLab.eligibleDraft(row))
        assertFalse(PlusLab.draftPending(row,true))
        val before=PlusReport.make(listOf(row))
        assertEquals(4,before.grammarVersion)
        assertEquals(1,before.columns.first().grammarErrors)
        val candidates=PlusGrammarAudit.candidates(row)
        row.put("corrected","Spero che funziona.")
        val after=PlusReport.make(listOf(row))
        assertEquals(listOf("offline"),after.winners)
        assertEquals(1,after.columns.first().grammarErrors)
        assertEquals(candidates,PlusGrammarAudit.candidates(row))
        val invalid=JSONObject("""{"offline":[{"original":"testo inventato","correction":"altro","reason":"errore"}],"ibrida":[],"online":[]}""")
        assertTrue(runCatching{PlusGrammarAudit.clean(invalid,candidates)}.isFailure)
        row.put("labUsage",JSONObject().put("referenceSeconds",60).put("auditInput",1000))
        assertEquals(0.0046,PlusReport.cost(listOf(row)).assistance,0.0000001)
    }
    @Test fun emptyCloudAuditCannotHideKnownGrammarErrors() {
        val variants=mapOf("offline" to "Mannaggia me. Chat cpt. Il giro. Poveri.", "ibrida" to "Mannaggia a me. ChatGPT.")
        val cloud=JSONObject("""{"offline":[],"ibrida":[]}""")
        val merged=PlusGrammarAudit.clean(cloud,variants)
        assertEquals(3,merged.getJSONArray("offline").length())
        assertEquals(0,merged.getJSONArray("ibrida").length())
        assertEquals(3,PlusGrammarAudit.clean(merged,variants).getJSONArray("offline").length())
    }
}
