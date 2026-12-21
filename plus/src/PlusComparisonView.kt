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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable internal fun ReportTable(rows:List<JSONObject>,single:Boolean=false) {
    val cohorts=rows.filter{PlusArchive.reviewed(it)}.groupBy{it.optInt("labRevision",10)}
    if(!single && cohorts.size>1) {
        for((revision,group) in cohorts.toSortedMap(compareByDescending{it})) {
            Text("Versione $revision",style=MaterialTheme.typography.titleMedium)
            ReportSection(group,false)
        }
        Text("Spesa totale stimata: "+PlusReport.cents(PlusReport.cost(rows).total)+" centesimi di dollaro.",style=MaterialTheme.typography.bodySmall)
    } else ReportSection(rows,single)
}

@Composable private fun ReportSection(rows:List<JSONObject>,single:Boolean) {
    val report by produceState<PlusReport.Report?>(null,rows,single) {
        value=withContext(Dispatchers.Default){PlusReport.make(rows,single)}
    }
    val r=report
    if(r==null) { LinearProgressIndicator(Modifier.fillMaxWidth());return }
    if(r.columns.isEmpty()) Text("In attesa di confronti sullo stesso testo.")
    else {
        Text(if(single) "Differenze rispetto alla tua correzione" else "Distanza dal riferimento",style=MaterialTheme.typography.titleLarge)
        if(r.columns.size>1) Text((if(r.winners.size==1)"Più vicino al riferimento: " else "Parità: ")+r.winners.joinToString(" e "){PlusReport.label(it)},color=MaterialTheme.colorScheme.primary)
        Text("${r.count} " +(if(r.count==1)"brano" else "brani")+" · ${r.words} parole di riferimento. Meno differenze significa maggiore aderenza, non necessariamente migliore grammatica.",style=MaterialTheme.typography.bodySmall)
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
                HorizontalDivider()
                Line("GRAMMATICA",r.columns.map{PlusReport.label(it.mode)},true)
                Line("Criticità",r.columns.map{if(it.grammarWords>0)it.grammarErrors.toString() else "—"})
                Line("Per 100 parole",r.columns.map{it.grammarRate},true)
                Line("Parole valutate",r.columns.map{if(it.grammarWords>0)it.grammarWords.toString() else "—"})
            }
        }
        Text("Grammatica: "+r.grammarCount+" brani comuni, controllo locale di concordanze, congiuntivi e articoli. Meno criticità è meglio; zero non certifica un testo perfetto. — = non valutato.",style=MaterialTheme.typography.bodySmall)
        if(r.voted>0) Text("Voti su ${r.voted} brani comuni, separati dal risultato oggettivo.",style=MaterialTheme.typography.bodySmall)
        if(r.excluded>0) Text("${r.excluded} altri brani fuori dal confronto comune (incompleti o troppo lunghi).",style=MaterialTheme.typography.bodySmall)
        if("online" !in r.modes)Text("Online non disponibile nel confronto comune.",style=MaterialTheme.typography.bodySmall)
    }
    if(r.voluntaryExcluded>0) Text(r.voluntaryExcluded.toString()+" prove escluse dalle statistiche su tua scelta.",style=MaterialTheme.typography.bodySmall)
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
    var font by rememberSaveable { mutableStateOf(17) }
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
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled=font>14,onClick={font-=1}){Text("A−")}
        Text("$font",modifier=Modifier.padding(top=12.dp))
        OutlinedButton(enabled=font<26,onClick={font+=1}){Text("A+")}
    }
    val backgrounds=listOf(Color(0xFFFFDAD6),Color(0xFFFFE6B7),Color(0xFFDCEAFF),Color(0xFFE9D9F9))
    val diffFg=Color(0xFF211C1A)
    Text("Rosso: parole · ambra: segni · blu: maiuscole · viola: a capo. Barrato: parte mancante.",style=MaterialTheme.typography.bodySmall)
    val blocks=passages
    if(blocks==null) {
        Text("Il tuo testo · riferimento 10/10",style=MaterialTheme.typography.titleMedium)
        Text(reference,fontSize=font.sp,lineHeight=(font*1.35).sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            for(mode in visible) Column(Modifier.weight(1f)) {
                Text(PlusReport.label(mode),style=MaterialTheme.typography.labelLarge)
                Text(variants.getValue(mode),fontSize=font.sp,lineHeight=(font*1.35).sp)
            }
        }
    } else for(block in blocks) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Il tuo testo · riferimento",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                Text(block.reference.trim(),fontSize=font.sp,lineHeight=(font*1.35).sp)
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    for(mode in visible) Column(Modifier.weight(1f)) {
                        Text(PlusReport.label(mode),style=MaterialTheme.typography.labelLarge)
                        val marked=buildAnnotatedString {
                            for(part in block.variants[mode].orEmpty()) {
                                if(part.change==null)append(part.text)
                                else withStyle(SpanStyle(background=backgrounds[part.change!!],color=diffFg,
                                    textDecoration=if(part.missing)TextDecoration.LineThrough else TextDecoration.Underline)) {
                                    if(part.change==3)append(" ↵ ")
                                    append(part.text)
                                }
                            }
                        }
                        Text(marked,fontSize=font.sp,lineHeight=(font*1.35).sp)
                    }
                }
            }
        }
    }
    if("online" !in variants)Text("Online non disponibile per questa prova.")
}
