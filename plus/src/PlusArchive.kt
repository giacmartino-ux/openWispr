package com.voicerewriter

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONObject
import java.io.*
import java.nio.*
import java.util.zip.*
import java.util.concurrent.Executors
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateOf

internal object PlusArchive {
    val refresh=mutableStateOf(0)
    val warning=mutableStateOf("")
    private val worker=Executors.newSingleThreadExecutor()
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private fun dir(c:Context)=File(c.noBackupFilesDir,"voice-review")
    private fun settings(c:Context)=c.getSharedPreferences("diagnostic_capture",0)
    fun weekEnd(c:Context)=settings(c).getLong("labUntil",0)
    fun week(c:Context)=DictationHistory.keepHistory(c) && weekEnd(c)>System.currentTimeMillis()
    fun setWeek(c:Context,on:Boolean) {
        settings(c).edit().putLong("labUntil",if(on) System.currentTimeMillis()+604800000L else 0L).apply()
        refresh.value++
    }
    fun mode(c:Context)=if(week(c)) 2 else if(DictationHistory.keepHistory(c)) settings(c).getInt("mode",0) else 0
    fun configure(c:Context,value:Int) {
        settings(c).edit().putInt("mode",value).remove("labUntil").apply()
        warning.value=""
        refresh.value++
    }
    fun submit(block:()->Unit) {
        worker.execute {
            val ok=runCatching(block).isSuccess
            main.post {
                if(!ok) warning.value="Operazione non riuscita. Controlla lo spazio o il file selezionato."
                refresh.value++
            }
        }
    }
    internal fun resetFiles(review:File,pending:File,feed:File) {
        check(review.deleteRecursively())
        check(pending.deleteRecursively())
        check(!feed.exists() || feed.delete())
    }
    /** One-time fresh start requested for Plus 9. Never touches settings, models or learned corrections. */
    @Synchronized fun resetOnce(c:Context) {
        if(settings(c).getBoolean("freshLab9",false)) return
        resetFiles(dir(c),File(c.filesDir,"pending_audio"),File(c.filesDir,"dictation_history.jsonl"))
        val hist=c.getSharedPreferences("dictation_history",0)
        check(hist.edit().clear().putBoolean("keep",true).commit())
        last=null
        check(settings(c).edit().putLong("labUntil",System.currentTimeMillis()+604800000L).putBoolean("freshLab9",true).commit())
    }
    fun clear(c:Context) {
        configure(c,0)
        val app=c.applicationContext
        submit { check(dir(app).deleteRecursively()) }
    }
    fun ids(c:Context)=dir(c).listFiles().orEmpty().filter { it.extension=="json" }.map { it.nameWithoutExtension }.sortedDescending()
    fun audio(c:Context,id:String)=File(dir(c),"$id.wav")
    fun read(c:Context,id:String)=JSONObject(File(dir(c),"$id.json").readText())
    fun delete(c:Context,id:String) {
        for(f in listOf(audio(c,id),File(dir(c),"$id.json"))) check(!f.exists() || f.delete())
    }
    fun write(c:Context,id:String,obj:JSONObject) {
        val file=AtomicFile(File(dir(c),"$id.json"))
        val stream=file.startWrite()
        try {
            stream.write(obj.toString().toByteArray())
            file.finishWrite(stream)
        } catch(e:Exception) { file.failWrite(stream); throw e }
    }
    fun wave(out:OutputStream,pcm:ShortArray) {
        val size=pcm.size*2
        val b=ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36+size).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(size)
        for(s in pcm) {
            if(!b.hasRemaining()) { out.write(b.array()); b.clear() }
            b.putShort(s)
        }
        out.write(b.array(),0,b.position())
    }
    private var last:Pair<String,String>?=null
    fun save(c:Context,s:PlusDiagnostics.Sample,pcm:ShortArray?,category:String) {
        val app=c.applicationContext
        val id=System.currentTimeMillis().toString()+"-"+java.util.UUID.randomUUID()
        last=if(s.delivery==PlusDiagnostics.PENDING) id to s.result else null
        val obj=JSONObject().put("id",id).put("timeMs",System.currentTimeMillis()).put("category",category)
            .put("raw",s.raw).put("vocab",s.vocab).put("candidate",s.candidate).put("status",s.status)
            .put("result",s.result).put("delivery",s.delivery).put("profile",s.profile)
            .put("rules",PlusRules.current(c).version)
        if(pcm!=null) obj.put("durationSec",pcm.size/16000.0)
        if(week(app)) obj.put("labWeek",true)
        submit {
            if(mode(app)==0) return@submit
            val d=dir(app)
            d.mkdirs()
            val files=d.listFiles().orEmpty()
            if(files.count { it.extension=="json" }>=1000 || files.sumOf { it.length() }+(pcm?.size?:0)*2L>512L*1024*1024 || d.usableSpace<64L*1024*1024) {
                main.post { configure(app,0); warning.value="Archivio pieno. Ultima prova non salvata. Esporta, libera spazio e riattiva." 
                    android.widget.Toast.makeText(app,warning.value,android.widget.Toast.LENGTH_LONG).show() }
                return@submit
            }
            write(app,id,obj)
            if(pcm!=null && mode(app)==2) {
                val temp=File(d,"$id.tmp")
                try {
                    temp.outputStream().buffered().use { wave(it,pcm) }
                    check(temp.renameTo(audio(app,id)))
                } finally { temp.delete() }
            }
        }
    }
    private var appContext:Context?=null
    fun start(c:Context):Int { appContext=c.applicationContext; return mode(c) }
    fun delivered(text:String,via:String) {
        val c=appContext ?: return
        val (id,result)=last ?: return
        if(result!=text) return
        last=null
        submit { if(File(dir(c),"$id.json").exists()) write(c,id,read(c,id).put("delivery",via)) }
    }
    enum class ExportMode { ALL, REVIEWED, SELECTED, SINGLE }
    fun exported(row:JSONObject)=row.optBoolean("exported")
    fun reviewed(row:JSONObject)=exported(row) || row.optBoolean("reviewed") || row.has("corrected")
    fun include(row:JSONObject)=!exported(row) && row.optBoolean("selected")
    fun audioAllowed(row:JSONObject)=row.optBoolean("includeAudio")
    fun matches(row:JSONObject,mode:ExportMode)=!exported(row) && when(mode) {
        ExportMode.ALL, ExportMode.SINGLE -> true
        ExportMode.REVIEWED -> reviewed(row)
        ExportMode.SELECTED -> include(row)
    }
    fun review(c:Context,id:String,corrected:String,selected:Boolean,audio:Boolean,markReviewed:Boolean,note:String?=null,rating:Int?=null,labIntent:Boolean?=null) {
        val row=read(c,id)
        check(!exported(row))
        if(labIntent!=null) row.put("labIntent",labIntent)
        if(rating!=null) {
            require(rating in 0..5)
            if(rating==0) row.remove("rating") else row.put("rating",rating)
        }
        if(note!=null) {
            require(note.length<=8000)
            if(note.isBlank()) row.remove("reviewNote") else row.put("reviewNote",note)
        }
        val old=row.optString("corrected",row.getString("result"))
        if(markReviewed) {
            if(old!=corrected) { row.remove("skipVote"); row.remove("labRatings"); row.remove("labScores") }
            row.put("corrected",corrected).put("reviewed",true)
        }
        row.put("selected",selected).put("includeAudio",audio)
        if(markReviewed && reviewed(row) && corrected!=row.getString("result")) {
            val sample=CorrectionSample(row.getLong("timeMs"),row.getString("category"),row.getString("result"),corrected,true)
            if(!row.optBoolean("learned") || old!=corrected || !row.has("reviewLearningId")) {
                CorrectionCorpus.upsertReview(c,id,sample)
                row.put("learned",true).put("reviewLearningId",id)
            }
        } else if(row.has("reviewLearningId") && markReviewed && corrected==row.getString("result")) {
            CorrectionCorpus.removeReview(c,id)
            row.remove("learned"); row.remove("reviewLearningId")
        }
        write(c,id,row)
    }
    fun rate(c:Context,id:String,votes:Map<String,Int>) {
        val row=read(c,id)
        check(!exported(row) && reviewed(row) && PlusLab.eligible(row) && !PlusLab.pending(c,id,row))
        if(votes.isEmpty()) {
            write(c,id,row.put("skipVote",true))
            return
        }
        row.remove("skipVote")
        val modes=PlusLab.ratingModes(row)
        require(modes.isNotEmpty() && votes.keys==modes.toSet() && votes.values.all{it in 0..10})
        val json=JSONObject()
        for((mode,vote) in votes) json.put(mode,vote)
        write(c,id,row.put("labRatings",json))
    }
    fun progress(c:Context,id:String,position:Int) {
        val row=read(c,id)
        if(exported(row))return
        write(c,id,row.put("audioPosition",position.coerceAtLeast(0)))
    }
    fun export(c:Context,uri:Uri,mode:ExportMode,only:String?,batch:List<String>?=null) {
        val keys=(batch ?: only?.let { listOf(it) } ?: ids(c)).filter { matches(read(c,it),mode) }
        require(keys.isNotEmpty())
        if(mode==ExportMode.SELECTED) for(id in keys) {
            val row=read(c,id)
            check(!PlusLab.pending(c,id,row))
        }
        val hashes=mutableMapOf<String,ByteArray>()
        fun digest()=java.security.MessageDigest.getInstance("SHA-256")
        ZipOutputStream(checkNotNull(c.contentResolver.openOutputStream(uri,"wt")).buffered()).use { z ->
            for(id in keys) {
                val a=audio(c,id)
                val row=read(c,id)
                row.remove("audio")
                row.remove("audioPosition")
                val metrics=PlusLab.metrics(row)
                if(metrics.length()>0) row.put("labScores",metrics)
                if(audioAllowed(row)) check(a.isFile)
                if(audioAllowed(row) && a.isFile) {
                    z.putNextEntry(ZipEntry("$id.wav"))
                    val md=digest()
                    java.security.DigestInputStream(a.inputStream(),md).use { it.copyTo(z) }
                    hashes["$id.wav"]=md.digest()
                    z.closeEntry()
                    row.put("audio","$id.wav")
                }
                z.putNextEntry(ZipEntry("$id.json"))
                val data=row.toString(2).toByteArray()
                hashes["$id.json"]=digest().digest(data)
                z.write(data)
                z.closeEntry()
            }
        }
        if(mode==ExportMode.SELECTED) {
            ZipInputStream(checkNotNull(c.contentResolver.openInputStream(uri)).buffered()).use { input ->
                val buf=ByteArray(32768)
                while(true) {
                    val entry=input.nextEntry?:break
                    val expected=checkNotNull(hashes.remove(entry.name))
                    val md=digest()
                    while(true) {
                        val count=input.read(buf)
                        if(count<0)break
                        md.update(buf,0,count)
                    }
                    check(expected.contentEquals(md.digest()))
                }
            }
            check(hashes.isEmpty())
            for(id in keys) if(reviewed(read(c,id))) {
                val row=read(c,id)
                // Keep only numerical results and an ID tombstone to prevent re-importing the same proof.
                val corrected=row.optString("corrected")
                if(corrected.isNotBlank() && corrected!=row.optString("result")) {
                    CorrectionCorpus.upsertReview(c,id,CorrectionSample(row.getLong("timeMs"),row.getString("category"),row.getString("result"),corrected,true))
                }
                val receipt=PlusLab.receipt(row)
                write(c,id,receipt)
                val a=audio(c,id)
                check(!a.exists() || a.delete())
            }
        }
    }
}

