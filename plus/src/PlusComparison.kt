package com.voicerewriter

/** Shared alignment for the numerical report and the highlighted side-by-side view. */
internal object PlusComparison {
    private val pattern=Regex("""[\p{L}\p{M}\p{N}]+(?:['’][\p{L}\p{M}\p{N}]+)*|\n|[^\s]""")
    data class Token(val value:String,val text:String)
    data class Edit(val actual:Int?,val reference:Int?,val type:Int?)
    data class Alignment(val actual:List<Token>,val reference:List<Token>,val edits:List<Edit>)
    data class Part(val text:String,val change:Int?=null,val missing:Boolean=false)
    data class Passage(val reference:String,val variants:Map<String,List<Part>>)
    fun tokenize(s:String):List<Token> {
        val out=mutableListOf<Token>()
        var end=0
        for(m in pattern.findAll(s)) {
            val value=if(m.value=="\n") "↑" else m.value.replace('’','\'')
            out.add(Token(value,s.substring(end,m.range.last+1)))
            end=m.range.last+1
        }
        if(out.isNotEmpty() && end<s.length) out[out.lastIndex]=out.last().copy(text=out.last().text+s.substring(end))
        return out
    }
    fun kind(t:String)=when {
        t=="↑" -> 3
        t.first().isLetterOrDigit() -> 0
        else -> 1
    }
    fun align(actual:String,reference:String):Alignment? {
        val x=tokenize(actual);val y=tokenize(reference)
        if(x.size.toLong()*y.size>4000000L || x.size+y.size>100000)return null
        val row=IntArray(y.size+1){it}
        val paths=Array(x.size){ByteArray(y.size+1)}
        for(i in x.indices) {
            var diagonal=row[0];row[0]=i+1
            paths[i][0]=1
            for(j in y.indices) {
                val old=row[j+1]
                val u=x[i].value;val v=y[j].value
                val sub=diagonal+if(u==v) 0 else if(kind(u)==kind(v)) 1 else 3
                val best=minOf(old+1,row[j]+1,sub)
                row[j+1]=best
                paths[i][j+1]=when(best){sub -> 0;old+1 -> 1;else -> 2}
                diagonal=old
            }
        }
        val edits=mutableListOf<Edit>()
        var i=x.size;var j=y.size
        while(i>0 || j>0) {
            val op=if(i==0) 2 else paths[i-1][j].toInt()
            val ai=if(op!=2) --i else null
            val ri=if(op!=1) --j else null
            val u=ai?.let{x[it].value}.orEmpty()
            val v=ri?.let{y[it].value}.orEmpty()
            val type=if(u==v)null else if(u.isNotEmpty() && v.isNotEmpty() && u.equals(v,true)) 2 else kind(u.ifEmpty{v})
            edits.add(Edit(ai,ri,type))
        }
        return Alignment(x,y,edits.asReversed())
    }
    fun passages(reference:String,variants:Map<String,String>):List<Passage>? {
        val ref=tokenize(reference)
        if(ref.isEmpty())return null
        val group=IntArray(ref.size)
        var g=0;var n=0
        for(i in ref.indices) {
            group[i]=g;n++
            if(i<ref.lastIndex && (n>=30 || (n>=8 && ref[i].value in listOf(".","!","?","↑")))) {g++;n=0}
        }
        val parts=Array(g+1){linkedMapOf<String,MutableList<Part>>()}
        for((mode,actual) in variants) {
            val a=align(actual,reference)?:return null
            var next=0
            for(e in a.edits) {
                val index=e.reference ?: next.coerceAtMost(ref.lastIndex)
                val p=parts[group[index]].getOrPut(mode){mutableListOf()}
                if(e.actual!=null) p.add(Part(a.actual[e.actual].text,e.type))
                else if(e.reference!=null) p.add(Part(ref[e.reference].text,e.type,true))
                if(e.reference!=null)next=e.reference+1
            }
        }
        return parts.indices.map { index ->
            Passage(ref.indices.filter{group[it]==index}.joinToString(""){ref[it].text},parts[index])
        }
    }
}
