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
}
