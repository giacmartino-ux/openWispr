# Plus 6
Settings → Diagnostica dettatura. La raccolta facoltativa riguarda i risultati accettati dalla bolla, inclusi i tentativi ripetuti. Registrazioni WAV mono a 16 kHz. La raccolta è separata dai giorni di conservazione della cronologia. Disattivare Keep history o cancellare tutti i dati elimina anche le prove. Spegnere la sola raccolta le conserva. Il backup ordinario esclude prove e pacchetto di regole. Conservare il JSON originale.
Lo ZIP manuale contiene un JSON per prova ed eventualmente WAV omonimi. timeMs è il tempo Unix in millisecondi, raw la trascrizione, vocab il testo dopo il dizionario, candidate la proposta se disponibile, status il suo esito, result il testo accettato, corrected la revisione salvata. La consegna è indicativa. Esportare solo dati che si possono condividere. L’aggiunta esplicita alla memoria dello stile segue le impostazioni del Polish, inclusi gli eventuali servizi cloud.
## Regole
Vedere Regole-esempio.json. Importare un pacchetto completo UTF-8 da un fornitore fidato. Schema 1, versione di 1–40 caratteri alfanumerici ASCII, punto, trattino o sottolineatura. Massimo 65.536 caratteri, 1–200 coppie from/to di massimo 180/200 caratteri. Usare `\n` per un a capo. Nessun codice eseguibile. Ricerca letterale sensibile a spazi e maiuscole, confini di parola, preferenza alla sequenza più lunga, singolo passaggio dopo le riparazioni italiane prima del raggruppamento. Nessun effetto in modalità originale o codice. Una versione precedente ripristinabile. I pacchetti non modificano il riconoscimento acustico.


## Plus 7
La revisione consente pausa/ripresa, avanzamento, riavvolgimento e posizione di ascolto salvata.
Ogni prova può essere revisionata, selezionata per l'esportazione e autorizzata per l'audio separatamente.
La selezione salva la correzione e la aggiunge alla memoria dello stile senza duplicarla. Una revisione senza selezione non aggiunge esempi nuovi.
Esporta una prova, solo selezionate, revisionate o archivio completo; gli audio sono sempre opt-in per singola prova. Le prove precedenti senza consenso individuale non includono l'audio. La cancellazione della prova rimuove il file diagnostico e la registrazione diagnostica; gli esempi di apprendimento già memorizzati sono gestiti nella memoria dello stile, le copie nella cronologia seguono le sue impostazioni.
Gli screenshot della diagnostica sono consentiti. Le impostazioni e tutti i testi della diagnostica sono selezionabili; fare attenzione a informazioni riservate negli screenshot.
Il dizionario italiano evita le correzioni fonetiche e gli alias automatici di singole parole; le voci canoniche, gli alias manuali esatti prudenti e le espansioni continuano a funzionare. Le altre lingue non cambiano.

## Migrazione dalla versione 6
La nuova firma usa il pacchetto permanente `it.giacmartino.openwispr.plus.next`. La versione 7 si installa accanto alla 6. Non disinstallare la 6 durante la migrazione.
Dalla versione 6: esporta il backup ordinario da Backup e ripristino; esporta l'archivio diagnostico completo, con audio se desiderato. Dalla 7: importa il backup con ripristino impostazioni; importa lo ZIP nella diagnostica. Vecchie prove duplicate vengono ignorate. Sono mantenuti testo, correzioni e audio validi; nessun consenso di esportazione audio è ereditato. Le chiavi API e i modelli scaricati non erano nel backup: reinserire/ripristinare. Reimportare il file JSON delle regole esterne se utilizzato. Abilitare cronologia e raccolta, testare funzionamento, poi rimuovere la 6 solo dopo verifica.


## Plus 11
La revisione grammaticale italiana è conservativa, attiva con Precisione italiano e Polish Medio/Completo, senza alterare negazioni, dati o nomi. Il laboratorio misura separatamente le differenze dal riferimento e le criticità grammaticali rilevabili da regole locali (congiuntivo, accordo, articoli e duplicazione accidentale della copula). Il tasso è il numero di criticità ogni 100 parole effettivamente valutate; non è una certificazione di correttezza né una valutazione acustica. I confronti complessivi usano gli stessi brani per tutti i motori e separano le versioni. Un trattino indica assenza di dati, non zero errori. Le ricevute pregresse rimangono valide per la distanza, ma senza testo non è possibile ricalcolare la grammatica. Si può escludere una prova dalle statistiche, rivedere il riferimento senza nuove chiamate e riaprire una ricevuta dal suo ZIP verificato su scelta esplicita. Le prove e le impostazioni dell'installazione precedente non vengono azzerate.

### Da sviluppare dopo Plus 11
Pressione prolungata della bolla per chiedere una seconda stesura, facoltativa, più fluida e grammaticalmente elaborata, indipendentemente dal motore di dettatura selezionato. Conservare la prima versione e consentire la scelta prima di sostituirla; non inviare nuovi dati al cloud senza consenso e configurazione espliciti.
