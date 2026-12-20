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
    var labExport by rememberSaveable { mutableStateOf(false) }
    var batch by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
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
            if(labExport) {
                notice=""
                PlusLab.launch(c,batch.toList(),uri)
            } else PlusArchive.submit {
                val ok=runCatching { PlusArchive.export(c,uri,mode,one) }.isSuccess
                scope.launch { notice=if(ok) "ZIP salvato" else "Verifica o pulizia non riuscita. Conserva lo ZIP e controlla le prove rimaste." }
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
    if(config) OutlinedButton(enabled=DictationHistory.keepHistory(c),onClick={archiveInput.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))}) {
        Text("Importa archivio ZIP dalla versione precedente")
    }
    if(PlusArchive.warning.value.isNotEmpty()) Text(PlusArchive.warning.value)
    if(notice.isNotEmpty()) Text(notice)
    LabPanel(c,rows)
    if(rows.isEmpty() || PlusLab.running.value) return
    val pendingId=rows.firstOrNull{!PlusArchive.reviewed(it.second)}?.first
    val current=selected?.takeIf{want->rows.any{it.first==want}}?:pendingId
    if(current==null) {
        Text("Nessuna prova da revisionare")
        TextButton(onClick={selected=rows.first().first}) { Text("Rivedi le prove salvate") }
    }
    if(current!=null) {
    val id=current
    LaunchedEffect(id) { selected=id }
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
        var rating by rememberSaveable(id) { mutableStateOf(entry.optInt("rating",0)) }
        var note by rememberSaveable(id) { mutableStateOf(entry.optString("reviewNote")) }
        val automaticAudio=entry.optBoolean("labWeek") || (PlusArchive.week(c) && !PlusArchive.reviewed(entry))
        var audioHere by rememberSaveable(id) { mutableStateOf(PlusArchive.audioAllowed(entry)) }
        var details by rememberSaveable(id) { mutableStateOf(false) }
        var saving by remember { mutableStateOf(false) }
        fun save(select:Boolean) {
            if(saving) return
            val value=edit
            val vote=rating
            val comment=note
            val voice=select && (automaticAudio || audioHere) && file.isFile
            saving=true
            PlusArchive.submit {
                val ok=runCatching { PlusArchive.review(c,id,value,select,voice,true,comment,vote) }.isSuccess
                scope.launch {
                    saving=false
                    if(ok) {
                        notice=if(select) "Salvata per lo ZIP" else "Salvata sul telefono"
                        if(selected==id) {
                            rows=rows.map { if(it.first==id) id to JSONObject(it.second.toString()).put("reviewed",true)
                                .put("corrected",value).put("selected",select).put("includeAudio",voice).put("reviewNote",comment).put("rating",vote) else it }
                            selected=rows.firstOrNull{!PlusArchive.reviewed(it.second)}?.first
                        }
                    } else notice="Salvataggio non riuscito. Riprova."
                }
            }
        }
        OutlinedTextField(value=edit,onValueChange={edit=it},label={Text("Testo da correggere")},
            enabled=!saving,modifier=Modifier.fillMaxWidth(),minLines=4)
        Text("Gradimento facoltativo · 1 scarso, 5 ottimo")
        Row(Modifier.fillMaxWidth()) {
            for(n in 1..5) FilterChip(selected=rating==n,enabled=!saving,
                onClick={rating=if(rating==n) 0 else n},label={Text(n.toString())},
                modifier=Modifier.weight(1f))
        }
        OutlinedTextField(value=note,onValueChange={if(it.length<=8000) note=it},
            label={Text("Note per la revisione")},placeholder={Text("Qui non ho fatto pause…")},
            supportingText={Text("Solo per l’archivio, fuori dallo stile · ${note.length}/8000")},
            enabled=!saving,modifier=Modifier.fillMaxWidth(),minLines=2)
        if(automaticAudio) Text(if(file.isFile) "Audio incluso con la prova" else "Audio mancante. Puoi salvare solo sul telefono.")
        else if(file.exists()) Row {
            Checkbox(checked=audioHere,onCheckedChange={audioHere=it},enabled=!saving)
            Text("Allega anche l’audio allo ZIP")
        }
        Button(enabled=!saving && edit.isNotBlank() && (!automaticAudio || file.isFile),onClick={save(true)}) { Text("Salva e includi nel laboratorio") }
        TextButton(enabled=!saving && edit.isNotBlank(),onClick={save(false)}) { Text("Salva senza includere") }
        TextButton(onClick={details=!details}) { Text(if(details) "Nascondi dettagli tecnici" else "Mostra dettagli tecnici") }
        if(details) {
            Text(entry.optString("profile")+" · regole "+entry.optString("rules"))
            listOf("raw" to "Trascrizione","vocab" to "Dizionario","candidate" to "Proposta","result" to "Risultato").forEach { (k,label) ->
                if(entry.has(k)) { Text(label,style=MaterialTheme.typography.labelLarge); Text(entry.getString(k)) }
            }
            Text(entry.optString("status")+" · "+entry.optString("delivery"))
            entry.optJSONObject("labResults")?.let { variants ->
                for(m in listOf("offline","ibrida","online")) if(variants.has(m)) {
                    val value=variants.getString(m)
                    Text(m,style=MaterialTheme.typography.labelLarge)
                    PlusLab.score(value,entry.optString("corrected"))?.let { n -> Text("${n.edits} modifiche · parole ${n.lexical} · segni ${n.punctuation} · maiuscole ${n.casing} · a capo ${n.breaks}") }
                    SelectionContainer { Text(value) }
                }
            }
        }
        if(entry.optBoolean("learned")) Text("Correzione già nella memoria dello stile")
        TextButton(onClick={deleteId=id;ask="Eliminare questa prova e il suo audio?"}) { Text("Elimina prova e audio") }
    }
    }
    HorizontalDivider()
    var showExport by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick={showExport=!showExport}) { Text(if(showExport) "Chiudi esportazione" else "Esporta ZIP facoltativo") }
    if(showExport) {
    Text("Lo ZIP non è cifrato. Dopo verifica dello ZIP le selezionate e i loro audio locali vengono rimossi. Le altre esportazioni conservano le prove. Le prove della settimana includono l’audio. Le correzioni devono essere salvate; la memoria dello stile può essere usata dal Polish cloud.")
    fun export(mode:PlusArchive.ExportMode,one:String?=null) {
        labExport=false;exportMode=mode.name;single=one
        output.launch(if(one==null) "archivio-dettature.zip" else "prova-$one.zip")
    }
    if(config && current!=null) OutlinedButton(onClick={export(PlusArchive.ExportMode.SINGLE,current)}) { Text("Esporta questa prova") }
    val eligible=rows.filter{PlusLab.eligible(it.second)}
    val audioCount=eligible.count{PlusLab.needsAudio(c,it.first,it.second) && it.second.optJSONObject("labUsage")?.has("transcript")!=true}
    if(eligible.isNotEmpty()) {
        Text("Completa solo i confronti mancanti ($audioCount audio a Groq, trascrizioni a OpenAI). Note e correzioni restano nello ZIP. Limite stimato 0,10 USD per avvio. Tieni aperta l’app.")
        Button(onClick={
            batch=ArrayList(eligible.map{it.first})
            labExport=true
            output.launch("laboratorio-dettature.zip")
        }) { Text("Esporta laboratorio ("+eligible.size+")") }
    }
    OutlinedButton(enabled=marked>0,onClick={export(PlusArchive.ExportMode.SELECTED)}) { Text("ZIP senza chiamate API e rimozione delle selezionate ($marked)") }
    if(config) OutlinedButton(enabled=reviewed>0,onClick={export(PlusArchive.ExportMode.REVIEWED)}) { Text("Esporta revisionate ($reviewed)") }
    if(config) OutlinedButton(onClick={export(PlusArchive.ExportMode.ALL)}) { Text("Esporta archivio completo (${rows.size})") }
    if(config) TextButton(onClick={ask="Cancellare tutto l’archivio e fermare la raccolta?"}) { Text("Svuota archivio") }
    }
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
