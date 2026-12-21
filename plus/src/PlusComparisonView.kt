package com.voicerewriter

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.TextStyle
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
        Text("Grammatica: "+r.grammarCount+" brani comuni · "+(if(r.grammarVersion==4) "verifica IA e regole locali" else if(r.grammarVersion==3) "verifica ChatGPT indipendente" else "controllo grammaticale locale")+". Meno criticità è meglio; zero non certifica un testo perfetto. — = non valutato.",style=MaterialTheme.typography.bodySmall)
        if(r.voted>0) Text("Voti su ${r.voted} brani comuni, separati dal risultato oggettivo.",style=MaterialTheme.typography.bodySmall)
        if(r.excluded>0) Text("${r.excluded} altri brani fuori dal confronto comune (incompleti o troppo lunghi).",style=MaterialTheme.typography.bodySmall)
        if("online" !in r.modes)Text("Online non disponibile nel confronto comune.",style=MaterialTheme.typography.bodySmall)
    }
    if(r.voluntaryExcluded>0) Text(r.voluntaryExcluded.toString()+" prove escluse dalle statistiche su tua scelta.",style=MaterialTheme.typography.bodySmall)
    val cost=PlusReport.cost(rows)
    Text("Spesa stimata (centesimi di dollaro)",style=MaterialTheme.typography.titleMedium)
    Text("Offline: 0 · Ibrido: "+PlusReport.cents(cost.hybrid)+" · Online: "+PlusReport.cents(cost.online))
    Text("Riferimento e verifica: "+PlusReport.cents(cost.assistance))
    Text("Totale: "+PlusReport.cents(cost.total)+" · stima, non fattura.",style=MaterialTheme.typography.bodySmall)
}

@Composable internal fun SynopticComparison(row:JSONObject,referenceOverride:String?=null,onEdit:((String)->Unit)?=null,enabled:Boolean=true) {
    val reference=referenceOverride?:row.optString("corrected",row.optString("labReference",row.optString("result")))
    val variants=remember(row){PlusGrammarAudit.candidates(row)}
    data class Comparison(val reference:String,val passages:List<PlusComparison.Passage>?,val scores:Map<String,PlusLab.Score?>)
    val calculated by produceState<Comparison?>(null,reference,variants) {
        value=withContext(Dispatchers.Default){Comparison(reference,PlusComparison.passages(reference,variants),variants.mapValues{PlusLab.score(it.value,reference)})}
    }
    val comparison=calculated?.takeIf{it.reference==reference}
    var font by rememberSaveable {mutableStateOf(17)}
    Text("Quattro testi a confronto",style=MaterialTheme.typography.titleLarge)
    Text("Ruota il telefono o scorri lateralmente. Il riferimento si può correggere prima di salvare; le differenze si aggiornano senza nuove chiamate API.",style=MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled=font>14,onClick={font-=1}){Text("A−")}
        Text("$font",modifier=Modifier.padding(top=12.dp))
        OutlinedButton(enabled=font<26,onClick={font+=1}){Text("A+")}
    }
    val backgrounds=listOf(Color(0xFFFFDAD6),Color(0xFFFFE6B7),Color(0xFFDCEAFF),Color(0xFFE9D9F9))
    val diffFg=Color(0xFF211C1A)
    Text("Rosso: parole · ambra: segni · blu: maiuscole · viola: a capo. Barrato: parte mancante. Verde: correzioni grammaticali suggerite.",style=MaterialTheme.typography.bodySmall)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width=((maxWidth-24.dp)/4).coerceAtLeast(168.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Card(Modifier.width(width)) {
                Column(Modifier.padding(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("Riferimento",style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)
                    Text(if(onEdit==null && PlusArchive.reviewed(row)) "Tua revisione salvata" else when(row.optString("labReferenceSource")){
                        "audio"->"Proposta OpenAI da audio"
                        "testo"->"Proposta dal testo (senza audio)"
                        else->"Bozza dalla trascrizione offline"
                    },style=MaterialTheme.typography.bodySmall)
                    if(onEdit!=null) OutlinedTextField(value=reference,onValueChange=onEdit,enabled=enabled,
                        modifier=Modifier.fillMaxWidth(),textStyle=TextStyle(fontSize=font.sp,lineHeight=(font*1.35).sp),minLines=6)
                    else SelectionContainer{Text(reference,fontSize=font.sp,lineHeight=(font*1.35).sp)}
                }
            }
            for(mode in PlusLab.modes) Card(Modifier.width(width)) {
                Column(Modifier.padding(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(PlusReport.label(mode),style=MaterialTheme.typography.titleMedium)
                    val candidate=variants[mode]
                    if(candidate==null)Text("Non disponibile",style=MaterialTheme.typography.bodySmall)
                    else {
                        val score=comparison?.scores?.get(mode)
                        Text(if(score==null)if(comparison==null)"Calcolo…" else "Confronto non disponibile" else "${score.edits} differenze",style=MaterialTheme.typography.labelLarge)
                        if(score!=null)Text("Parole ${score.lexical} · Segni ${score.punctuation} · Maiuscole ${score.casing} · A capo ${score.breaks}",style=MaterialTheme.typography.bodySmall)
                        val blocks=comparison?.passages
                        val marked=buildAnnotatedString {
                            if(blocks==null)append(candidate)
                            else for(block in blocks) for(part in block.variants[mode].orEmpty()) {
                                if(part.change==null)append(part.text)
                                else withStyle(SpanStyle(background=backgrounds[part.change!!],color=diffFg,
                                    textDecoration=if(part.missing)TextDecoration.LineThrough else TextDecoration.Underline)) {
                                    if(part.change==3)append(" ↵ ")
                                    append(part.text)
                                }
                            }
                        }
                        SelectionContainer{Text(marked,fontSize=font.sp,lineHeight=(font*1.35).sp)}
                        HorizontalDivider()
                        val findings=PlusGrammarAudit.findings(row,mode)
                        if(findings==null) Text("Verifica ChatGPT non disponibile",style=MaterialTheme.typography.bodySmall)
                        else {
                            Text("Grammatica · ${findings.length()} criticità",style=MaterialTheme.typography.labelLarge)
                            for(i in 0 until findings.length()) {
                                val issue=findings.getJSONObject(i)
                                Text(issue.optString("original"),color=MaterialTheme.colorScheme.error)
                                Surface(color=Color(0xFFD7F0D8),contentColor=Color(0xFF183D1C),modifier=Modifier.fillMaxWidth()){
                                    Text(issue.optString("correction"),modifier=Modifier.padding(4.dp))
                                }
                                Text(issue.optString("reason"),style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun ProcessingTime(row:JSONObject) {
    val ms=row.optLong("processingMs",-1)
    if(ms>=0) Text("Risposta dopo la registrazione: "+String.format(java.util.Locale.ITALY,"%.2f",ms/1000.0)+" s",style=MaterialTheme.typography.bodySmall)
}
