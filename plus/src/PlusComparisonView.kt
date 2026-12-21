package com.voicerewriter

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable internal fun ReportTable(rows:List<JSONObject>,single:Boolean=false) {
    val report by produceState<PlusReport.Report?>(null,rows,single) {
        value=withContext(Dispatchers.Default){PlusReport.make(rows,single)}
    }
    val r=report
    if(r==null) { LinearProgressIndicator(Modifier.fillMaxWidth());return }
    if(r.columns.isEmpty()) Text("In attesa di confronti sullo stesso testo.")
    else {
        Text(if(single) "Differenze rispetto alla tua correzione" else "Risultati complessivi",style=MaterialTheme.typography.titleLarge)
        if(r.columns.size>1) Text((if(r.winners.size==1)"Più fedele: " else "Parità: ")+r.winners.joinToString(" e "){PlusReport.label(it)},color=MaterialTheme.colorScheme.primary)
        Text("${r.count} " +(if(r.count==1)"brano" else "brani")+" · ${r.words} parole di riferimento. Meno differenze è meglio.",style=MaterialTheme.typography.bodySmall)
        @Composable fun Line(title:String,values:List<String>,strong:Boolean=false) {
            Row(Modifier.fillMaxWidth().padding(vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(title,Modifier.weight(1.5f),style=if(strong)MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall)
                values.forEach { Text(it,Modifier.weight(1f),style=if(strong)MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,textAlign=androidx.compose.ui.text.style.TextAlign.Center) }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(8.dp)) {
                Line("Differenze",r.columns.map{PlusReport.label(it.mode)},true)
                HorizontalDivider()
                Line("Parole",r.columns.map{it.lexical.toString()})
                Line("Punteggiatura",r.columns.map{it.punctuation.toString()})
                Line("Maiuscole",r.columns.map{it.casing.toString()})
                Line("A capo",r.columns.map{it.breaks.toString()})
                HorizontalDivider()
                Line("Totale",r.columns.map{it.total.toString()},true)
                Line("Voto /10",r.columns.map{it.vote})
            }
        }
        if(r.voted>0) Text("Voti su ${r.voted} brani comuni, separati dal risultato oggettivo.",style=MaterialTheme.typography.bodySmall)
        if(r.excluded>0) Text("${r.excluded} altri brani fuori dal confronto comune (incompleti o troppo lunghi).",style=MaterialTheme.typography.bodySmall)
        if("online" !in r.modes)Text("Online non disponibile nel confronto comune.",style=MaterialTheme.typography.bodySmall)
    }
    val cost=PlusReport.cost(rows)
    Text("Spesa stimata (centesimi di dollaro)",style=MaterialTheme.typography.titleMedium)
    Text("Offline: 0 · Ibrido: "+PlusReport.cents(cost.hybrid)+" · Online: "+PlusReport.cents(cost.online))
    Text("Totale: "+PlusReport.cents(cost.total)+" · stima, non fattura.",style=MaterialTheme.typography.bodySmall)
}

@Composable internal fun SynopticComparison(row:JSONObject) {
    val reference=row.optString("corrected")
    val variants=remember(row) { PlusLab.ratingModes(row).associateWith { mode ->
        if(mode=="offline")row.optString("result") else row.optJSONObject("labResults")?.optString(mode).orEmpty()
    } }
    val passages by produceState<List<PlusComparison.Passage>?>(null,row) {
        value=withContext(Dispatchers.Default){PlusComparison.passages(reference,variants)}
    }
    val wide=LocalConfiguration.current.screenWidthDp>=600
    var selected by rememberSaveable {mutableStateOf("offline")}
    val visible=if(wide)variants.keys.toList() else listOf(selected.takeIf{it in variants}?:variants.keys.firstOrNull().orEmpty()).filter{it in variants}
    Text("Confronto dei testi",style=MaterialTheme.typography.titleLarge)
    Text(if(wide)"Leggi lo stesso passaggio nelle tre versioni; scorrono insieme." else "Ruota il telefono per vedere le tre versioni affiancate.",style=MaterialTheme.typography.bodySmall)
    if(!wide && variants.isNotEmpty()) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        for(mode in variants.keys) {
            FilterChip(selected==mode,onClick={selected=mode},label={Text(PlusReport.label(mode))},modifier=Modifier.weight(1f))
        }
    }
    val diffBg=MaterialTheme.colorScheme.errorContainer
    val diffFg=MaterialTheme.colorScheme.onErrorContainer
    Text("Evidenziato = diverso dal riferimento; barrato = parte mancante.",style=MaterialTheme.typography.bodySmall)
    val blocks=passages
    if(blocks==null) {
        Text("Il tuo testo · riferimento 10/10",style=MaterialTheme.typography.titleMedium)
        Text(reference)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            for(mode in visible) Column(Modifier.weight(1f)) {
                Text(PlusReport.label(mode),style=MaterialTheme.typography.labelLarge)
                Text(variants.getValue(mode))
            }
        }
    } else for(block in blocks) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Il tuo testo · riferimento",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                Text(block.reference.trim(),style=MaterialTheme.typography.bodyMedium)
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    for(mode in visible) Column(Modifier.weight(1f)) {
                        Text(PlusReport.label(mode),style=MaterialTheme.typography.labelLarge)
                        val marked=buildAnnotatedString {
                            for(part in block.variants[mode].orEmpty()) {
                                if(part.change==null)append(part.text)
                                else withStyle(SpanStyle(background=diffBg,color=diffFg,
                                    textDecoration=if(part.missing)TextDecoration.LineThrough else TextDecoration.Underline)) {
                                    if(part.change==3)append(" ↵ ")
                                    append(part.text)
                                }
                            }
                        }
                        Text(marked,style=MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
    if("online" !in variants)Text("Online non disponibile per questa prova.")
}
