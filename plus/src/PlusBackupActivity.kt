package com.voicerewriter

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.voicerewriter.ui.OpenWisprTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Explicit document picker or original app share target. Never imports silently. */
class PlusBackupActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OpenWisprTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Screen()
                }
            }
        }
    }

    private fun readBounded(stream: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            total += n
            require(total <= PlusBackupCodec.MAX_BYTES) { "File troppo grande" }
            output.write(buffer, 0, n)
        }
        return output.toString("UTF-8")
    }

    private suspend fun readDocument(uri: Uri): String = withContext(Dispatchers.IO) {
        require(uri.scheme == "content") { "Documento non supportato" }
        contentResolver.openInputStream(uri)?.use { readBounded(it) } ?: error("Documento non disponibile")
    }

    @Suppress("DEPRECATION")
    @Composable
    private fun Screen() {
        val scope = rememberCoroutineScope()
        val repo = remember { PlusBackupRepository(applicationContext) }
        var busy by remember { mutableStateOf(false) }
        var status by remember { mutableStateOf("") }
        var pending by remember { mutableStateOf<PlusBackupCodec.Data?>(null) }
        var restoreSettings by remember { mutableStateOf(true) }
        var recoverWords by remember { mutableStateOf(false) }
        var words by remember { mutableStateOf("") }

        suspend fun prepare(text: String) {
            pending = withContext(Dispatchers.Default) { PlusBackupCodec.decode(text) }
            restoreSettings = true
            recoverWords = false
            status = "Controlla il contenuto e conferma l'importazione."
        }

        fun run(action: suspend () -> Unit) {
            if (busy) return
            busy = true
            status = ""
            scope.launch {
                try { action() }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) {
                    status = "Operazione non riuscita. Controlla che il file sia valido e riprova."
                } finally { busy = false }
            }
        }

        val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) run {
                val text = repo.export()
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri, "wt")?.use {
                        it.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("Documento non scrivibile")
                }
                status = "Backup salvato. Conservalo in un luogo privato."
            }
        }
        val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                pending = null
                run { prepare(readDocument(uri)) }
            }
        }

        LaunchedEffect(Unit) {
            if (intent.action == Intent.ACTION_SEND) {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (!text.isNullOrBlank() || uri != null) run {
                    prepare(if (!text.isNullOrBlank()) text else readDocument(uri!!))
                }
            }
        }

        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Backup e ripristino", style = MaterialTheme.typography.titleLarge)
            Text("Salva dizionario, alias, memoria dello stile, istruzioni, motori, bolla e preferenze di privacy. Il file non è cifrato: può contenere testi personali e indirizzi dei server. Non include chiavi API, URL con credenziali, registrazioni audio o modelli scaricati.",
                style = MaterialTheme.typography.bodyMedium)
            Button(onClick = {
                save.launch("OpenWispr-Plus-backup-" + SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.ROOT).format(Date()) + ".json")
            }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Crea backup completo") }
            OutlinedButton(onClick = { open.launch(arrayOf("*/*")) }, enabled = !busy,
                modifier = Modifier.fillMaxWidth()) { Text("Importa backup o memoria stile") }
            Text("Dall'app originale: What it has learned → Style memory → Export → scegli Importa in OpenWispr Plus. Se hai un file JSONL, aprilo qui.", style = MaterialTheme.typography.bodySmall)
            Divider()
            Text("Importa nomi e parole", style = MaterialTheme.typography.titleMedium)
            Text("Incolla un nome per riga. Facoltativo: nome | alias1, alias2 | espansione. Puoi importare la rubrica dalla schermata precedente.")
            OutlinedTextField(value = words, onValueChange = { words = it }, enabled = !busy,
                minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth(),
                label = { Text("Nomi, termini o abbreviazioni") })
            OutlinedButton(onClick = {
                pending = null
                run {
                    pending = withContext(Dispatchers.Default) { PlusBackupCodec.parseWordList(words) }
                    status = "Controlla il contenuto e conferma l'importazione."
                }
            }, enabled = !busy && words.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Prepara elenco") }

            pending?.let { data ->
                Divider()
                Text("Conferma importazione", style = MaterialTheme.typography.titleMedium)
                Text("${data.vocab.size} voci del dizionario · ${data.samples.size} esempi · ${data.tones.size} istruzioni")
                Text("Le voci e gli esempi vengono uniti ai dati esistenti, senza duplicati. Le istruzioni importate sostituiscono quelle della stessa categoria.")
                if (data.settings != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = restoreSettings, onCheckedChange = { restoreSettings = it }, enabled = !busy)
                    Text("Ripristina anche le impostazioni, compresi gli indirizzi compatibili dei server. Le chiavi API non sono importate; se cambia server può essere necessario reinserirle. I permessi Android restano da concedere.")
                }
                if (data.legacy) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = recoverWords, onCheckedChange = { recoverWords = it }, enabled = !busy)
                    Text("Ricostruisci anche le correzioni di singole parole (approssimativo; da controllare nel dizionario).")
                }
                Button(onClick = {
                    run {
                        val result = repo.restore(data, restoreSettings, recoverWords)
                        pending = null
                        words = ""
                        setResult(RESULT_OK)
                        status = "Importazione riuscita. Totale: ${result.words} voci, ${result.samples} esempi e ${result.tones} istruzioni."
                    }
                }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Importa e unisci") }
                OutlinedButton(onClick = { pending = null; status = "" }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth()) { Text("Annulla") }
            }
            if (busy) Text("Operazione in corso…")
            if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.primary)
            OutlinedButton(onClick = { finish() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Indietro") }
        }
    }
}
