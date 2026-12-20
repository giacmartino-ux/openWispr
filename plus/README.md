# OpenWispr Plus — overlay aggiornabile
Base esaminata: [OpenWispr v1.10.0](https://github.com/RohitAg13/openWispr/tree/v1.10.0), licenza MIT. Questo pacchetto contiene solo le personalizzazioni e il sistema di compilazione: non è un APK e non sostituisce il sorgente originale.
## Funzioni
- Continuo: passa il testo come nella versione ufficiale.
- Frasi: a capo dopo la punteggiatura di fine frase, senza righe vuote; rispetta abbreviazioni comuni, decimali, indirizzi web, elenchi e maiuscole se l'opzione di capitalizzazione è attiva.
- Paragrafi: conserva gli a capo presenti e crea gruppi quando trova segnali di cambio argomento o quando il testo diventa lungo. È un'euristica, non comprensione semantica garantita.
- Formattazione finale locale, indipendente dal modello di trascrizione o correzione. Non ripara parole o segni mancanti nel testo riconosciuto.
- Ripristina la punteggiatura finale nelle modalità Plus quando l'app originale la toglierebbe dalla chat.
- Categoria generica nelle impostazioni Tone by app. Restano le impostazioni, il dizionario, l'apprendimento e tutti i motori originali perché il resto del sorgente viene mantenuto.
- L'identificativo Android di produzione è `it.giacmartino.openwispr.plus`. L'anteprima ha il suffisso `.preview`. L'app originale non viene sovrascritta; le sue impostazioni e chiavi non sono migrate automaticamente.
## Repository
1. Creare un fork pubblico in GitHub: https://github.com/RohitAg13/openWispr/fork (anche un repository indipendente privato con questo overlay è possibile, senza copiare segreti).
2. Conservare `apply.py`, `src/`, `tests/`, `LICENSE` e questo README nella directory `plus/` del repository personale.
3. Caricare il file `.github/workflows/build-plus.yml` già predisposto nel pacchetto. Abilitare Actions se GitHub lo richiede. Non avviare i workflow ufficiali destinati al Play Store.
4. Nell'Actions selezionare Build OpenWispr Plus, Run workflow. Indicare il tag ufficiale desiderato, la revisione Plus (1–999), e lasciare inizialmente disattivata la firma di produzione. Il workflow scarica il tag, esegue i test, applica le modifiche, compila e verifica l'APK. L'artefatto include il checksum e gli identificativi dei commit.
5. Se l'overlay segnala un'incompatibilità, non aggirare il controllo: adattare i punti di integrazione alla nuova versione e rieseguire i test. Anche i componenti Android/NDK e le dipendenze devono seguire eventuali aggiornamenti upstream.
6. Verificare su Samsung l'installazione, autorizzazioni overlay/microfono/accessibilità, dettatura offline con modalità aereo, cloud, tutti i modi di formattazione, dizionario, apprendimento, WhatsApp, email e ChatGPT. Evitare di tenere entrambe le bolle attive.
## Firma e aggiornamenti stabili
Una Preview è firmata con una chiave di debug temporanea: potrebbe dover essere disinstallata prima di una nuova preview. NON usarla come installazione definitiva.
Prima della prima installazione stabile, generare e custodire una chiave di firma Android permanente in un luogo privato e configurare i quattro GitHub Actions secrets: PLUS_KEYSTORE_BASE64, PLUS_KEYSTORE_PASSWORD, PLUS_KEY_ALIAS, PLUS_KEY_PASSWORD. Fare un backup protetto della chiave. Non pubblicarla nei sorgenti o nelle issue. La stessa chiave, lo stesso package ID e un versionCode crescente sono indispensabili per gli aggiornamenti senza perdere dati.
La chiave API OpenAI (o altra) non serve per compilare o firmare: si inserisce esclusivamente sul dispositivo. Non metterla nei repository o negli artifact.
Solo dopo il collaudo, creare una release nel proprio repository e allegare l'APK di produzione verificato. GitHub Actions per repository pubblici può essere utilizzato senza costi di minuti standard; la dettatura cloud resta fatturata dal provider, se usata.
## Verifiche svolte
- 11 test Java del formatter eseguiti con esito positivo.
- Punti di integrazione verificati sui sorgenti ufficiali della versione v1.10.0. Applicazione su checkout pulito riuscita; ripetizione su checkout già modificato bloccata.
- Compilazione Android, verifica delle funzionalità sul dispositivo e firma permanente: non ancora eseguite. L'ambiente di preparazione non dispone dell'SDK Android e il repository personale non è ancora accessibile.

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
- I test automatici verificano casi di formattazione, profili e compatibilità backup. Resta necessario collaudare la dettatura sul telefono e predisporre la firma Android permanente.

## Revisione 4 — backup delle impostazioni
- Oltre alle preferenze precedenti, esporta posizione, stato e sospensione bancaria della bolla, conservazione della cronologia e durata di conservazione degli audio.
- Gli endpoint standard e compatibili vengono salvati, ma non URL con credenziali, query, frammenti o percorsi non riconosciuti. Se al ripristino cambia il server, la sua vecchia chiave non viene riutilizzata.
- I backup precedenti rimangono importabili; i campi non presenti mantengono le impostazioni del dispositivo. Le impostazioni Android, i permessi, le chiavi API, la cronologia generale, le registrazioni e i file dei modelli non sono inclusi. Il ripristino non cancella le registrazioni esistenti, mentre le normali regole di conservazione continuano ad applicarsi.
- Il backup non è cifrato: conservarlo privatamente.
