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

@Composable internal fun PlusReview(scroll:androidx.compose.foundation.ScrollState) {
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
    var tab by rememberSaveable { mutableStateOf(0) }
    var comparisonId by rememberSaveable { mutableStateOf<String?>(null) }
    var restoreId by rememberSaveable { mutableStateOf<String?>(null) }
    var recoverMissing by rememberSaveable { mutableStateOf(false) }
    var showReceipts by rememberSaveable { mutableStateOf(false) }
    var draftKey by rememberSaveable { mutableStateOf("") }
    var draftValue by rememberSaveable { mutableStateOf("") }
    var noteKey by rememberSaveable { mutableStateOf("") }
    var noteValue by rememberSaveable { mutableStateOf("") }
    var audioKey by rememberSaveable { mutableStateOf("") }
    var audioChoice by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tab,comparisonId,reopen) { scroll.scrollTo(0) }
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
            val target=restoreId
            restoreId=null
            val recover=recoverMissing
            recoverMissing=false
            busy=true
            PlusArchive.submit {
                val result=runCatching { PlusArchiveImport.restore(c,uri,target,recover) }
                scope.launch {
                    busy=false;success=result.isSuccess
                    if(result.isSuccess && target!=null){reopen=target;comparisonId=null;tab=0}
                    notice=result.fold(
                        { if(recover) "Recuperate ${it.added} prove incomplete. Completa i confronti in attesa." else "Importate ${it.added} prove · ${it.skipped} già presenti" },
                        { "Importazione non riuscita: controlla lo ZIP, la cronologia e lo spazio disponibile." })
                }
            }
        } else {restoreId=null;recoverMissing=false}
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
    val unrated=exportRows.filter{(id,r)->!PlusLab.pending(c,id,r) && PlusLab.needsRating(r)}
    val ready=exportRows.filter{(id,r)->!PlusLab.pending(c,id,r) && (!PlusArchive.audioAllowed(r) || PlusArchive.audio(c,id).isFile)}
    TabRow(selectedTabIndex=tab) {
        listOf("Revisione","Risultati","Archivio").forEachIndexed { index,label ->
            Tab(selected=tab==index,onClick={tab=index;reopen=null;comparisonId=null},text={Text(label)})
        }
    }
    val active=PlusArchive.week(c)
    Text(if(active) "Laboratorio attivo fino al "+DateFormat.getDateTimeInstance().format(Date(PlusArchive.weekEnd(c))) else "Laboratorio in pausa")
    Text("${pendingRows.size} da correggere · ${unfinished} confronti in attesa · ${ready.size} pronti per ZIP")
    if(tab==2) {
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
    OutlinedButton(enabled=!busy&&!PlusLab.running.value&&DictationHistory.keepHistory(c),onClick={
        restoreId=null;recoverMissing=true;archiveInput.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))
    }) { Text("Recupera confronti mancanti da ZIP") }
    if(config) OutlinedButton(enabled=DictationHistory.keepHistory(c),onClick={restoreId=null;recoverMissing=false;archiveInput.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))}) {
        Text("Importa archivio ZIP dalla versione precedente")
    }
    }
    if(PlusArchive.warning.value.isNotEmpty()) Text(PlusArchive.warning.value)
    if(notice.isNotEmpty()) {
        Surface(color=if(success) androidx.compose.ui.graphics.Color(0xFF176B40) else MaterialTheme.colorScheme.errorContainer,
            modifier=Modifier.fillMaxWidth()) {
            Text(notice,modifier=Modifier.padding(12.dp),color=if(success) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onErrorContainer)
        }
    }
    if(tab==1) {
        val chosen=rows.firstOrNull{it.first==comparisonId}
        if(chosen==null) {
            LabPanel(c,rows)
            Text("Singole prove",style=MaterialTheme.typography.titleLarge)
            val nReceipts=rows.count{PlusArchive.exported(it.second)}
            if(nReceipts>0) TextButton(onClick={showReceipts=!showReceipts}) {Text((if(showReceipts)"Nascondi" else "Mostra")+" prove già esportate ($nReceipts)")}
            for((id,r) in rows.filter{PlusArchive.reviewed(it.second) && (showReceipts || !PlusArchive.exported(it.second))}) key(id) {
                val archived=PlusArchive.exported(r)
                OutlinedButton(onClick={comparisonId=id},modifier=Modifier.fillMaxWidth()) {
                    Text(DateFormat.getDateTimeInstance().format(Date(r.optLong("timeMs"))) +
                        (if(archived) " · già esportata" else " · "+r.optString("corrected").take(65)) + if(r.optBoolean("labExcluded")) " · esclusa" else "")
                }
            }
        } else {
            val (id,r)=chosen
            TextButton(onClick={comparisonId=null}){Text("Torna ai risultati")}
            key(id) {
                Text(DateFormat.getDateTimeInstance().format(Date(r.optLong("timeMs"))))
                ProcessingTime(r)
                val file=PlusArchive.audio(c,id)
                if(file.isFile) ReviewAudio(file.path,r.optInt("audioPosition")) { pos ->
                    PlusArchive.submit { if(PlusArchive.audio(c,id).exists()) PlusArchive.progress(c,id,pos) }
                }
                OutlinedButton(enabled=!busy&&!PlusLab.running.value,onClick={
                    busy=true
                    PlusArchive.submit {
                        val saved=runCatching{PlusArchive.read(c,id).let{PlusArchive.write(c,id,it.put("labExcluded",!it.optBoolean("labExcluded")));it}}.getOrNull()
                        scope.launch{
                            busy=false;success=saved!=null
                            notice=if(saved==null)"Modifica non riuscita" else if(saved.optBoolean("labExcluded"))"Esclusa dalle statistiche" else "Inclusa nelle statistiche"
                            if(saved!=null)rows=rows.map{if(it.first==id) id to saved else it}
                        }
                    }
                }){Text(if(r.optBoolean("labExcluded"))"Includi nelle statistiche" else "Escludi dalle statistiche")}
                if(!PlusArchive.exported(r)) OutlinedButton(enabled=!busy&&!PlusLab.running.value,onClick={reopen=id;comparisonId=null;tab=0}) {Text("Rivedi il mio riferimento")}
                if(PlusArchive.exported(r)) {
                    ReportTable(listOf(r),true)
                    Text("Testi e audio già rimossi dopo l’esportazione verificata. I numeri e i voti restano.")
                    OutlinedButton(enabled=!busy&&!PlusLab.running.value,onClick={restoreId=id;recoverMissing=false;archiveInput.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))}){Text("Riapri dal tuo ZIP")}
                } else if(PlusLab.eligible(r) && !PlusLab.pending(c,id,r)) {
                    LabRating(r,busy) { votes ->
                        busy=true
                        PlusArchive.submit {
                            val saved=runCatching{PlusArchive.rate(c,id,votes);PlusArchive.read(c,id)}.getOrNull()
                            scope.launch {
                                busy=false;success=saved!=null
                                notice=if(saved!=null)"Voti salvati" else "Voti non salvati"
                                if(saved!=null)rows=rows.map{if(it.first==id) id to saved else it}
                            }
                        }
                    }
                } else {
                    ReportTable(listOf(r),true)
                    SynopticComparison(r)
                }
            }
        }
        return
    }
    if(PlusLab.running.value) {
        Text(PlusLab.message.value)
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    if((tab==0 || tab==2) && unfinished>0) Text("Confronti in attesa: nessuna prova incompleta verrà esportata. Il confronto invia audio a OpenAI e Groq; limite stimato 0,10 USD per avvio.")
    if((tab==0 || tab==2) && unfinished>0) Button(enabled=!busy,onClick={
        PlusLab.launch(c,exportRows.filter{(id,r)->PlusLab.pending(c,id,r)}.map{it.first})
    },modifier=Modifier.fillMaxWidth()) { Text("Completa confronti in attesa ($unfinished)") }
    if(tab==0 && PlusLab.message.value.isNotBlank()) Text(PlusLab.message.value,style=MaterialTheme.typography.bodySmall)
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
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
    val toRate=unrated.firstOrNull()
    if(tab==0 && toRate!=null && reopen==null) {
        val (id,row)=toRate
        key(id) {
            Text("Voto facoltativo · "+unrated.size+" prove",style=MaterialTheme.typography.titleMedium)
            val file=PlusArchive.audio(c,id)
            if(file.isFile) ReviewAudio(file.path,row.optInt("audioPosition")) { pos ->
                PlusArchive.submit { if(PlusArchive.audio(c,id).exists()) PlusArchive.progress(c,id,pos) }
            }
            LabRating(row,busy) { votes ->
                busy=true;success=false
                PlusArchive.submit {
                    val saved=runCatching { PlusArchive.rate(c,id,votes);PlusArchive.read(c,id) }.getOrNull()
                    scope.launch {
                        busy=false;success=saved!=null
                        notice=if(saved!=null) "Prova pronta per lo ZIP." else "Voti non salvati. Riprova."
                        if(saved!=null) rows=rows.map{if(it.first==id) id to saved else it}
                    }
                }
            }
            TextButton(enabled=!busy,onClick={reopen=id}){Text("Modifica il mio testo di riferimento")}
            TextButton(enabled=!busy,onClick={deleteId=id;ask="Eliminare questa prova e il suo audio?"}) { Text("Elimina prova") }
        }
        return
    }
    if(tab==0) {
    val current=(exportRows+unselectedRows).firstOrNull{it.first==reopen}?:pendingRows.firstOrNull()
    if(current==null) Text("Nessuna prova da revisionare")
    if(current!=null) {
    val (id,entry)=current
    val already=PlusArchive.reviewed(entry)
    Text((if(already) "Già corretta · revisione volontaria · " else "Da revisionare · ")+DateFormat.getDateTimeInstance().format(Date(id.substringBefore('-').toLong())))
    key(id) {
        ProcessingTime(entry)
        val file=PlusArchive.audio(c,id)
        val positions=remember { mutableStateOf(entry.optInt("audioPosition")) }
        if(file.exists()) ReviewAudio(file.path,positions.value) { pos ->
            positions.value=pos
            PlusArchive.submit {
                if(PlusArchive.audio(c,id).exists()) PlusArchive.progress(c,id,pos)
            }
        }
        val proposal=entry.optString("labReference")
        val edit=if(draftKey==id) draftValue else if(already) entry.optString("corrected",entry.optString("result")) else proposal.ifBlank{entry.optString("result")}
        val note=if(noteKey==id)noteValue else entry.optString("reviewNote")
        val inLab=PlusArchive.requiresLab(entry) || (PlusArchive.week(c) && PlusLab.eligibleDraft(entry))
        val audioHere=inLab || if(audioKey==id)audioChoice else file.isFile && (if(already)PlusArchive.audioAllowed(entry) else false)
        val canAssist=PlusLab.eligibleDraft(entry)
        val needsAssist=canAssist && PlusLab.draftPending(entry,audioHere && file.isFile)
        fun save() {
            if(busy) return
            val value=edit;val comment=note;val voice=audioHere && file.isFile
            val intent=PlusLab.eligibleDraft(entry) && (inLab || entry.optBoolean("labIntent") || entry.has("labResults"))
            busy=true;success=false
            PlusArchive.submit {
                val saved=runCatching { PlusArchive.review(c,id,value,true,voice,true,comment,null,intent); PlusArchive.read(c,id) }.getOrNull()
                scope.launch {
                    busy=false
                    if(saved!=null) {
                        success=true;notice=if(PlusLab.pending(c,id,saved))"Correzione salvata. Confronto in attesa; non sarà esportata prima del completamento." else "Salvata e appresa. Prova pronta."
                        draftKey="";draftValue="";noteKey="";noteValue="";audioKey=""
                        rows=rows.map{if(it.first==id) id to saved else it}
                        reopen=null
                        if(already){comparisonId=id;tab=1}
                        android.widget.Toast.makeText(c,notice,android.widget.Toast.LENGTH_SHORT).show()
                    } else { success=false;notice="Salvataggio non riuscito. Riprova." }
                }
            }
        }
        if(inLab) {
            Text(if(file.isFile) "Audio incluso: confronto obbligatorio per il laboratorio." else "Audio mancante: prova bloccata. Recupera l’audio o elimina manualmente la prova.")
        } else if(file.isFile) Row {
            Checkbox(checked=audioHere,onCheckedChange={audioKey=id;audioChoice=it},enabled=!busy)
            Text("Includi audio nello ZIP e autorizza OpenAI e Groq per il confronto.")
        } else Text("Audio assente · confronto solo testuale")
        if(needsAssist) Button(enabled=!busy && (!inLab || file.isFile),onClick={PlusLab.prepare(c,id,audioHere && file.isFile)},modifier=Modifier.fillMaxWidth()){
            Text(if(proposal.isBlank())"Prepara confronto assistito" else "Completa confronto assistito")
        }
        if(proposal.isNotBlank() && edit!=proposal) OutlinedButton(enabled=!busy,onClick={draftKey=id;draftValue=proposal}){
            Text("Usa proposta ChatGPT")
        }
        SynopticComparison(entry,edit,{if(it.length<=500000){draftKey=id;draftValue=it}},!busy)
        OutlinedTextField(value=note,onValueChange={if(it.length<=8000){noteKey=id;noteValue=it}},
            label={Text("Note facoltative")},enabled=!busy,modifier=Modifier.fillMaxWidth(),minLines=2)
        Button(enabled=!busy && edit.isNotBlank(),onClick={save()},modifier=Modifier.fillMaxWidth()){
            Text(if(needsAssist && inLab)"Salva e metti in coda il confronto" else if(needsAssist)"Salva solo per lo ZIP" else "Conferma riferimento e salva")
        }
        TextButton(enabled=!busy,onClick={deleteId=id;ask="Eliminare questa prova e il suo audio?"}) { Text("Elimina prova") }
    }
    }
    }
    if(tab==2 && unselectedRows.isNotEmpty()) {
        var showOld by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick={showOld=!showOld}) { Text("Revisioni precedenti non incluse ("+unselectedRows.size+")") }
        if(showOld) for((id,r) in unselectedRows) key(id) {
            Text(r.optString("corrected").take(100))
            TextButton(enabled=!busy,onClick={reopen=id;tab=0}) { Text("Includi correzione già salvata") }
        }
    }
    if(tab==2 && exportRows.isEmpty() && unselectedRows.isEmpty()) Text("Nessuna prova pronta da esportare")
    if(tab==2 && exportRows.isNotEmpty()) {
        HorizontalDivider()
        Text(exportRows.size.toString()+" prove già corrette · "+exportRows.count{PlusArchive.audioAllowed(it.second) && PlusArchive.audio(c,it.first).isFile}+" con audio")
        if(unfinished>0) Text(unfinished.toString()+" confronti da completare. Le correzioni sono già conservate.")
        if(unrated.isNotEmpty()) Text("${unrated.size} confronti con voto facoltativo.")
        var showSaved by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick={showSaved=!showSaved}) { Text(if(showSaved) "Chiudi prove salvate" else "Prove salvate") }
        if(showSaved) for((id,r) in exportRows) key(id) {
            Text(r.optString("corrected").take(100))
            TextButton(enabled=!busy,onClick={reopen=id;tab=0}) { Text("Rivedi correzione") }
            if(PlusArchive.requiresLab(r)) Text(if(PlusArchive.audio(c,id).isFile) "Audio obbligatorio per il laboratorio" else "Audio mancante · prova bloccata")
            else if(PlusArchive.audio(c,id).isFile || PlusArchive.audioAllowed(r)) Row {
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
        Button(enabled=!busy && unfinished==0 && ready.isNotEmpty(),onClick={
            batch=ArrayList(ready.map{it.first})
            output.launch("laboratorio-dettature.zip")
        },modifier=Modifier.fillMaxWidth()) { Text("Esporta prove pronte ("+ready.size+")") }
    }

}

