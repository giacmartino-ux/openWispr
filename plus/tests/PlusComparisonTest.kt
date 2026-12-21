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
}
