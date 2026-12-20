package com.voicerewriter

import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

@Composable internal fun PlusReview() {
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    val tick=PlusArchive.refresh.value
    var notice by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf("") }
    var batch by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    var success by remember { mutableStateOf(false) }
    var reopen by rememberSaveable { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf("") }
    var deleteId by remember { mutableStateOf<String?>(null) }
    var rows by remember { mutableStateOf(emptyList<Pair<String,JSONObject>>()) }
    var config by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tick) {
        rows=withContext(Dispatchers.IO) {
            PlusArchive.ids(c).mapNotNull { id -> runCatching { id to PlusArchive.read(c,id) }.getOrNull() }
        }
    }
    val output=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if(uri!=null) {
            busy=true;success=false;notice="Salvataggio ZIP…"
            val ids=batch.toList()
            PlusArchive.submit {
                val ok=runCatching { PlusArchive.export(c,uri,PlusArchive.ExportMode.SELECTED,null,ids) }.isSuccess
                scope.launch {
                    busy=false;success=ok
                    notice=if(ok) "ZIP verificato: "+ids.size+" prove archiviate" else "Esportazione incompleta. Controlla le prove rimaste."
                }
            }
        }
    }
    val archiveInput=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            notice="Importazione archivio in corso…"
            PlusArchive.submit {
                val result=runCatching { PlusArchiveImport.restore(c,uri) }
                scope.launch {
                    notice=result.fold(
                        { "Importate ${it.added} prove · ${it.skipped} già presenti" },
                        { "Importazione non riuscita: controlla lo ZIP, la cronologia e lo spazio disponibile." })
                }
            }
        }
    }
    val input=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            preview=runCatching {
                withContext(Dispatchers.IO) {
                    checkNotNull(c.contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
                        val b=CharArray(65537); var n=0
                        while(n<b.size) {
                            val count=reader.read(b,n,b.size-n)
                            if(count<=0) break
                            n+=count
                        }
                        require(n in 1..65536)
                        String(b,0,n).also { PlusRules.parse(it) }
                    }
                }
            }.getOrElse { notice="File non valido. Regole invariate."; "" }
        }
    }
    val pack=PlusRules.current(c)
    val mode=PlusArchive.mode(c)
    val pendingRows=rows.filter{!PlusArchive.reviewed(it.second)}
    val exportRows=rows.filter{PlusArchive.reviewed(it.second) && PlusArchive.include(it.second)}
    val unselectedRows=rows.filter{PlusArchive.reviewed(it.second) && !PlusArchive.exported(it.second) && !PlusArchive.include(it.second)}
    val unfinished=exportRows.count{(id,r)->PlusLab.pending(c,id,r)}
    Text(pendingRows.size.toString()+" da revisionare · "+exportRows.size+" da esportare",style=MaterialTheme.typography.titleMedium)
    TextButton(onClick={config=!config}) { Text((if(config) "Chiudi impostazioni" else "Impostazioni archivio")+
        " · "+listOf("Disattivato","Solo testo","Testo e audio").getOrElse(mode){"Disattivato"}) }
    if(config || mode==0) {
        Text("Le dettature confermate dalla bolla sono salvate sul telefono. Limite 1.000 prove o 512 MiB. Disattivare la cronologia cancella l’archivio.")
        if(!DictationHistory.keepHistory(c)) Text("Per archiviare attiva la cronologia.")
        else listOf("Disattiva raccolta","Salva solo testo","Salva testo e audio").forEachIndexed { i,label ->
            OutlinedButton(enabled=i!=mode,onClick={ PlusArchive.configure(c,i) }) { Text(if(i==mode) "$label · Attivo" else label) }
        }
        Text("Regole italiane · "+pack.version,style=MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick={input.launch(arrayOf("*/*"))}) { Text("Importa regole JSON") }
        if(PlusRules.hasPrevious(c)) OutlinedButton(onClick={
            notice=runCatching{ PlusRules.rollback(c); "Regole ripristinate" }.getOrDefault("Ripristino non riuscito")
            PlusArchive.refresh.value++
        }) { Text("Torna alle regole precedenti") }
        if(preview.isNotEmpty()) {
            val pending=remember(preview){PlusRules.parse(preview)}
            Text("Anteprima "+pending.version+" · sostituisce le regole esterne")
            Text(pending.pairs.joinToString("\n"){(a,b)->a.replace("\n","↵")+" → "+b.replace("\n","↵")})
            Button(onClick={
                notice=runCatching{PlusRules.install(c,preview);"Regole attivate"}.getOrDefault("File identico o errore")
                preview="";PlusArchive.refresh.value++
            }) { Text("Attiva queste regole") }
            TextButton(onClick={preview=""}) { Text("Annulla") }
        }
    }
    if(config) OutlinedButton(enabled=DictationHistory.keepHistory(c),onClick={archiveInput.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))}) {
        Text("Importa archivio ZIP dalla versione precedente")
    }
    if(PlusArchive.warning.value.isNotEmpty()) Text(PlusArchive.warning.value)
    if(notice.isNotEmpty()) {
        Surface(color=if(success) androidx.compose.ui.graphics.Color(0xFF176B40) else MaterialTheme.colorScheme.errorContainer,
            modifier=Modifier.fillMaxWidth()) {
            Text(notice,modifier=Modifier.padding(12.dp),color=if(success) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onErrorContainer)
        }
    }
    LabPanel(c,rows)
    if(PlusLab.running.value) { LinearProgressIndicator(Modifier.fillMaxWidth()); return }
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    val current=(exportRows+unselectedRows).firstOrNull{it.first==reopen}?:pendingRows.firstOrNull()
    if(current==null) Text("Nessuna prova da revisionare")
    if(current!=null) {
    val (id,entry)=current
    val already=PlusArchive.reviewed(entry)
    Text((if(already) "Già corretta · revisione volontaria · " else "Da revisionare · ")+DateFormat.getDateTimeInstance().format(Date(id.substringBefore('-').toLong())))
    key(id) {
        val file=PlusArchive.audio(c,id)
        val positions=remember { mutableStateOf(entry.optInt("audioPosition")) }
        if(file.exists()) ReviewAudio(file.path,positions.value) { pos ->
            positions.value=pos
            PlusArchive.submit {
                if(PlusArchive.audio(c,id).exists()) PlusArchive.progress(c,id,pos)
            }
        }
        var edit by rememberSaveable(id) { mutableStateOf(entry.optString("corrected",entry.getString("result"))) }
        var note by rememberSaveable(id) { mutableStateOf(entry.optString("reviewNote")) }
        val inLab=if(already) entry.optBoolean("labIntent",true) && PlusArchive.week(c) else PlusArchive.week(c)
        var audioHere by rememberSaveable(id) { mutableStateOf(file.isFile && (if(already) PlusArchive.audioAllowed(entry) else inLab)) }
        fun save() {
            if(busy) return
            val value=edit;val comment=note;val voice=audioHere && file.isFile
            busy=true;success=false
            PlusArchive.submit {
                val saved=runCatching { PlusArchive.review(c,id,value,true,voice,true,comment,null,if(already) null else inLab); PlusArchive.read(c,id) }.getOrNull()
                scope.launch {
                    busy=false
                    if(saved!=null) {
                        success=true;notice="Salvata e appresa. Prova tolta dalla coda."
                        rows=rows.map{if(it.first==id) id to saved else it}
                        reopen=null
                        android.widget.Toast.makeText(c,notice,android.widget.Toast.LENGTH_SHORT).show()
                        if(inLab && PlusLab.pending(c,id,saved)) PlusLab.launch(c,listOf(id))
                    } else { success=false;notice="Salvataggio non riuscito. Riprova." }
                }
            }
        }
        OutlinedTextField(value=edit,onValueChange={edit=it},label={Text("Testo da correggere")},
            enabled=!busy,modifier=Modifier.fillMaxWidth(),minLines=4)
        OutlinedTextField(value=note,onValueChange={if(it.length<=8000) note=it},
            label={Text("Note facoltative")},enabled=!busy,modifier=Modifier.fillMaxWidth(),minLines=2)
        if(file.isFile) Row {
            Checkbox(checked=audioHere,onCheckedChange={audioHere=it},enabled=!busy)
            Text(if(inLab) "Includi audio nel laboratorio e nello ZIP" else "Includi audio nello ZIP")
        } else Text("Audio assente · confronto solo testuale")
        if(inLab) Text("Salva per apprendere e confrontare tramite OpenAI"+(if(audioHere && file.isFile) " e Groq." else "."))
        Button(enabled=!busy && edit.isNotBlank(),onClick={save()},modifier=Modifier.fillMaxWidth()) { Text("Salva") }
        TextButton(enabled=!busy,onClick={deleteId=id;ask="Eliminare questa prova e il suo audio?"}) { Text("Elimina prova") }
    }
    }
    if(unselectedRows.isNotEmpty()) {
        var showOld by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick={showOld=!showOld}) { Text("Revisioni precedenti non incluse ("+unselectedRows.size+")") }
        if(showOld) for((id,r) in unselectedRows) key(id) {
            Text(r.optString("corrected").take(100))
            TextButton(enabled=!busy,onClick={reopen=id}) { Text("Includi correzione già salvata") }
        }
    }
    if(exportRows.isNotEmpty()) {
        HorizontalDivider()
        Text(exportRows.size.toString()+" prove già corrette · "+exportRows.count{PlusArchive.audioAllowed(it.second) && PlusArchive.audio(c,it.first).isFile}+" con audio")
        if(unfinished>0) Text(unfinished.toString()+" confronti da completare. Le correzioni sono già conservate.")
        var showSaved by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick={showSaved=!showSaved}) { Text(if(showSaved) "Chiudi prove salvate" else "Prove salvate") }
        if(showSaved) for((id,r) in exportRows) key(id) {
            Text(r.optString("corrected").take(100))
            TextButton(enabled=!busy,onClick={reopen=id}) { Text("Rivedi correzione") }
            if(PlusArchive.audio(c,id).isFile || PlusArchive.audioAllowed(r)) Row {
                Checkbox(checked=PlusArchive.audioAllowed(r),enabled=!busy,onCheckedChange={include->
                    busy=true
                    PlusArchive.submit {
                        val ok=runCatching { PlusArchive.write(c,id,PlusArchive.read(c,id).put("includeAudio",include)) }.isSuccess
                        scope.launch {busy=false;success=ok;notice=if(ok) "Scelta audio salvata" else "Scelta non salvata"}
                    }
                })
                Text(if(PlusArchive.audio(c,id).isFile) "Includi audio" else "Audio assente · deseleziona")
            }
            TextButton(enabled=!busy,onClick={deleteId=id;ask="Eliminare questa prova e il suo audio?"}) { Text("Elimina prova") }
        }
        Button(enabled=!busy && unfinished==0,onClick={
            batch=ArrayList(exportRows.map{it.first})
            output.launch("laboratorio-dettature.zip")
        },modifier=Modifier.fillMaxWidth()) { Text("Esporta ZIP ("+exportRows.size+")") }
    }
    if(ask.isNotEmpty()) AlertDialog(onDismissRequest={ask=""},title={Text(ask)},confirmButton={
        TextButton(onClick={
            val target=deleteId
            if(target!=null) {
                busy=true
                PlusArchive.submit {
                    val ok=runCatching { PlusArchive.delete(c,target) }.isSuccess
                    scope.launch {
                        busy=false;success=ok
                        notice=if(ok) "Prova eliminata" else "Eliminazione non riuscita"
                        if(ok) { rows=rows.filterNot{it.first==target};reopen=null }
                    }
                }
            }
            ask="";deleteId=null
        }) { Text("Conferma") }
    },dismissButton={TextButton(onClick={ask="";deleteId=null}){Text("Annulla")}})
}

