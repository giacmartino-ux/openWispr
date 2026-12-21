"""Presentation-only overlay. IDs, model prompts, preferences and API payloads are not translated."""
def apply_ui(java, read, replace, changes):
    ui=java/"SettingsActivity.kt"
    replace(ui, '    HUB("Settings"),', '''    HUB("Impostazioni"),
    DICTATION_GROUP("Dettatura"),
    PERSONAL_GROUP("Personalizzazione"),
    DATA_GROUP("Dati e assistenza"),
    DICTIONARY("Dizionario e contatti"),''')
    replace(ui, '    BackHandler(enabled = page != SettingsPage.HUB) { page = SettingsPage.HUB }', '''    fun backPage() {
        page = when(page) {
            SettingsPage.VOICE, SettingsPage.CLEANUP, SettingsPage.BUBBLE -> SettingsPage.DICTATION_GROUP
            SettingsPage.LEARNED, SettingsPage.DICTIONARY -> SettingsPage.PERSONAL_GROUP
            SettingsPage.PRIVACY, SettingsPage.HELP -> SettingsPage.DATA_GROUP
            else -> SettingsPage.HUB
        }
    }
    BackHandler(enabled = page != SettingsPage.HUB) { backPage() }''')
    replace(ui, 'else SubpageHeader(page.title) { page = SettingsPage.HUB }','else SubpageHeader(page.title) { backPage() }')
    s=read(ui)
    a=s.index('                    Card {\n                        NavRow("Voice & language"')
    b=s.index('                    // remember: this is a binder call',a)
    s=s[:a]+'''                    Card {
                        NavRow("Dettatura", "Voce, correzione, bolla") { page = SettingsPage.DICTATION_GROUP }
                        Divider()
                        NavRow("Personalizzazione", "Dizionario, apprendimento, tono") { page = SettingsPage.PERSONAL_GROUP }
                        Divider()
                        NavRow("Dati e assistenza", "Backup, privacy, aiuto") { page = SettingsPage.DATA_GROUP }
                    }
                    Card {
                        NavRow("Laboratorio", "Revisioni e confronti") {
                            context.startActivity(Intent(context, PlusDiagnosticsActivity::class.java))
                        }
                    }

'''+s[b:]
    a=s.index('                SettingsPage.LEARNED -> {')
    b=s.index('                SettingsPage.PRIVACY -> {',a)
    s=s[:a]+'''                SettingsPage.DICTATION_GROUP -> {
                    Card {
                        NavRow("Voce e lingua", PlusUiText.summary(voiceSummary)) { page = SettingsPage.VOICE }
                        Divider()
                        NavRow("Correzione testo", PlusUiText.summary(cleanupSummary)) { page = SettingsPage.CLEANUP }
                        Divider()
                        NavRow("Bolla", PlusUiText.summary(bubbleSummary)) { page = SettingsPage.BUBBLE }
                    }
                }
                SettingsPage.PERSONAL_GROUP -> {
                    Card {
                        NavRow("Dizionario e contatti", "Nomi, parole, alias") { page = SettingsPage.DICTIONARY }
                        Divider()
                        NavRow("Apprendimento e stile", "Correzioni ed esempi") { page = SettingsPage.LEARNED }
                        Divider()
                        NavRow("Tono per app", "Email, chat, note") { context.startActivity(Intent(context, AppToneActivity::class.java)) }
                    }
                }
                SettingsPage.DATA_GROUP -> {
                    Card {
                        NavRow("Backup e ripristino", "Dizionario, stile e impostazioni") {
                            backupLauncher.launch(Intent(context, PlusBackupActivity::class.java))
                        }
                        Divider()
                        NavRow("Privacy e dati", PlusUiText.summary(privacySummary)) { page = SettingsPage.PRIVACY }
                        Divider()
                        NavRow("Aiuto e feedback", "Configurazione e assistenza") { page = SettingsPage.HELP }
                    }
                }
                SettingsPage.DICTIONARY -> {
                    Card {
                        NavRow("Dizionario personale", "Nomi e parole") { context.startActivity(Intent(context, VocabActivity::class.java)) }
                        Divider()
                        NavRow("Importa dai contatti", "Nomi della rubrica") { context.startActivity(Intent(context, ContactsImportActivity::class.java)) }
                    }
                }
                SettingsPage.LEARNED -> {
                    Card {
                        NavRow("Correzioni apprese", "Correzioni memorizzate") { context.startActivity(Intent(context, LearnedVocabActivity::class.java)) }
                        Divider()
                        NavRow("Memoria dello stile", "Esempi salvati sul dispositivo") { context.startActivity(Intent(context, StyleMemoryActivity::class.java)) }
                    }
                }
'''+s[b:]
    changes[ui]=s
    replace(ui, 'LEARNED("What it has learned")','LEARNED("Apprendimento e stile")')
    replace(ui, 'it.name.lowercase() to it.label','it.name.lowercase() to PlusUiText.polish(it)')
    replace(ui, 'Text(polishLevel.blurb,','Text(PlusUiText.blurb(polishLevel),')
    replace(ui, 'DictationLanguage.label(current),','PlusUiText.language(DictationLanguage.label(current)),')
    replace(ui, '                                lang.label,','                                PlusUiText.language(lang.label),')
    home=java/"HomeActivity.kt"
    replace(home, '                        TopLockup()\n                        Spacer(Modifier.height(18.dp))','''                        TopLockup()
                        Spacer(Modifier.height(12.dp))
                        androidx.compose.material3.OutlinedButton(
                            onClick={ startActivity(android.content.Intent(ctx,PlusDiagnosticsActivity::class.java)) },
                            modifier=Modifier.fillMaxWidth()
                        ) { Text("Laboratorio e revisioni") }
                        Spacer(Modifier.height(12.dp))''')
    replace(home,'        var showAllUnfinished by remember { mutableStateOf(false) }','''        var showAllUnfinished by remember { mutableStateOf(false) }
        var showGeneralHistory by remember { mutableStateOf(false) }
        val labActive = PlusArchive.week(ctx)''')
    replace(home,'                        when {\n                            d == null -> Unit','''                        if (labActive) {
                            Text("Per correggere e insegnare durante il laboratorio usa Laboratorio e revisioni.")
                            androidx.compose.material3.TextButton(onClick={showGeneralHistory=!showGeneralHistory}) {
                                Text(if(showGeneralHistory) "Nascondi cronologia generale" else "Mostra cronologia generale")
                            }
                        }
                        when {
                            labActive && !showGeneralHistory -> Unit
                            d == null -> Unit''')
    # Exact quoted-string substitutions, scoped to presentation files.
    from pathlib import Path
    current=None
    for line in (Path(__file__).parent/"ui_italiano.txt").read_text().splitlines():
        if not line or line.startswith("#"):continue
        if line.startswith("@"):
            current=java/(line[1:]+".kt")
            continue
        old,new=line.split("|",1)
        source=read(current)
        anchor='"'+old+'"'
        if anchor not in source:
            raise ValueError(f"{current.name}: missing Italian UI anchor {old[:80]}")
        changes[current]=source.replace(anchor,'"'+new+'"')
    # Display labels for categories, not the persisted keys or default prompts.
    tone=java/"AppToneActivity.kt"
    replace(tone,'Text(c.label,','Text(PlusUiText.category(c.label),')
