package com.voicerewriter

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream

internal object PlusArchiveImport {
    private const val MAX=512L*1024*1024
    private val filename=Regex("([0-9]{13}-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\\.(json|wav)")
    data class Result(val added:Int,val skipped:Int)
    fun validName(name:String)=filename.matches(name)
    fun sanitize(row:JSONObject,id:String):JSONObject {
        require(row.getString("id")==id && row.getLong("timeMs")>0)
        val out=JSONObject().put("id",id).put("timeMs",row.getLong("timeMs"))
        for(k in listOf("category","raw","vocab","status","result","delivery","profile","rules")) {
            val value=row.getString(k); require(value.length<=500000); out.put(k,value)
        }
        for(k in listOf("candidate","corrected","labReference")) if(row.has(k) && !row.isNull(k)) {
            val value=row.getString(k);require(value.length<=500000);out.put(k,value)
        }
        if(row.optInt("rating") in 1..5) out.put("rating",row.getInt("rating"))
        if(row.has("reviewNote") && !row.isNull("reviewNote")) {
            val note=row.getString("reviewNote")
            require(note.length<=8000)
            if(note.isNotBlank()) out.put("reviewNote",note)
        }
        if(row.optBoolean("learned")) out.put("learned",true)
        if(row.has("corrected") || row.optBoolean("reviewed")) out.put("reviewed",true)
        for(k in listOf("labIntent","labExcluded","skipVote","restoredComparison","labWeek","recoveredComparison")) if(row.has(k))out.put(k,row.optBoolean(k))
        out.put("labRevision",row.optInt("labRevision",10).coerceIn(1,14))
        if(row.optString("reviewLearningId")==id)out.put("reviewLearningId",id)
        row.optJSONObject("labResults")?.let { values ->
            val copy=JSONObject()
            for(m in PlusLab.modes) if(values.has(m)) {
                val v=values.getString(m);require(v.length<=500000 && v.isNotBlank());copy.put(m,v)
            }
            if(copy.length()>0)out.put("labResults",copy)
        }
        if(row.optString("labReferenceSource") in listOf("audio","testo"))out.put("labReferenceSource",row.getString("labReferenceSource"))
        if(row.has("paragraphMaxSentences"))out.put("paragraphMaxSentences",row.optInt("paragraphMaxSentences",2).let{if(it==0)0 else it.coerceIn(2,4)})
        if(row.optLong("processingMs",-1) in 0L..86400000L)out.put("processingMs",row.getLong("processingMs"))
        if(row.optDouble("durationSec",-1.0) in 0.0..86400.0)out.put("durationSec",row.getDouble("durationSec"))
        row.optJSONObject("labGrammarAudit")?.let{audit->runCatching{PlusGrammarAudit.clean(audit,PlusGrammarAudit.candidates(out))}.getOrNull()?.let{out.put("labGrammarAudit",it)}}
        row.optJSONObject("labRatings")?.let { values ->
            val copy=JSONObject()
            for(m in PlusLab.modes) if(values.optInt(m,-1) in 0..10)copy.put(m,values.getInt(m))
            if(copy.length()>0)out.put("labRatings",copy)
        }
        row.optJSONObject("labUsage")?.let { values ->
            val copy=JSONObject()
            for(k in listOf("model","voice","transcript","referenceTranscript","referenceVoice")) if(values.has(k)) {
                val v=values.getString(k);require(v.length<=500000);copy.put(k,v)
            }
            for(k in listOf("ibridaInput","ibridaOutput","onlineInput","onlineOutput","referenceInput","referenceOutput","auditInput","auditOutput"))
                if(values.has(k))copy.put(k,values.getInt(k).also{require(it in 0..1000000)})
            for(k in listOf("seconds","referenceSeconds"))if(values.has(k))copy.put(k,values.getDouble(k).also{require(it.isFinite()&&it in 0.0..86400.0)})
            out.put("labUsage",copy)
        }
        if(row.has("audioPosition"))out.put("audioPosition",row.optInt("audioPosition").coerceAtLeast(0))
        // Imported recordings must never be selected for sharing by default.
        out.put("includeAudio",false).put("selected",false)
        return out
    }
    fun validWave(file:File):Boolean = runCatching {
        require(file.length()>=44)
        val b=ByteArray(44)
        RandomAccessFile(file,"r").use { it.readFully(b) }
        val bb=ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        String(b,0,4)=="RIFF" && String(b,8,8)=="WAVEfmt " && String(b,36,4)=="data" &&
            bb.getInt(4).toLong()==file.length()-8 && bb.getInt(16)==16 &&
            bb.getShort(20).toInt()==1 && bb.getShort(22).toInt()==1 &&
            bb.getInt(24)==16000 && bb.getInt(28)==32000 && bb.getShort(32).toInt()==2 &&
            bb.getShort(34).toInt()==16 && bb.getInt(40).toLong()==file.length()-44 && (file.length()-44)%2L==0L
    }.getOrDefault(false)
    // Recover only incomplete, reviewed lab records with audio preserved in the exported ZIP.
    fun recoverable(row:JSONObject,hasAudio:Boolean):Boolean =
        hasAudio && row.optBoolean("labWeek") && row.optBoolean("reviewed") &&
        row.optString("corrected").isNotBlank() && PlusLab.eligibleDraft(row) &&
        PlusLab.draftPending(row,true)
    fun restore(c:Context,uri:Uri,reopenId:String?=null,recoverMissing:Boolean=false):Result {
        require(!recoverMissing || reopenId==null)
        require(DictationHistory.keepHistory(c))
        val root=c.noBackupFilesDir
        val dest=File(root,"voice-review").apply{mkdirs()}
        val stage=File(root,"import-"+java.util.UUID.randomUUID()).apply{check(mkdir())}
        val added=mutableListOf<File>()
        val replaced=mutableListOf<Pair<File,File>>()
        var keepRecovery=false
        try {
            var bytes=0L
            val names=mutableSetOf<String>()
            val input=checkNotNull(c.contentResolver.openInputStream(uri))
            ZipInputStream(input.buffered()).use { z ->
                val buffer=ByteArray(64*1024)
                while(true) {
                    val e=z.nextEntry?:break
                    val name=e.name
                    require(!e.isDirectory && validName(name) && names.add(name) && names.size<=2000)
                    val target=File(stage,name)
                    val maxFile=if(name.endsWith(".json")) 2L*1024*1024 else MAX
                    var fileBytes=0L
                    target.outputStream().buffered().use { out ->
                        while(true) {
                            val count=z.read(buffer)
                            if(count<0)break
                            fileBytes+=count;bytes+=count
                            require(bytes<=MAX && fileBytes<=maxFile && root.usableSpace>64L*1024*1024)
                            out.write(buffer,0,count)
                        }
                    }
                    z.closeEntry()
                }
            }
            val ids=names.filter {it.endsWith(".json")}.map {it.removeSuffix(".json")}
            require(ids.isNotEmpty() && ids.size<=1000)
            require(names.filter{it.endsWith(".wav")}.all{it.removeSuffix(".wav") in ids})
            val recoveryIds=mutableSetOf<String>()
            for(id in ids) {
                val json=File(stage,"$id.json")
                val row=JSONObject(json.readText())
                val wave=File(stage,"$id.wav")
                if(row.has("audio")) require(row.getString("audio")=="$id.wav" && wave.exists())
                if(wave.exists()) require(validWave(wave))
                val clean=sanitize(row,id)
                if(recoverMissing && recoverable(row,wave.isFile)) {
                    val receipt=File(dest,"$id.json")
                    val old=if(receipt.isFile)JSONObject(receipt.readText()) else null
                    // Never overwrite active work or a completed receipt.
                    if(old==null || (PlusArchive.exported(old) && PlusLab.modes.any{old.optJSONObject("labScores")?.has(it)!=true})) {
                        recoveryIds.add(id)
                        clean.remove("restoredComparison")
                        clean.put("labIntent",true).put("recoveredComparison",true)
                            .put("selected",true).put("includeAudio",true)
                        if(old!=null)clean.put("labExcluded",old.optBoolean("labExcluded"))
                    }
                }
                if(id==reopenId) {
                    val receipt=File(dest,"$id.json")
                    require(receipt.isFile)
                    val old=JSONObject(receipt.readText())
                    require(PlusArchive.exported(old))
                    clean.put("restoredComparison",true).put("labExcluded",old.optBoolean("labExcluded"))
                    // Preserve the most recent receipt's votes and cohort.
                    old.optJSONObject("labRatings")?.let{clean.put("labRatings",it)}
                    clean.put("labRevision",old.optInt("labRevision",10))
                }
                json.writeText(clean.toString())
            }
            if(reopenId!=null)require(reopenId in ids)
            val newIds=if(recoverMissing) ids.filter{it in recoveryIds} else if(reopenId==null) ids.filter{!File(dest,"$it.json").exists()} else listOf(reopenId)
            val current=dest.listFiles().orEmpty()
            require(current.count{it.extension=="json"}+newIds.count{!File(dest,"$it.json").exists()}<=1000)
            val addedSize=newIds.sumOf { File(stage,"$it.json").length()+File(stage,"$it.wav").length() }
            require(current.sumOf{it.length()}+addedSize<=MAX)
            // Serialized with archive writes. Validate every entry before touching old records.
            for(id in newIds) {
                for(ext in listOf("wav","json")) {
                    val f=File(stage,"$id.$ext")
                    if(f.exists()) {
                        val target=File(dest,f.name)
                        if(target.exists() && (id==reopenId || id in recoveryIds) && ext=="json") {
                            val backup=File(stage,"$id-receipt-backup.json")
                            check(target.renameTo(backup));replaced.add(target to backup)
                        }
                        require(!target.exists());check(f.renameTo(target));added.add(target)
                    }
                }
            }
            return Result(newIds.size,ids.size-newIds.size)
        } catch(e:Exception) {
            added.forEach { it.delete() }
            replaced.forEach{(target,backup)->if(!backup.renameTo(target))keepRecovery=true}
            throw e
        } finally { if(!keepRecovery)stage.deleteRecursively() }
    }
}
