package com.voicerewriter

import org.json.JSONObject
import java.util.Locale

internal object PlusReport {
    data class Column(val mode:String,val total:Int,val lexical:Int,val punctuation:Int,val casing:Int,val breaks:Int,val vote:String)
    data class Report(val modes:List<String>,val columns:List<Column>,val count:Int,val words:Int,val excluded:Int,val voted:Int) {
        val winners get()=columns.filter{it.total==columns.minOfOrNull{c->c.total}}.map{it.mode}
    }
    fun label(mode:String)=when(mode){"offline"->"Offline";"ibrida"->"Ibrido";else->"Online"}
    fun make(rows:List<JSONObject>,single:Boolean=false):Report {
        val scored=rows.map{it to PlusLab.metrics(it)}
        val triples=scored.filter{(_,v)->PlusLab.modes.all{v.has(it)}}
        val modes=if(single)PlusLab.modes.filter{m->scored.any{it.second.has(m)}} else if(triples.isNotEmpty())PlusLab.modes else PlusLab.modes.take(2)
        val sample=if(modes.isEmpty())emptyList() else scored.filter{(_,v)->modes.all{v.has(it)}}
        val voted=sample.mapNotNull{it.first.optJSONObject("labRatings")}.filter{r->modes.all{r.optInt(it,-1) in 0..10}}
        fun sum(m:String,k:String)=sample.sumOf{it.second.getJSONObject(m).optInt(k)}
        val cols=if(sample.isEmpty())emptyList() else modes.map { m ->
            Column(m,sum(m,"edits"),sum(m,"lexical"),sum(m,"punctuation"),sum(m,"casing"),sum(m,"breaks"),
                if(voted.isEmpty())"—" else String.format(Locale.ITALY,"%.1f",voted.map{it.getInt(m)}.average()))
        }
        return Report(modes,cols,sample.size,if(sample.isEmpty())0 else sum(modes.first(),"words"),
            scored.count{it.second.length()>0 || it.first.has("labResults")}-sample.size,voted.size)
    }
    data class Cost(val hybrid:Double,val online:Double) {val total get()=hybrid+online}
    fun cost(rows:List<JSONObject>):Cost {
        var h=0.0;var o=0.0
        rows.forEach { r ->
            val u=r.optJSONObject("labUsage")?:return@forEach
            h+=u.optInt("ibridaInput")*0.0000001+u.optInt("ibridaOutput")*0.0000005
            o+=u.optInt("onlineInput")*0.0000001+u.optInt("onlineOutput")*0.0000005
            if(u.has("seconds"))o+=maxOf(10.0,u.optDouble("seconds",0.0))*0.04/3600
        }
        return Cost(h,o)
    }
    fun cents(usd:Double)=String.format(Locale.ITALY,"%.3f",usd*100)
}
