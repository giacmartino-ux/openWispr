package com.voicerewriter

import org.json.JSONObject
import java.util.Locale

internal object PlusReport {
    data class Column(val mode:String,val total:Int,val lexical:Int,val punctuation:Int,val casing:Int,val breaks:Int,val vote:String,val grammarErrors:Int,val grammarWords:Int) {
        val grammarRate get()=if(grammarWords>0) String.format(Locale.ITALY,"%.2f",100.0*grammarErrors/grammarWords) else "—"
    }
    data class Report(val modes:List<String>,val columns:List<Column>,val count:Int,val words:Int,val excluded:Int,val voted:Int,val grammarCount:Int,val voluntaryExcluded:Int,val grammarVersion:Int=0) {
        val winners get()=columns.filter{it.total==columns.minOfOrNull{c->c.total}}.map{it.mode}
    }
    fun label(mode:String)=when(mode){"offline"->"Offline";"ibrida"->"Ibrido";else->"Online"}
    fun make(rows:List<JSONObject>,single:Boolean=false):Report {
        val scored=rows.filter{single || !it.optBoolean("labExcluded")}.map{it to PlusLab.metrics(it)}
        val triples=scored.filter{(_,v)->PlusLab.modes.all{v.has(it)}}
        val modes=if(single)PlusLab.modes.filter{m->scored.any{it.second.has(m)}} else if(triples.isNotEmpty())PlusLab.modes else PlusLab.modes.take(2)
        val sample=if(modes.isEmpty())emptyList() else scored.filter{(_,v)->modes.all{v.has(it)}}
        // Judge grammar against the text itself, never against the reference.
        fun grammarRows(version:Int)=sample.filter{(_,v)->modes.all{m->
            val g=v.getJSONObject(m)
            g.optInt("grammarVersion")==version && g.has("grammarErrors") && g.optInt("grammarWords")>0
        }}
        val grammarVersion=listOf(4,3,2,1).firstOrNull{grammarRows(it).isNotEmpty()}?:0
        val grammarSample=if(grammarVersion==0)emptyList() else grammarRows(grammarVersion)
        val voted=sample.mapNotNull{it.first.optJSONObject("labRatings")}.filter{r->modes.all{r.optInt(it,-1) in 0..10}}
        fun sum(m:String,k:String)=sample.sumOf{it.second.getJSONObject(m).optInt(k)}
        val cols=if(sample.isEmpty())emptyList() else modes.map { m ->
            Column(m,sum(m,"edits"),sum(m,"lexical"),sum(m,"punctuation"),sum(m,"casing"),sum(m,"breaks"),
                if(voted.isEmpty())"—" else String.format(Locale.ITALY,"%.1f",voted.map{it.getInt(m)}.average()),
                grammarSample.sumOf{it.second.getJSONObject(m).getInt("grammarErrors")},
                grammarSample.sumOf{it.second.getJSONObject(m).getInt("grammarWords")})
        }
        return Report(modes,cols,sample.size,if(sample.isEmpty())0 else sum(modes.first(),"words"),
            scored.count{it.second.length()>0 || it.first.has("labResults")}-sample.size,voted.size,grammarSample.size,rows.count{it.optBoolean("labExcluded")},grammarVersion)
    }
    data class Cost(val hybrid:Double,val online:Double,val assistance:Double=0.0) {val total get()=hybrid+online+assistance}
    fun cost(rows:List<JSONObject>):Cost {
        var h=0.0;var o=0.0;var a=0.0
        rows.forEach { r ->
            val u=r.optJSONObject("labUsage")?:return@forEach
            h+=u.optInt("ibridaInput")*0.0000001+u.optInt("ibridaOutput")*0.0000005
            o+=u.optInt("onlineInput")*0.0000001+u.optInt("onlineOutput")*0.0000005
            for(k in listOf("reference","audit"))a+=u.optInt(k+"Input")*0.0000001+u.optInt(k+"Output")*0.0000005
            a+=u.optDouble("referenceSeconds",0.0)*0.0045/60
            if(u.has("seconds"))o+=maxOf(10.0,u.optDouble("seconds",0.0))*0.04/3600
        }
        return Cost(h,o,a)
    }
    fun cents(usd:Double)=String.format(Locale.ITALY,"%.3f",usd*100)
}
