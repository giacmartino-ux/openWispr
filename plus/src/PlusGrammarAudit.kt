package com.voicerewriter

import org.json.JSONArray
import org.json.JSONObject

/** Validation of the independent, model-generated grammar findings. No candidate is rewritten. */
internal object PlusGrammarAudit {
    const val VERSION=4
    fun candidates(r:JSONObject):Map<String,String> = PlusLab.ratingModes(r).associateWith { mode ->
        if(mode=="offline") r.optString("result") else r.optJSONObject("labResults")?.optString(mode).orEmpty()
    }
    fun normalize(candidate:String):String=candidate.replace('’','\'')
    fun clean(value:JSONObject,variants:Map<String,String>):JSONObject {
        require(variants.isNotEmpty())
        val result=JSONObject()
        for((mode,text) in variants) {
            val findings=value.getJSONArray(mode)
            require(findings.length()<=80)
            val actual=normalize(text)
            val unique=mutableSetOf<String>()
            val accepted=JSONArray()
            for(i in 0 until findings.length()) {
                val issue=findings.getJSONObject(i)
                val before=issue.getString("original").trim()
                val after=issue.getString("correction").trim()
                val why=issue.getString("reason").trim()
                require(before.length in 1..240 && after.length in 1..240 && why.length in 1..300)
                // Never count hallucinated excerpts or identical replacements. Do not silently
                // score invalid output as zero errors: a retry or the local audit remains possible.
                require(actual.contains(normalize(before)) && normalize(before)!=normalize(after))
                if(unique.add(normalize(before)))accepted.put(JSONObject().put("original",before).put("correction",after).put("reason",why))
            }
            // The cloud judge cannot erase a verified local finding by returning an empty array.
            for(f in ItalianGrammar.findings(text)) {
                if(accepted.length()>=80)break
                val duplicate=(0 until accepted.length()).any { i ->
                    val prior=accepted.getJSONObject(i)
                    val a=normalize(prior.getString("original"));val b=normalize(f.original)
                    val x=normalize(prior.getString("correction"));val y=normalize(f.correction)
                    (a.contains(b)||b.contains(a)) && (x.contains(y)||y.contains(x))
                }
                if(!duplicate)accepted.put(JSONObject().put("original",f.original).put("correction",f.correction).put("reason",f.reason))
            }
            result.put(mode,accepted)
        }
        return result
    }
    fun findings(r:JSONObject,mode:String):JSONArray? {
        val audit=r.optJSONObject("labGrammarAudit")?:return null
        return runCatching { clean(audit,candidates(r)).optJSONArray(mode) }.getOrNull()
    }
    fun valid(r:JSONObject):Boolean {
        val variants=candidates(r)
        val audit=r.optJSONObject("labGrammarAudit")?:return false
        return runCatching { clean(audit,variants); true }.getOrDefault(false)
    }
}