@Composable private fun LabRating(row:JSONObject,busy:Boolean,onSave:(Map<String,Int>)->Unit) {
    val modes=PlusLab.ratingModes(row)
    val stored=row.optJSONObject("labRatings")
    var offline by rememberSaveable { mutableStateOf(stored?.optInt("offline",-1)?:-1) }
    var hybrid by rememberSaveable { mutableStateOf(stored?.optInt("ibrida",-1)?:-1) }
    var online by rememberSaveable { mutableStateOf(stored?.optInt("online",-1)?:-1) }
    ReportTable(listOf(row),true)
    SynopticComparison(row)
    Text("Il tuo voto (facoltativo)",style=MaterialTheme.typography.titleMedium)
    for(mode in modes) {
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(PlusReport.label(mode),modifier=Modifier.weight(1f))
            when(mode) {
                "offline"->VoteChoice(offline,busy){offline=it}
                "ibrida"->VoteChoice(hybrid,busy){hybrid=it}
                else->VoteChoice(online,busy){online=it}
            }
        }
    }
    TextButton(enabled=!busy,onClick={onSave(emptyMap())}) { Text("Continua senza votare") }
    val votes=mapOf("offline" to offline,"ibrida" to hybrid,"online" to online).filterKeys{it in modes}
    Button(enabled=!busy && votes.isNotEmpty() && votes.values.all{it in 0..10},onClick={onSave(votes)},modifier=Modifier.fillMaxWidth()) {Text("Salva voti")}
}
@Composable private fun VoteChoice(vote:Int,busy:Boolean,onVote:(Int)->Unit) {
    var open by remember{mutableStateOf(false)}
    Box {
        OutlinedButton(enabled=!busy,onClick={open=true}) {Text(if(vote in 0..10) "Voto $vote/10 · modifica" else "Scegli voto da 0 a 10")}
        DropdownMenu(expanded=open,onDismissRequest={open=false}) {
            for(i in 0..10) DropdownMenuItem(text={Text("$i/10")},onClick={onVote(i);open=false})
        }
    }
}

@Composable private fun ReviewAudio(path:String,initial:Int,onPosition:(Int)->Unit) {
    var player by remember(path){mutableStateOf<MediaPlayer?>(null)}
    var playing by remember(path){mutableStateOf(false)}
    var duration by remember(path){mutableStateOf(0)}
    var position by rememberSaveable(path){mutableStateOf(initial)}
    var seeking by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    val store by rememberUpdatedState(onPosition)
    DisposableEffect(path) {
        val p=MediaPlayer()
        runCatching {
            p.setDataSource(path); p.prepare()
            duration=p.duration
            position=position.coerceIn(0,duration)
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
