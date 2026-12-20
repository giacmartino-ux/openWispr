package com.voicerewriter

import android.content.Context
import org.json.JSONObject
import java.util.regex.Pattern

internal object PlusRules {
    data class Pack(val version:String, val pairs:List<Pair<String,String>>) {
        private val matcher = if (pairs.isEmpty()) null else Pattern.compile(
            "(?<![\\p{L}\\p{N}_])(?:" + pairs.map { it.first }.sortedByDescending { it.length }
                .joinToString("|") { Pattern.quote(it) } + ")(?![\\p{L}\\p{N}_])")
        private val map = pairs.toMap()
        fun transform(input:String):String {
            val m = matcher?.matcher(input) ?: return input
            val out = StringBuilder()
            var pos=0
            while(m.find()) {
                out.append(input,pos,m.start()).append(map.getValue(m.group()))
                if(out.length > input.length + 8192) return input
                pos=m.end()
            }
            return out.append(input,pos,input.length).toString()
        }
    }
    fun parse(data:String):Pack {
        if(data.isEmpty()) return Pack("di base",emptyList())
        require(data.length <= 65536)
        val root=JSONObject(data)
        require(root.length()==3 && root.get("schema")==1)
        val version=root.get("version") as String
        require(version.matches(Regex("[A-Za-z0-9._-]{1,40}")))
        val rows=root.getJSONArray("rules")
        require(rows.length() in 1..200)
        val pairs=List(rows.length()) { i ->
            val r=rows.getJSONObject(i)
            val a=r.get("from") as String
            val b=r.get("to") as String
            require(r.length()==2 && a.isNotBlank() && b.isNotEmpty() && a.length<=180 && b.length<=200)
            require((a+b).none { it.isISOControl() && it!='\n' } && a!=b)
            a to b
        }
        require(pairs.distinctBy { it.first }.size==pairs.size)
        return Pack(version,pairs)
    }
    private fun prefs(c:Context)=c.getSharedPreferences("plus_rules_v1",0)
    @Volatile private var cached:Pair<String,Pack>?=null
    fun current(c:Context):Pack {
        val raw=prefs(c).getString("active","").orEmpty()
        return cached?.takeIf { it.first==raw }?.second ?: runCatching { parse(raw) }.getOrElse { parse("") }.also { cached=raw to it }
    }
    fun hasPrevious(c:Context)=prefs(c).contains("previous")
    fun install(c:Context,raw:String) {
        parse(raw)
        val p=prefs(c)
        val old=p.getString("active","").orEmpty()
        require(old!=raw)
        check(p.edit().putString("previous",old).putString("active",raw).commit())
    }
    fun rollback(c:Context)=install(c,checkNotNull(prefs(c).getString("previous",null)))
}
