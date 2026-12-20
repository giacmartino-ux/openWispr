package com.voicerewriter

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.voicerewriter.ui.OpenWisprTheme
import kotlinx.coroutines.delay

/** One opt-in take, in RAM only. No credentials, host field contents, persistent log, or audio. */
internal object PlusDiagnostics {
    data class Sample(val raw: String, val vocab: String, val candidate: String?,
        val status: String, val result: String, val delivery: String, val profile: String)
    var sample by mutableStateOf<Sample?>(null)
        private set
    var armed by mutableStateOf(false)
        private set
    private var expires = 0L
    private var generation = 0L
    private const val TTL = 15 * 60 * 1000L
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private val purge = Runnable { clear() }
    fun clear() {
        generation++
        expires = 0L
        armed = false
        sample = null
        handler.removeCallbacks(purge)
    }
    fun arm() {
        clear()
        armed = true
        expires = SystemClock.elapsedRealtime() + TTL
        handler.postDelayed(purge, TTL)
    }
    fun expire() {
        if (expires > 0L && SystemClock.elapsedRealtime() >= expires) clear()
    }
    fun begin(): Long {
        expire()
        return if (armed) generation else -1
    }
    fun save(ticket: Long, raw: String, vocab: String, candidate: String?, status: String,
             result: String, profile: String, delivery: String) {
        expire()
        if (!armed || generation != ticket) return
        armed = false
        sample = Sample(raw, vocab, candidate, status, result, delivery, profile)
    }
    fun delivered(text: String, via: String) {
        expire()
        PlusArchive.delivered(text, via)
        val current = sample ?: return
        if (current.result == text && current.delivery == PENDING) sample = current.copy(delivery = via)
    }
    const val PENDING = "In attesa di conferma dall’app di destinazione"
}

class PlusDiagnosticsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // User explicitly permits screenshots of the diagnostic review.
        setContent {
            OpenWisprTheme {
                LaunchedEffect(Unit) { while (true) { PlusDiagnostics.expire(); delay(1000L) } }
                val sample = PlusDiagnostics.sample
                Surface(Modifier.fillMaxSize()) {
                    SelectionContainer { Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Diagnostica dettatura", style = MaterialTheme.typography.headlineSmall)
                        PlusReview()
                        HorizontalDivider()
                        var temporary by remember { mutableStateOf(false) }
                        TextButton(onClick = { temporary = !temporary }) { Text(if (temporary) "Nascondi prova temporanea" else "Prova temporanea") }
                        if (temporary) {
                        Text("Prova temporanea. Il confronto resta in memoria per 15 minuti dall’attivazione. Se la raccolta è attiva resta anche in archivio. Cronologia e motori seguono le tue impostazioni.")
                        if (sample == null && !PlusDiagnostics.armed) {
                            Button(onClick = { PlusDiagnostics.arm() }) { Text("Registra il confronto della prossima dettatura") }
                        } else {
                            OutlinedButton(onClick = { PlusDiagnostics.clear() }) {
                                Text(if (sample == null) "Annulla prova" else "Cancella confronto")
                            }
                        }
                        if (PlusDiagnostics.armed) Text("Pronto. Torna alla tua app, detta con la bolla e riapri questa pagina.")
                        if (sample != null) {
                            Text(sample.profile, style = MaterialTheme.typography.labelLarge)
                            StageText("Trascrizione originale", sample.raw)
                            if (sample.vocab != sample.raw) StageText("Dopo il dizionario", sample.vocab)
                            Text(sample.status, style = MaterialTheme.typography.titleSmall)
                            sample.candidate?.let { StageText("Proposta del Polish", it) }
                            StageText("Testo finale", sample.result)
                            Text(sample.delivery)
                            Text("La conferma riguarda la richiesta di inserimento. Eventuali modifiche successive dell’altra app non sono visibili qui.", style = MaterialTheme.typography.bodySmall)
                        }
                        }
                        TextButton(onClick = { finish() }) { Text("Indietro") }
                    } }
                }
            }
        }
    }

    @Composable private fun StageText(label: String, value: String) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        SelectionContainer { Text(value.ifBlank { "Solo a capo" }) }
        HorizontalDivider()
    }
}

