# OpenWispr Plus — overlay aggiornabile
Base esaminata: [OpenWispr v1.10.0](https://github.com/RohitAg13/openWispr/tree/v1.10.0), licenza MIT. Questo pacchetto contiene solo le personalizzazioni e il sistema di compilazione: non è un APK e non sostituisce il sorgente originale.
## Funzioni
- Continuo: passa il testo come nella versione ufficiale.
- Frasi: a capo dopo la punteggiatura di fine frase, senza righe vuote; rispetta abbreviazioni comuni, decimali, indirizzi web, elenchi e maiuscole se l'opzione di capitalizzazione è attiva.
- Paragrafi: conserva gli a capo presenti e crea gruppi quando trova segnali di cambio argomento o quando il testo diventa lungo. È un'euristica, non comprensione semantica garantita.
- Formattazione finale locale, indipendente dal modello di trascrizione o correzione. La revisione 5 aggiunge un controllo di precisione per l’italiano.
- Ripristina la punteggiatura finale nelle modalità Plus quando l'app originale la toglierebbe dalla chat.
- Categoria generica nelle impostazioni Tone by app. Restano le impostazioni, il dizionario, l'apprendimento e tutti i motori originali perché il resto del sorgente viene mantenuto.
- L'identificativo Android di produzione è `it.giacmartino.openwispr.plus`. L'anteprima ha il suffisso `.preview`. L'app originale non viene sovrascritta; le sue impostazioni e chiavi non sono migrate automaticamente.
## Repository
1. Creare un fork pubblico in GitHub: https://github.com/RohitAg13/openWispr/fork (anche un repository indipendente privato con questo overlay è possibile, senza copiare segreti).
2. Conservare `apply.py`, `src/`, `tests/`, `LICENSE` e questo README nella directory `plus/` del repository personale.
3. Caricare il file `.github/workflows/build-plus.yml` già predisposto nel pacchetto. Abilitare Actions se GitHub lo richiede. Non avviare i workflow ufficiali destinati al Play Store.
4. Nell'Actions selezionare Build OpenWispr Plus, Run workflow. Indicare il tag ufficiale desiderato e una revisione Plus crescente (1–999). Lasciare Preview disattivata per la produzione. Con il segreto di firma configurato, il workflow produce l'APK definitivo; senza segreto genera esclusivamente un APK non firmato da firmare offline. L'artefatto include i checksum e gli identificativi dei commit.
5. Se l'overlay segnala un'incompatibilità, non aggirare il controllo: adattare i punti di integrazione alla nuova versione e rieseguire i test. Anche i componenti Android/NDK e le dipendenze devono seguire eventuali aggiornamenti upstream.
6. Verificare su Samsung l'installazione, autorizzazioni overlay/microfono/accessibilità, dettatura offline con modalità aereo, cloud, tutti i modi di formattazione, dizionario, apprendimento, WhatsApp, email e ChatGPT. Evitare di tenere entrambe le bolle attive.
## Firma e aggiornamenti stabili
La Preview è un pacchetto distinto, firmato con una chiave di debug temporanea. Non usarla come installazione definitiva.
La produzione usa il package ID `it.giacmartino.openwispr.plus` e un certificato permanente fissato nel workflow. La chiave privata è stata generata fuori da GitHub; non deve essere pubblicata nel repository, nelle issue, nelle chat o negli artefatti. Conservare il file privato di recupero in un luogo protetto.
Configurare un solo segreto GitHub Actions, `PLUS_SIGNING_BUNDLE`, incollando nella schermata Secrets l'intero contenuto del file privato JSON. Il workflow verifica che la firma coincida con il certificato permanente. In assenza del segreto produce un APK non firmato e gli strumenti ufficiali per firmarlo offline con la medesima chiave. Non installare il file con suffisso -unsigned.apk.
La stessa firma, lo stesso package ID e un versionCode crescente sono indispensabili per gli aggiornamenti senza perdere dati.
La chiave API OpenAI (o altra) non serve per compilare o firmare: si inserisce esclusivamente sul dispositivo. Non metterla nei repository o negli artifact.
Solo dopo il collaudo, creare una release nel proprio repository e allegare l'APK di produzione verificato. GitHub Actions per repository pubblici può essere utilizzato senza costi di minuti standard; la dettatura cloud resta fatturata dal provider, se usata.
## Verifiche svolte
- 30 test Java del formatter eseguiti con esito positivo nelle revisioni 3/4.
- Punti di integrazione verificati sui sorgenti ufficiali della versione v1.10.0. Applicazione su checkout pulito riuscita; ripetizione su checkout già modificato bloccata.
- Le revisioni 3 e 4 Preview hanno superato la compilazione Android e i test unitari su GitHub. Il collaudo su dispositivo resta necessario. Il certificato permanente è stato generato e il workflow lo verifica.

## Profilo iniziale donGi (modificabile)
- Italiano; Parakeet multilingual per offline sui dispositivi adatti, con Qwen3 0.6B generico per la correzione sui dispositivi di fascia alta.
- Quando si sceglie OpenAI in Voice & language, il modello iniziale proposto è `gpt-transcribe` (non occorre scriverlo a mano). La chiave viene inserita sul telefono. Le API legacy rimangono selezionabili finché sono disponibili.
- Medium, creatività 0,2, maiuscole attive, paragrafi, bolla solo sui campi di testo.
- La trascrizione cloud è opzionale: non vengono inviate registrazioni senza aver selezionato un fornitore cloud e configurato la chiave.

## Backup e migrazione (Plus 1.10.0, revisione 2)
In Settings → What it has learned → Backup e ripristino si può esportare un file JSON portabile, senza chiavi API, endpoint privati, registrazioni audio, cronologia generale o file dei modelli. Include termini, alias, snippet, esempi della memoria stile, tono per applicazione, profilo vocale, modelli e preferenze di dettatura/formattazione, dimensioni e opacità della bolla. Permessi Android, impostazioni di conservazione e posizione della bolla rimangono specifici del dispositivo. Il file non è cifrato: può contenere testi personali.
Per la migrazione dalla app originale, aprire What it has learned → Style memory → Export → Importa in OpenWispr Plus. Il nuovo programma legge gli esempi JSONL originali, chiede conferma e li unisce senza duplicati. Si possono opzionalmente ricostruire gli alias da esempi con una singola parola corretta. Il dizionario originale è privato e OpenWispr 1.10.0 non lo esporta: importare i nomi dalla rubrica o incollarli in massa nella schermata Backup. Se si dispone legittimamente di un vocab.json originale, è possibile importarlo direttamente. Il tono per app originale va copiato manualmente. Le nuove versioni Plus possono invece scambiarsi il backup completo.

## Revisione 3 — dettatura affidabile
- Paragrafi più brevi: 2, 3 o 4 frasi (default 3); domande brevi isolate, cambi di tema e limite indicativo di 45 parole. Non si aggiungono segni di punteggiatura sulla base delle pause, né si impongono a capo dentro periodi senza punteggiatura.
- Comandi vocali italiani opzionali (solo Frasi/Paragrafi): «A capo», «Nuova riga», «Nuovo paragrafo», riconosciuti come comandi separati. Non si cancellano espressioni come «l'a capo» nel testo. In una dettatura con comandi espliciti si evita il polish AI per non perdere i ritorni a capo.
- Regola grammaticale limitata per la ricorrente trascrizione «la capo regolare».
- Ogni motore vocale ha modello, chiave e (per Custom) endpoint distinti. Un vecchio modello Parakeet in un profilo cloud viene corretto. Il selettore lingua non modifica più il modello cloud. I campi delle chiavi risultano mascherati. Le chiavi rimangono locali e non sono incluse nel backup; non vengono cifrate da questa modifica.
- Il backup versione 1 resta importabile, con nuove preferenze opzionali, e ora salva tutte le scelte dei modelli vocali senza credenziali.
- I test automatici verificano casi di formattazione, profili e compatibilità backup. Resta necessario collaudare la dettatura sul telefono.

## Revisione 4 — backup delle impostazioni
- Oltre alle preferenze precedenti, esporta posizione, stato e sospensione bancaria della bolla, conservazione della cronologia e durata di conservazione degli audio.
- Gli endpoint standard e compatibili vengono salvati, ma non URL con credenziali, query, frammenti o percorsi non riconosciuti. Se al ripristino cambia il server, la sua vecchia chiave non viene riutilizzata.
- I backup precedenti rimangono importabili; i campi non presenti mantengono le impostazioni del dispositivo. Le impostazioni Android, i permessi, le chiavi API, la cronologia generale, le registrazioni e i file dei modelli non sono inclusi. Il ripristino non cancella le registrazioni esistenti, mentre le normali regole di conservazione continuano ad applicarsi.
- Il backup non è cifrato: conservarlo privatamente.

## Revisione 5 · Precisione italiano
Il profilo si attiva in Settings → Text cleanup con lingua italiana e modalità Frasi o Paragrafi. Il nuovo interruttore è attivo come prima scelta ed è incluso nel backup. Disattivarlo ripristina la segmentazione e il comportamento di base della revisione precedente. Il blocco delle istruzioni interne riconoscibili e i comandi vocali hanno una gestione distinta.
- Parakeet riceve più contesto. Un tratto di un secondo di silenzio dopo almeno 16 secondi è un possibile confine audio. A 36 secondi si sceglie un intervallo quieto fra 26 e 34 secondi. Il taglio non impone un segno di punteggiatura. L’opzione Auto-stop on pause resta indipendente.
- Per Qwen3 generico, le istruzioni italiane vengono separate dal dettato nel messaggio di sistema. La temperatura del motore locale ora segue la preferenza salvata nel profilo di precisione. La variante Cleanup continua a usare le sue istruzioni addestrate. I comandi espliciti hanno priorità sul Polish.
- Una riscrittura che cambia le parole, perde una negazione, altera una cifra o restituisce istruzioni interne viene scartata. Il confronto avviene **dopo** il dizionario. Il programma preferisce mantenere una parola dubbia rispetto a introdurre contenuto nuovo. La correzione di nomi e termini tramite dizionario resta disponibile. Le correzioni automatiche non ricostruiscono parole assenti dalla registrazione riconosciuta.
- Le regole integrano il modello con casi circoscritti di interruzioni sintattiche, domande brevi e consecutive, vocativi ed elenchi semplici di almeno tre elementi. Non sono un analizzatore grammaticale completo. L’intonazione di una domanda può restare ambigua. Le citazioni, gli indirizzi e gli elenchi già numerati sono trattati in modo conservativo.
- In Frasi e Paragrafi sono disponibili «punto interrogativo», «punto esclamativo», «a capo», «vai a capo», «nuova riga» e «nuovo paragrafo». Pronunciarli separatamente. La parola «punto» da sola rimane testo. Il riconoscimento dipende dalla trascrizione e può sbagliare su menzioni non delimitate.
- Settings → Diagnostica dettatura permette di attivare il confronto per una sola dettatura tramite bolla. Mostra trascrizione grezza, eventuale intervento del dizionario, proposta del modello con esito del controllo e testo consegnato, distinguendo gli appunti dall’azione di inserimento. Nessuna lettura aggiuntiva del contenuto dell’app ricevente. L’anteprima è in memoria per un massimo di 15 minuti dall’attivazione durante l’uso e si può cancellare subito. La cronologia esistente resta separata. Il confronto non si esporta nel backup.
### Criteri e fonti
- [Accademia della Crusca, La punteggiatura](https://accademiadellacrusca.it/it/consulenza/la-punteggiatura/143) e [Treccani, Virgola](https://www.treccani.it/enciclopedia/virgola_(La-grammatica-italiana)/) per i legami sintattici, i vocativi e le enumerazioni.
- [Treccani, Due punti](https://www.treccani.it/enciclopedia/due-punti_(La-grammatica-italiana)/) per distinguere una lista annunciata dal complemento diretto.
- [Treccani, Interrogative dirette](https://www.treccani.it/enciclopedia/interrogative-dirette_(Enciclopedia-dell'Italiano)/) e [uso nelle indirette](https://www.treccani.it/magazine/lingua_italiana/domande_e_risposte/varie/varie_70.html).
- [ISCA, Speech Prosody 2024](https://www.isca-archive.org/speechprosody_2024/iacovo24_speechprosody.html) per la variabilità regionale dell’intonazione delle domande, [scheda di Parakeet v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3) per i limiti delle valutazioni sul riconoscimento delle parole.
### Collaudo
Eseguire FormatterCheck e i test Android. Per valutare la dettatura reale, riprovare lo stesso audio dall’archivio locale e poi registrare una nuova dettatura con la bolla. La riproduzione dall’archivio elabora l’audio già salvato in un unico passaggio e non verifica i nuovi confini in diretta. Verificare su dispositivo l’assenza di tagli, la gestione dei comandi e la precisione delle domande prima di estendere le regole.
