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
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var exportMode by rememberSaveable { mutableStateOf(PlusArchive.ExportMode.SELECTED.name) }
    var single by rememberSaveable { mutableStateOf<String?>(null) }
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
            val one=single; val mode=PlusArchive.ExportMode.valueOf(exportMode)
            notice="Esportazione in corso…"
            PlusArchive.submit {
                val ok=runCatching { PlusArchive.export(c,uri,mode,one) }.isSuccess
                scope.launch { notice=if(ok) "ZIP salvato" else "Esportazione fallita. Scarta lo ZIP incompleto." }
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
    val reviewed=rows.count { PlusArchive.reviewed(it.second) }
    val marked=rows.count { PlusArchive.include(it.second) }
    Text("Archivio · ${rows.size} dettature",style=MaterialTheme.typography.titleMedium)
    Text("${rows.size-reviewed} da revisionare · $reviewed revisionate · $marked selezionate")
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
    OutlinedButton(enabled=DictationHistory.keepHistory(c),onClick={archiveInput.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))}) {
        Text("Importa archivio ZIP dalla versione precedente")
    }
    if(PlusArchive.warning.value.isNotEmpty()) Text(PlusArchive.warning.value)
    if(notice.isNotEmpty()) Text(notice)
    if(rows.isEmpty()) return
    val id=selected?.takeIf{want->rows.any{it.first==want}}?:rows.first().first
    val index=rows.indexOfFirst{it.first==id}
    Text("Prova ${index+1} di ${rows.size} · "+DateFormat.getDateTimeInstance().format(Date(id.substringBefore('-').toLong())))
    Row {
        TextButton(enabled=index>0,onClick={selected=rows[index-1].first}) { Text("Più recente") }
        TextButton(enabled=index<rows.lastIndex,onClick={selected=rows[index+1].first}) { Text("Più vecchia") }
    }
    TextButton(enabled=rows.any{!PlusArchive.reviewed(it.second)},onClick={
        selected=(rows.drop(index+1)+rows.take(index+1)).firstOrNull{!PlusArchive.reviewed(it.second)}?.first
    }) { Text("Prossima da revisionare") }
    val entry=rows[index].second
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
        var markedHere by rememberSaveable(id) { mutableStateOf(PlusArchive.include(entry)) }
        var audioHere by rememberSaveable(id) { mutableStateOf(PlusArchive.audioAllowed(entry)) }
        var details by rememberSaveable(id) { mutableStateOf(false) }
        fun save(select:Boolean,voice:Boolean,review:Boolean) {
            val value=edit
            PlusArchive.submit {
                PlusArchive.review(c,id,value,select,voice,review)
                scope.launch { notice=if(review) "Revisione salvata" else "Scelta registrata" }
            }
        }
        OutlinedTextField(value=edit,onValueChange={edit=it},label={Text("Testo da correggere")},
            modifier=Modifier.fillMaxWidth(),minLines=4)
        Button(enabled=edit.isNotBlank(),onClick={save(markedHere,audioHere,true)}) { Text("Salva revisione") }
        Row {
            Checkbox(checked=markedHere,onCheckedChange={
                if(edit.isNotBlank()) { markedHere=it; save(it,audioHere,it) }
            },enabled=edit.isNotBlank())
            Text("Includi questa prova (salva anche la correzione nello stile)")
        }
        if(file.exists()) Row {
            Checkbox(checked=audioHere,onCheckedChange={audioHere=it;save(markedHere,it,false)})
            Text("Includi questo audio nello ZIP")
        }
        TextButton(onClick={details=!details}) { Text(if(details) "Nascondi dettagli tecnici" else "Mostra dettagli tecnici") }
        if(details) {
            Text(entry.optString("profile")+" · regole "+entry.optString("rules"))
            listOf("raw" to "Trascrizione","vocab" to "Dizionario","candidate" to "Proposta","result" to "Risultato").forEach { (k,label) ->
                if(entry.has(k)) { Text(label,style=MaterialTheme.typography.labelLarge); Text(entry.getString(k)) }
            }
            Text(entry.optString("status")+" · "+entry.optString("delivery"))
        }
        if(entry.optBoolean("learned")) Text("Correzione già nella memoria dello stile")
        TextButton(onClick={deleteId=id;ask="Eliminare questa prova e il suo audio?"}) { Text("Elimina prova e audio") }
    }
    HorizontalDivider()
    Text("Esportazione",style=MaterialTheme.typography.titleMedium)
    Text("Lo ZIP non è cifrato. Gli audio vengono inclusi solo se autorizzati nella singola prova. Le correzioni devono essere salvate; la memoria dello stile può essere usata dal Polish cloud.")
    fun export(mode:PlusArchive.ExportMode,one:String?=null) {
        exportMode=mode.name;single=one
        output.launch(if(one==null) "archivio-dettature.zip" else "prova-$one.zip")
    }
    OutlinedButton(onClick={export(PlusArchive.ExportMode.SINGLE,id)}) { Text("Esporta questa prova") }
    Button(enabled=marked>0,onClick={export(PlusArchive.ExportMode.SELECTED)}) { Text("Esporta selezionate ($marked)") }
    OutlinedButton(enabled=reviewed>0,onClick={export(PlusArchive.ExportMode.REVIEWED)}) { Text("Esporta revisionate ($reviewed)") }
    OutlinedButton(onClick={export(PlusArchive.ExportMode.ALL)}) { Text("Esporta archivio completo (${rows.size})") }
    TextButton(onClick={ask="Cancellare tutto l’archivio e fermare la raccolta?"}) { Text("Svuota archivio") }
    if(ask.isNotEmpty()) AlertDialog(onDismissRequest={ask=""},title={Text(ask)},confirmButton={
        TextButton(onClick={
            val target=deleteId
            if(ask.startsWith("Eliminare") && target!=null) PlusArchive.submit { PlusArchive.delete(c,target) }
            else PlusArchive.clear(c)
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
