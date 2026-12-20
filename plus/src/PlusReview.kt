package com.voicerewriter

import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import java.text.DateFormat
import java.util.Date

@Composable internal fun PlusReview() {
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    val tick=PlusArchive.refresh.value
    var notice by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var include by rememberSaveable { mutableStateOf(false) }
    var single by rememberSaveable { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf("") }
    var ids by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(tick) { ids=withContext(Dispatchers.IO) { PlusArchive.ids(c) } }
    val output=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if(uri!=null) {
            val one=single
            val voice=include
            notice="Esportazione in corso…"
            PlusArchive.submit {
                val ok=runCatching { PlusArchive.export(c,uri,voice,one) }.isSuccess
                scope.launch { notice=if(ok) "ZIP salvato" else "Esportazione fallita. Scarta lo ZIP incompleto." }
            }
        }
    }
    val input=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            preview=runCatching {
                withContext(Dispatchers.IO) {
                    checkNotNull(c.contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
                        val b=CharArray(65537)
                        var n=0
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
    Text("Regole italiane · "+pack.version,style=MaterialTheme.typography.titleMedium)
    Text("Sostituzioni esatte, maiuscole comprese. Si applicano prima di formare i paragrafi. Escluse modalità originale e codice.")
    OutlinedButton(onClick={ input.launch(arrayOf("*/*")) }) { Text("Importa regole JSON") }
    if(PlusRules.hasPrevious(c)) OutlinedButton(onClick={ PlusRules.rollback(c); PlusArchive.refresh.value++ }) { Text("Torna alle regole precedenti") }
    if(preview.isNotEmpty()) {
        val pending=remember(preview){ PlusRules.parse(preview) }
        Text("Anteprima "+pending.version+" · sostituisce tutte le regole esterne")
        Text(pending.pairs.joinToString("\n") { (a,b) -> a.replace("\n","↵")+" → "+b.replace("\n","↵") })
        Button(onClick={
            notice=runCatching { PlusRules.install(c,preview); "Regole attivate" }.getOrDefault("File identico o errore di salvataggio")
            preview=""; PlusArchive.refresh.value++
        }) { Text("Attiva queste regole") }
        TextButton(onClick={ preview="" }) { Text("Annulla") }
    }
    HorizontalDivider()
    Text("Archivio · "+ids.size+" prove",style=MaterialTheme.typography.titleMedium)
    val mode=PlusArchive.mode(c)
    Text("Salva le dettature confermate dalla bolla su questo telefono, fuori dal backup. Audio separato dalla cronologia, senza scadenza. A 1.000 prove o 512 MiB la raccolta si ferma. Disattivare la cronologia cancella anche l’archivio.")
    if(!DictationHistory.keepHistory(c)) Text("Per archiviare attiva la cronologia.")
    else listOf("Raccolta spenta","Solo testo","Testo e audio").forEachIndexed { i,label ->
        OutlinedButton(enabled=i!=mode,onClick={ PlusArchive.configure(c,i) }) { Text(if(i==mode) "$label · selezionato" else label) }
    }
    if(PlusArchive.warning.value.isNotEmpty()) Text(PlusArchive.warning.value)
    if(notice.isNotEmpty()) Text(notice)
    if(ids.isEmpty()) return
    val id=selected?.takeIf { it in ids } ?: ids.first()
    val index=ids.indexOf(id)
    Text("Prova "+(index+1)+" di "+ids.size+" · "+DateFormat.getDateTimeInstance().format(Date(id.substringBefore('-').toLong())))
    @Composable fun nav(label:String,target:Int) {
        TextButton(enabled=target in ids.indices,onClick={ selected=ids[target] }) { Text(label) }
    }
    androidx.compose.foundation.layout.Row { nav("Più recente",index-1); nav("Più vecchia",index+1) }
    key(id) {
        val entry=remember(tick){ runCatching { PlusArchive.read(c,id) }.getOrNull() }
        val file=PlusArchive.audio(c,id)
        var player by remember { mutableStateOf<MediaPlayer?>(null) }
        DisposableEffect(Unit) { onDispose { player?.release() } }
        if(file.exists()) Button(onClick={
            if(player!=null) { player?.release(); player=null }
            else {
                val p=MediaPlayer()
                runCatching {
                    p.setDataSource(file.path)
                    p.setOnCompletionListener { it.release(); player=null }
                    p.prepare(); p.start(); player=p
                }.onFailure { p.release(); notice="Audio non disponibile" }
            }
        }) { Text(if(player==null) "Riascolta" else "Ferma") }
        if(entry!=null) {
            Text(entry.optString("profile")+" · regole "+entry.optString("rules"))
            listOf("raw" to "Trascrizione","vocab" to "Dizionario","candidate" to "Proposta","result" to "Risultato").forEach { (k,label) ->
                if(entry.has(k)) { Text(label,style=MaterialTheme.typography.labelLarge); Text(entry.getString(k)) }
            }
            Text(entry.optString("status")+" · "+entry.optString("delivery"))
            var edit by remember { mutableStateOf(entry.optString("corrected",entry.getString("result"))) }
            OutlinedTextField(value=edit,onValueChange={edit=it},label={Text("Come lo volevi")},minLines=3)
            Button(enabled=edit.isNotBlank(),onClick={
                val value=edit
                PlusArchive.submit {
                    PlusArchive.write(c,id,PlusArchive.read(c,id).put("corrected",value))
                    scope.launch { notice="Correzione salvata nell’archivio" }
                }
            }) { Text("Salva correzione") }
            if(entry.has("corrected") && edit==entry.getString("corrected") && !entry.has("learned") && edit!=entry.getString("result")) {
                Text("Facoltativo. La memoria dello stile è separata dall’archivio e può inviare esempi al Polish cloud se lo usi.")
                OutlinedButton(onClick={
                    PlusArchive.submit {
                        val row=PlusArchive.read(c,id)
                        if(!row.has("learned")) {
                            CorrectionCorpus.record(c.applicationContext,CorrectionSample(System.currentTimeMillis(),row.getString("category"),row.getString("result"),row.getString("corrected"),true))
                            PlusArchive.write(c,id,row.put("learned",true))
                        }
                    }
                }) { Text("Usa nella memoria dello stile") }
            }
            if(entry.has("learned")) Text("Esempio inviato alla memoria dello stile")
        }
        TextButton(onClick={ ask="Eliminare questa prova e il suo audio?" }) { Text("Elimina prova") }
    }
    Text("Lo ZIP non è cifrato. Controlla i dati personali prima di condividerlo. Sono incluse solo le correzioni salvate.")
    androidx.compose.foundation.layout.Row {
        Checkbox(checked=include,onCheckedChange={include=it})
        Text("Includi audio nello ZIP")
    }
    OutlinedButton(onClick={ single=id; output.launch("prova-$id.zip") }) { Text("Esporta questa prova") }
    OutlinedButton(onClick={ single=null; output.launch("archivio-dettature.zip") }) { Text("Esporta archivio") }
    TextButton(onClick={ ask="Cancellare tutto l’archivio e fermare la raccolta?" }) { Text("Svuota archivio") }
    if(ask.isNotEmpty()) AlertDialog(onDismissRequest={ask=""},title={Text(ask)},confirmButton={
        TextButton(onClick={
            when {
                ask.startsWith("Ripristinare") -> { PlusRules.rollback(c); PlusArchive.refresh.value++ }
                ask.startsWith("Eliminare") -> PlusArchive.submit { PlusArchive.delete(c,id) }
                else -> PlusArchive.clear(c)
            }
            ask=""
        }) { Text("Conferma") }
    },dismissButton={ TextButton(onClick={ask=""}) { Text("Annulla") } })
}
