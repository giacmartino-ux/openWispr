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
        for(k in listOf("candidate","corrected")) if(row.has(k) && !row.isNull(k)) {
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
    fun restore(c:Context,uri:Uri):Result {
        require(DictationHistory.keepHistory(c))
        val root=c.noBackupFilesDir
        val dest=File(root,"voice-review").apply{mkdirs()}
        val stage=File(root,"import-"+java.util.UUID.randomUUID()).apply{check(mkdir())}
        val added=mutableListOf<File>()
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
            for(id in ids) {
                val json=File(stage,"$id.json")
                val row=JSONObject(json.readText())
                val wave=File(stage,"$id.wav")
                if(row.has("audio")) require(row.getString("audio")=="$id.wav" && wave.exists())
                if(wave.exists()) require(validWave(wave))
                json.writeText(sanitize(row,id).toString())
            }
            val newIds=ids.filter{!File(dest,"$it.json").exists()}
            val current=dest.listFiles().orEmpty()
            require(current.count{it.extension=="json"}+newIds.size<=1000)
            val addedSize=newIds.sumOf { File(stage,"$it.json").length()+File(stage,"$it.wav").length() }
            require(current.sumOf{it.length()}+addedSize<=MAX)
            // Serialized with archive writes. Validate every entry before touching old records.
            for(id in newIds) {
                for(ext in listOf("wav","json")) {
                    val f=File(stage,"$id.$ext")
                    if(f.exists()) {
                        val target=File(dest,f.name)
                        require(!target.exists());check(f.renameTo(target));added.add(target)
                    }
                }
            }
            return Result(newIds.size,ids.size-newIds.size)
        } catch(e:Exception) {
            added.forEach { it.delete() }
            throw e
        } finally { stage.deleteRecursively() }
    }
}