@Composable private fun ReviewAudio(path:String,initial:Int,onPosition:(Int)->Unit) {
    var player by remember(path){mutableStateOf<MediaPlayer?>(null)}
    var playing by remember(path){mutableStateOf(false)}
    var duration by remember(path){mutableStateOf(0)}
    var position by remember(path){mutableStateOf(initial)}
    var seeking by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    val store by rememberUpdatedState(onPosition)
    DisposableEffect(path) {
        val p=MediaPlayer()
        runCatching {
            p.setDataSource(path); p.prepare()
            duration=p.duration
            position=initial.coerceIn(0,duration)
            p.seekTo(position)
            p.setOnCompletionListener { playing=false; position=duration; store(position) }
            player=p
        }.onFailure { p.release();failed=true }
        onDispose {
            player?.let {
                val at=runCatching{it.currentPosition}.getOrDefault(position)
                store(at);it.release()
            }
            player=null
        }
    }
    LaunchedEffect(playing,player) {
        while(playing) { if(!seeking) position=runCatching{player?.currentPosition?:position}.getOrDefault(position);delay(200) }
    }
    fun seek(to:Int) {
        position=to.coerceIn(0,duration)
        player?.seekTo(position);store(position)
    }
    fun clock(ms:Int)="%d:%02d".format(ms/60000,(ms/1000)%60)
    if(failed) Text("Audio non disponibile")
    else {
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            Button(enabled=player!=null,onClick={
                player?.let { p ->
                    if(playing) {p.pause();position=p.currentPosition;store(position);playing=false}
                    else {if(position>=duration) seek(0);p.start();playing=true}
                }
            }) { Text(if(playing) "Pausa" else if(position>0 && position<duration) "Riprendi" else "Ascolta") }
            TextButton(enabled=player!=null,onClick={seek(position-5000)}){Text("−5 s")}
            TextButton(enabled=player!=null,onClick={seek(position+5000)}){Text("+5 s")}
        }
        Slider(value=position.toFloat().coerceIn(0f,duration.coerceAtLeast(1).toFloat()),
            onValueChange={seeking=true;position=it.toInt()},onValueChangeFinished={seek(position);seeking=false},
            valueRange=0f..duration.coerceAtLeast(1).toFloat(),enabled=duration>0)
        Text(clock(position)+" / "+clock(duration))
    }
}
