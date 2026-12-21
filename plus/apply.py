#!/usr/bin/env python3
"""Overlay OpenWispr Plus onto a clean upstream checkout; never silently skip an edit."""
from pathlib import Path
import argparse
import re
import sys

HERE = Path(__file__).resolve().parent
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("upstream", type=Path)
parser.add_argument("--revision", type=int, default=1)
parser.add_argument("--check", action="store_true", help="Validate without changing files.")
args = parser.parse_args()
if not 1 <= args.revision <= 999:
    parser.error("revision must be between 1 and 999")
root = args.upstream.resolve()
java = root / "android/app/src/main/java/com/voicerewriter"
changes = {}

def read(path):
    if path not in changes:
        changes[path] = path.read_text(encoding="utf-8")
    return changes[path]

def replace(path, before, after):
    value = read(path)
    count = value.count(before)
    if count != 1:
        raise ValueError(f"{path.relative_to(root)}: expected one anchor, found {count}: {before[:120]}")
    changes[path] = value.replace(before, after, 1)

def regex_replace(path, pattern, replacement):
    value = read(path)
    value, count = re.subn(pattern, replacement, value, flags=re.M)
    if count != 1:
        raise ValueError(f"{path.relative_to(root)}: expected one match for {pattern}, found {count}")
    changes[path] = value

try:
    defaults = java / "Defaults.kt"
    replace(defaults, 'defaultModel = "whisper-1",',
        'defaultModel = "gpt-transcribe",')
    replace(defaults, 'label = "OpenAI (Whisper)",',
        'label = "OpenAI (GPT-Transcribe)",')
    replace(defaults, 'OpenAI transcription model, e.g. whisper-1 or gpt-4o-mini-transcribe.',
        'Recommended: gpt-transcribe. You can enter another compatible model id.')
    replace(defaults, 'const val DEFAULT_TEMPERATURE = 0.7',
        'const val DEFAULT_TEMPERATURE = 0.2')
    engine = java / "SttEngine.kt"
    replace(engine, '.addFormDataPart("response_format", "json")',
        '.addFormDataPart("response_format", "json")\n'
        '            .apply {\n'
        '                if (settings.sttProvider == "openai" && model == "gpt-transcribe") {\n'
        '                    addFormDataPart("languages[]", settings.sttLanguage)\n'
        '                } else if (settings.sttProvider == "openai") {\n'
        '                    addFormDataPart("language", settings.sttLanguage)\n'
        '                }\n'
        '            }')
    onboarding = java / "OnboardingActivity.kt"
    replace(onboarding, 'val fit = remember { DeviceFit.plan(ctx) }',
        'val fit = remember {\n'
        '        val base = DeviceFit.plan(ctx)\n'
        '        base.copy(sttModel = OnDeviceStt.resolveModel(base.sttModel, "it"),\n'
        '            llmModel = if (base.tier == DeviceFit.Tier.FULL) "qwen3-0.6b" else base.llmModel)\n'
        '    }')
    settings = java / "Settings.kt"
    replace(settings, 'val defaults = Settings()',
        'val defaults = Settings(sttLanguage = "it", polishLevel = PolishLevel.MEDIUM, formattingMode = FormattingMode.PARAGRAPHS)')
    replace(settings,
        '    val polishLevel: PolishLevel = PolishLevel.FULL, // LLM polish intensity (replaces the old on/off toggle)',
        '    val polishLevel: PolishLevel = PolishLevel.FULL, // LLM polish intensity (replaces the old on/off toggle)\n'
        '    val formattingMode: FormattingMode = FormattingMode.ORIGINAL,')
    replace(settings, '        val POLISH_LEVEL = stringPreferencesKey("polishLevel")',
        '        val POLISH_LEVEL = stringPreferencesKey("polishLevel")\n'
        '        val FORMATTING_MODE = stringPreferencesKey("plusFormattingMode")')
    replace(settings, '            polishLevel = PolishLevel.from(p[Keys.POLISH_LEVEL]),',
        '            polishLevel = p[Keys.POLISH_LEVEL]?.let { PolishLevel.from(it) } ?: defaults.polishLevel,\n'
        '            formattingMode = p[Keys.FORMATTING_MODE]?.let { FormattingMode.from(it) } ?: defaults.formattingMode,')
    replace(settings, '            p[Keys.POLISH_LEVEL] = s.polishLevel.key',
        '            p[Keys.POLISH_LEVEL] = s.polishLevel.key\n'
        '            p[Keys.FORMATTING_MODE] = s.formattingMode.key')
    ui = java / "SettingsActivity.kt"
    replace(ui, '    var polishLevel by remember { mutableStateOf(PolishLevel.OFF) }',
        '    var polishLevel by remember { mutableStateOf(PolishLevel.OFF) }\n'
        '    var formattingMode by remember { mutableStateOf(FormattingMode.ORIGINAL) }')
    replace(ui, '        autoCapitalize = s.autoCapitalize',
        '        autoCapitalize = s.autoCapitalize\n        formattingMode = s.formattingMode')
    replace(ui, '        autoCapitalize = autoCapitalize,',
        '        autoCapitalize = autoCapitalize,\n        formattingMode = formattingMode,')
    replace(ui, '                            Divider()\n                            Padded {\n                                Text("AI polish"',
        '''                            Divider()
                            Padded {
                                Text("Formato del testo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                Text("Funziona anche offline, senza usare il modello AI.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(12.dp))
                                Segment(
                                    options = FormattingMode.values().map { it.key to it.label },
                                    selected = formattingMode.key,
                                    onSelect = { sel -> formattingMode = FormattingMode.from(sel); persist() },
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(formattingMode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Divider()
                            Padded {
                                Text("AI polish"''')
    replace(ui, '    var loaded by remember { mutableStateOf(false) }',
        '''    var loaded by remember { mutableStateOf(false) }
    var backupRevision by remember { mutableStateOf(0) }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) backupRevision++
    }''')
    replace(ui, '    LaunchedEffect(Unit) {\n        val s = repo.get()',
        '    LaunchedEffect(backupRevision) {\n        val s = repo.get()')
    replace(ui, '                            NavRow("Style memory", "On-device examples · never uploaded")',
        '''                            NavRow("Backup e ripristino", "Dizionario, stile e impostazioni · importa da OpenWispr") {
                                backupLauncher.launch(Intent(context, PlusBackupActivity::class.java))
                            }
                            Divider()
                            NavRow("Style memory", "On-device examples · never uploaded")''')
    # Independent provider profiles. Legacy single-field settings migrate only to their own provider.
    replace(settings, '    val parakeetHotwordsExperimental: Boolean = false,',
        '''    val parakeetHotwordsExperimental: Boolean = false,
    val sttProfiles: Map<String, SttProfile> = emptyMap(),
    val paragraphMaxSentences: Int = 0,
    val spokenBreakCommands: Boolean = true,''')
    replace(settings, 'import androidx.datastore.preferences.core.stringPreferencesKey',
        'import androidx.datastore.preferences.core.stringPreferencesKey\nimport androidx.datastore.preferences.core.intPreferencesKey')
    replace(settings, '        val STT_MODEL = stringPreferencesKey("sttModel")',
        '''        val STT_MODEL = stringPreferencesKey("sttModel")
        val STT_PROFILES = stringPreferencesKey("plusSttProfiles")
        val PARAGRAPH_MAX = intPreferencesKey("plusParagraphMax")
        val SPOKEN_BREAKS = booleanPreferencesKey("plusSpokenBreaks")''')
    replace(settings, '        val defaults = Settings(sttLanguage = "it", polishLevel = PolishLevel.MEDIUM, formattingMode = FormattingMode.PARAGRAPHS)\n        Settings(',
        '''        val defaults = Settings(sttLanguage = "it", polishLevel = PolishLevel.MEDIUM, formattingMode = FormattingMode.PARAGRAPHS)
        val activeProvider = p[Keys.STT_PROVIDER]?.takeIf { SttProfiles.isKnown(it) } ?: defaults.sttProvider
        val language = DictationLanguage.normalize(p[Keys.STT_LANGUAGE] ?: defaults.sttLanguage)
        val profiles = SttProfiles.load(p[Keys.STT_PROFILES], activeProvider,
            SttProfile(p[Keys.STT_MODEL].orEmpty(), p[Keys.STT_KEY].orEmpty(), p[Keys.STT_ENDPOINT].orEmpty()), language)
        val active = SttProfiles.select(profiles, activeProvider, language)
        Settings(''')
    replace(settings, '''            sttProvider = p[Keys.STT_PROVIDER] ?: defaults.sttProvider,
            sttEndpoint = p[Keys.STT_ENDPOINT] ?: defaults.sttEndpoint,
            sttKey = p[Keys.STT_KEY] ?: defaults.sttKey,
            sttModel = p[Keys.STT_MODEL] ?: defaults.sttModel,
            sttLanguage = DictationLanguage.normalize(p[Keys.STT_LANGUAGE] ?: defaults.sttLanguage),''',
        '''            sttProvider = activeProvider, sttEndpoint = active.endpoint, sttKey = active.key,
            sttModel = active.model, sttLanguage = language, sttProfiles = profiles,
            paragraphMaxSentences = (p[Keys.PARAGRAPH_MAX] ?: defaults.paragraphMaxSentences).let { if (it == 0) 0 else it.coerceIn(2, 4) },
            spokenBreakCommands = p[Keys.SPOKEN_BREAKS] ?: defaults.spokenBreakCommands,''')
    replace(settings, '''            p[Keys.STT_PROVIDER] = s.sttProvider
            p[Keys.STT_ENDPOINT] = s.sttEndpoint
            p[Keys.STT_KEY] = s.sttKey
            p[Keys.STT_MODEL] = s.sttModel''',
        '''            val active = SttProfiles.normalize(s.sttProvider, SttProfile(s.sttModel, s.sttKey, s.sttEndpoint), s.sttLanguage)
            val profiles = SttProfiles.remember(s.sttProfiles, s.sttProvider, active, s.sttLanguage)
            p[Keys.STT_PROVIDER] = s.sttProvider
            p[Keys.STT_ENDPOINT] = active.endpoint
            p[Keys.STT_KEY] = active.key
            p[Keys.STT_MODEL] = active.model
            p[Keys.STT_PROFILES] = SttProfiles.encode(profiles)
            p[Keys.PARAGRAPH_MAX] = s.paragraphMaxSentences.let { if (it == 0) 0 else it.coerceIn(2, 4) }
            p[Keys.SPOKEN_BREAKS] = s.spokenBreakCommands''')
    replace(settings, '''        get() = sttModel.trim().ifEmpty {
            Defaults.STT_PROVIDERS[sttProvider]?.defaultModel.orEmpty()
        }''',
        '''        get() = SttProfiles.normalize(sttProvider, SttProfile(sttModel, sttKey, sttEndpoint), sttLanguage).model''')
    # Also handle requests made by a legacy direct Settings instance with conflicting model IDs.
    replace(engine, 'if (settings.sttProvider == "openai" && model == "gpt-transcribe")',
        'if ((settings.sttProvider == "openai" || url.trimEnd(\'/\') == "https://api.openai.com/v1/audio/transcriptions") && model == "gpt-transcribe")')
    replace(engine, 'else if (settings.sttProvider == "openai")',
        'else if (settings.sttProvider == "openai" || url.trimEnd(\'/\') == "https://api.openai.com/v1/audio/transcriptions")')
    replace(engine, 'throw IllegalStateException("STT ${res.code}: ${text.take(300).ifEmpty { res.message }}")',
        '''val safe = if (settings.sttKey.isNotBlank()) text.replace(settings.sttKey, "[redacted]") else text
                throw IllegalStateException("STT ${res.code}: ${safe.take(300).ifEmpty { res.message }}")''')
    # Settings screen: snapshot the currently selected profile before switching providers.
    replace(ui, '    var sttModel by remember { mutableStateOf("") }',
        '''    var sttModel by remember { mutableStateOf("") }
    var sttProfiles by remember { mutableStateOf<Map<String, SttProfile>>(emptyMap()) }
    var paragraphMaxSentences by remember { mutableStateOf(0) }
    var spokenBreakCommands by remember { mutableStateOf(true) }''')
    replace(ui, '        sttProvider = s.sttProvider; sttEndpoint = s.sttEndpoint; sttKey = s.sttKey; sttModel = s.sttModel',
        '''        sttProvider = s.sttProvider; sttEndpoint = s.sttEndpoint; sttKey = s.sttKey; sttModel = s.sttModel
        sttProfiles = s.sttProfiles; paragraphMaxSentences = s.paragraphMaxSentences
        spokenBreakCommands = s.spokenBreakCommands''')
    replace(ui, '        sttModel = sttModel.trim(), sttLanguage = sttLanguage, defaultMode = defaultMode,',
        '''        sttModel = sttModel.trim(), sttLanguage = sttLanguage, defaultMode = defaultMode,
        sttProfiles = SttProfiles.remember(sttProfiles, sttProvider, SttProfile(sttModel, sttKey, sttEndpoint), sttLanguage),
        paragraphMaxSentences = paragraphMaxSentences, spokenBreakCommands = spokenBreakCommands,''')
    replace(ui, '''    fun persist() = launch {
        repo.save(snapshot())
        BubbleService.instance?.refreshGating()
    }''',
        '''    fun persist() {
        val saved = snapshot()
        launch {
            repo.save(saved)
            BubbleService.instance?.refreshGating()
        }
    }

    fun selectStt(next: String) {
        if (next == sttProvider) return
        sttProfiles = SttProfiles.remember(sttProfiles, sttProvider, SttProfile(sttModel, sttKey, sttEndpoint), sttLanguage)
        val profile = SttProfiles.select(sttProfiles, next, sttLanguage)
        sttProvider = next
        sttModel = profile.model; sttKey = profile.key; sttEndpoint = profile.endpoint
        persist()
    }''')
    replace(ui, '                sttModel = id; dlId = null; modelsRev++; persist()',
        '''                if (sttProvider == "local") sttModel = id
                else sttProfiles = SttProfiles.remember(sttProfiles, "local", SttProfile(id), sttLanguage)
                dlId = null; modelsRev++; persist()''')
    replace(ui, 'if (!DictationLanguage.isEnglish(code) && OnDeviceStt.isParakeet(OnDeviceStt.resolveModel(sttModel)))',
        'if (sttProvider == "local" && OnDeviceStt.isParakeet(OnDeviceStt.resolveModel(sttModel)))')
    replace(ui, '''                                    onSelect = {
                                        sttProvider = it
                                        if (it != "custom" && it != "local") {
                                            val d = Defaults.STT_PROVIDERS[it]?.defaultModel.orEmpty()
                                            if (d.isNotEmpty()) sttModel = d
                                        }
                                        persist()
                                    },''', '                                    onSelect = { selectStt(it) },')
    replace(ui, '}) { sttProvider = "local"; persist() }', '}) { selectStt("local") }')
    replace(ui, '''                                        KeyField(sttEndpoint, "Transcription endpoint URL") { sttEndpoint = it; persist() }
                                        Spacer(Modifier.height(10.dp))
                                        KeyField(sttModel, "Model id") { sttModel = it; persist() }
                                    }
                                    Spacer(Modifier.height(10.dp))''',
        '''                                        KeyField(sttEndpoint, "Transcription endpoint URL") { sttEndpoint = it; persist() }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Label("Modello vocale")
                                    KeyField(sttModel, Defaults.STT_PROVIDERS[sttProvider]?.defaultModel ?: "Model id") { sttModel = it; persist() }
                                    Text("Le impostazioni di ogni motore vengono salvate separatamente.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(10.dp))''')
    replace(ui, 'KeyField(sttKey, Defaults.STT_PROVIDERS[sttProvider]?.let { keyPlaceholder(sttProvider) } ?: "key")',
        'KeyField(sttKey, Defaults.STT_PROVIDERS[sttProvider]?.let { keyPlaceholder(sttProvider) } ?: "key", secret = true)')
    replace(ui, 'KeyField(apiKey, "API key")', 'KeyField(apiKey, "API key", secret = true)')
    replace(ui, 'private fun KeyField(value: String, placeholder: String, onChange: (String) -> Unit)',
        'private fun KeyField(value: String, placeholder: String, secret: Boolean = false, onChange: (String) -> Unit)')
    replace(ui, '            value = value, onValueChange = onChange, singleLine = true,',
        '''            value = value, onValueChange = onChange, singleLine = true,
            visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (secret) androidx.compose.ui.text.input.KeyboardType.Password else androidx.compose.ui.text.input.KeyboardType.Text),''')
    replace(ui, '                                Text(formattingMode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)',
        '''                                Text(formattingMode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (formattingMode == FormattingMode.PARAGRAPHS) {
                                    Spacer(Modifier.height(10.dp))
                                    Label("Organizzazione dei paragrafi")
                                    Segment(options = listOf("0" to "Auto", "2" to "2", "3" to "3", "4" to "4"),
                                        selected = paragraphMaxSentences.toString(),
                                        onSelect = { paragraphMaxSentences = it.toInt(); persist() })
                                    Text(if (paragraphMaxSentences == 0) "A capo ai cambi di tema riconoscibili, senza un numero fisso di frasi." else "Numero massimo di frasi per paragrafo.", style = MaterialTheme.typography.bodySmall)
                                }
                                if (formattingMode != FormattingMode.ORIGINAL) {
                                    Spacer(Modifier.height(10.dp))
                                    ToggleRowBare("Comandi vocali a capo", spokenBreakCommands) { spokenBreakCommands = it; persist() }
                                    Text("In italiano: pronuncia A capo, Nuova riga o Nuovo paragrafo come comando separato. Per proteggere gli a capo espliciti, queste dettature non vengono riscritte dal modello AI.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }''')
    manifest = root / "android/app/src/main/AndroidManifest.xml"
    replace(manifest, '        <activity\n            android:name=".StyleMemoryActivity"',
        '''        <activity
            android:name=".PlusBackupActivity"
            android:exported="true"
            android:label="Importa in OpenWispr Plus">
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="application/jsonl" />
                <data android:mimeType="application/json" />
                <data android:mimeType="text/plain" />
            </intent-filter>
        </activity>
        <activity
            android:name=".StyleMemoryActivity"''')
    controller = java / "DictationController.kt"
    replace(controller, '                transcript = _transcript.value,\n                text = text,',
        '                transcript = _transcript.value,\n'
        '                text = PlusFormatter.format(text, settings.formattingMode, settings.autoCapitalize, category == AppContext.Category.CODE),')
    replace(controller, 'emit(settings, dropChatTerminalPeriod(polished, category))',
        'emit(settings, if (settings.formattingMode == FormattingMode.ORIGINAL) dropChatTerminalPeriod(polished, category) else polished)')
    replace(controller, 'return dropChatTerminalPeriod(cleaned, category)',
        'return if (settings.formattingMode == FormattingMode.ORIGINAL) dropChatTerminalPeriod(cleaned, category) else cleaned')
    review = java / "RewriteActivity.kt"
    replace(review, '        fun toReview(text: String) {',
        '        fun toReview(rawText: String) {\n'
        '            val text = settings?.let { PlusFormatter.format(rawText, it.formattingMode, it.autoCapitalize, dictationCategory == AppContext.Category.CODE) } ?: rawText')
    replace(review, 'if (englishOnlyCleanup) dropChatTerminalPeriod(cleaned0, category) else cleaned0',
        'if (englishOnlyCleanup && s.formattingMode == FormattingMode.ORIGINAL) dropChatTerminalPeriod(cleaned0, category) else cleaned0')
    replace(review, 'toReview(dropChatTerminalPeriod(polished, category))',
        'toReview(if (s.formattingMode == FormattingMode.ORIGINAL) dropChatTerminalPeriod(polished, category) else polished)')
    replace(controller, '        val cleaned = clean(settings, spoken, isCode)',
        '''        val cleaned = clean(settings, spoken, isCode)
        val explicit = PlusFormatter.spokenBreaks(cleaned,
            settings.spokenBreakCommands && settings.sttLanguage == "it" && settings.formattingMode != FormattingMode.ORIGINAL, isCode)
        if (explicit != cleaned) {
            emit(settings, explicit)
            return
        }''')
    replace(controller, '        if (text.isBlank()) {\n            // A blank result',
        '        if (text.isBlank() && text != "\\n") {\n            // A blank result')
    replace(controller, 'text = PlusFormatter.format(text, settings.formattingMode, settings.autoCapitalize, category == AppContext.Category.CODE),',
        '''text = PlusFormatter.format(
                    if (settings.sttLanguage == "it" && settings.formattingMode != FormattingMode.ORIGINAL && category != AppContext.Category.CODE) PlusFormatter.fixItalianBreakNoun(text) else text,
                    settings.formattingMode, settings.autoCapitalize, category == AppContext.Category.CODE, settings.paragraphMaxSentences),''')
    replace(review, '            val cleaned = if (englishOnlyCleanup && s.formattingMode == FormattingMode.ORIGINAL) dropChatTerminalPeriod(cleaned0, category) else cleaned0',
        '''            val cleaned = if (englishOnlyCleanup && s.formattingMode == FormattingMode.ORIGINAL) dropChatTerminalPeriod(cleaned0, category) else cleaned0
            val explicit = PlusFormatter.spokenBreaks(cleaned,
                s.spokenBreakCommands && s.sttLanguage == "it" && s.formattingMode != FormattingMode.ORIGINAL, isCode)
            if (explicit != cleaned) { toReview(explicit); return }''')
    replace(review, '            val text = settings?.let { PlusFormatter.format(rawText, it.formattingMode, it.autoCapitalize, dictationCategory == AppContext.Category.CODE) } ?: rawText',
        '''            val text = settings?.let {
                val fixed = if (it.sttLanguage == "it" && it.formattingMode != FormattingMode.ORIGINAL && dictationCategory != AppContext.Category.CODE) PlusFormatter.fixItalianBreakNoun(rawText) else rawText
                PlusFormatter.format(fixed, it.formattingMode, it.autoCapitalize, dictationCategory == AppContext.Category.CODE, it.paragraphMaxSentences)
            } ?: rawText''')
    replace(review, 'if (text.isBlank()) { error = "Nothing to insert. Try again."; stage = Stage.ERROR; return }',
        'if (text.isBlank() && text != "\\n") { error = "Nothing to insert. Try again."; stage = Stage.ERROR; return }')
    # Revision 4: portable UI and privacy preferences, without pruning existing audio during restore.
    pending = java / "PendingAudio.kt"
    replace(pending, 'fun setKeepDays(c: Context, days: Int) {',
        'fun setKeepDays(c: Context, days: Int, pruneNow: Boolean = true) {')
    replace(pending, 'prefs(c).edit().putInt("keepDays", days).apply()\n        prune(c)',
        'prefs(c).edit().putInt("keepDays", days).apply()\n        if (pruneNow) prune(c)')
    replace(ui, '        loaded = true',
        '''        keepHistory = DictationHistory.keepHistory(context)
        audioKeepDays = PendingAudio.keepDays(context)
        bubbleScale = BubblePrefs.scale(context); bubbleOpacity = BubblePrefs.opacity(context)
        bubbleOn = BubbleService.isRunning || BubblePrefs.enabled(context)
        loaded = true''')
    tone = java / "AppToneActivity.kt"
    replace(tone, '        AppContext.Category.SOCIAL, AppContext.Category.NOTES,',
        '        AppContext.Category.SOCIAL, AppContext.Category.NOTES,\n        AppContext.Category.GENERIC,')
    # Revision 7: exact Italian vocabulary matching and copyable settings.
    replace(ui, '                SettingsScreen(repo) { lifecycleScope.launch { it() } }',
        '                androidx.compose.foundation.text.selection.SelectionContainer { SettingsScreen(repo) { lifecycleScope.launch { it() } } }')
    vocab_corrector = java / "textproc/VocabCorrector.kt"
    replace(vocab_corrector, 'guardRomanizedHindi: Boolean = false): String {',
        'guardRomanizedHindi: Boolean = false, guardItalian: Boolean = false): String {')
    replace(vocab_corrector, 'val fuzzy: Boolean)', 'val fuzzy: Boolean, val snippet: Boolean, val learned: Boolean)')
    replace(vocab_corrector, 'Target(replacement, ptoks, fuzzy = fuzzy)',
        'Target(replacement, ptoks, fuzzy = fuzzy && !guardItalian, snippet = e.isSnippet, learned = e.learnedAliases.any { it.equals(phrase, ignoreCase = true) } || (e.source == "learned" && !phrase.equals(e.canonical, ignoreCase = true)))')
    replace(vocab_corrector, '                val score = matchScore(window.map { it.norm }, t.tokens)',
        '''                if (guardItalian && !com.voicerewriter.PlusVocab.allow(
                    text.substring(window.first().start, window.last().end), t.replacement, t.snippet, t.learned)) {
                    i++; continue
                }
                val score = matchScore(window.map { it.norm }, t.tokens)''')
    corpus = java / "CorrectionCorpus.kt"
    replace(corpus, '    fun record(c: Context, sample: CorrectionSample) {',
        '    @Synchronized fun record(c: Context, sample: CorrectionSample) {')
    replace(corpus, '    /** Newest-first samples. */', '''    @Synchronized fun upsertReview(c: Context, id: String, sample: CorrectionSample) {
        if (!DictationHistory.keepHistory(c) || sample.final.isBlank()) return
        val f = file(c)
        val rows = if (f.exists()) f.readLines().filter { it.isNotBlank() } else emptyList()
        val entry = sample.toJson().put("reviewId", id)
        val kept = rows.filter { line ->
            val obj = runCatching { JSONObject(line) }.getOrNull()
            obj == null || (obj.optString("reviewId") != id &&
                !(obj.optString("reviewId").isEmpty() && obj.optBoolean("edited") &&
                 obj.optString("category") == sample.category && obj.optString("cleaned") == sample.cleaned &&
                 obj.optString("final") == sample.final))
        }
        writeReviewFile(f, (listOf(entry.toString()) + kept).take(MAX_ENTRIES))
    }

    @Synchronized fun removeReview(c: Context, id: String) {
        val f = file(c)
        if (f.exists()) writeReviewFile(f, f.readLines().filter {
            runCatching { JSONObject(it).optString("reviewId") != id }.getOrDefault(true)
        })
    }

    private fun writeReviewFile(f: File, rows: List<String>) {
        val file = android.util.AtomicFile(f)
        val stream = file.startWrite()
        try {
            stream.write(rows.joinToString("\\n").toByteArray())
            file.finishWrite(stream)
        } catch (e: Exception) { file.failWrite(stream); throw e }
    }

    /** Newest-first samples. */''')
    # Revision 5: independent switch with backward-compatible restore.
    replace(settings, '    val spokenBreakCommands: Boolean = true,',
        '    val spokenBreakCommands: Boolean = true,\n    val italianPrecision: Boolean = true,')
    replace(settings, '        val SPOKEN_BREAKS = booleanPreferencesKey("plusSpokenBreaks")',
        '        val SPOKEN_BREAKS = booleanPreferencesKey("plusSpokenBreaks")\n'
        '        val ITALIAN_PRECISION = booleanPreferencesKey("plusItalianPrecision")')
    replace(settings, '            spokenBreakCommands = p[Keys.SPOKEN_BREAKS] ?: defaults.spokenBreakCommands,',
        '            spokenBreakCommands = p[Keys.SPOKEN_BREAKS] ?: defaults.spokenBreakCommands,\n'
        '            italianPrecision = p[Keys.ITALIAN_PRECISION] ?: true,')
    replace(settings, '            p[Keys.SPOKEN_BREAKS] = s.spokenBreakCommands',
        '            p[Keys.SPOKEN_BREAKS] = s.spokenBreakCommands\n'
        '            p[Keys.ITALIAN_PRECISION] = s.italianPrecision')
    replace(ui, '    var spokenBreakCommands by remember { mutableStateOf(true) }',
        '    var spokenBreakCommands by remember { mutableStateOf(true) }\n'
        '    var italianPrecision by remember { mutableStateOf(true) }')
    replace(ui, '        spokenBreakCommands = s.spokenBreakCommands',
        '        spokenBreakCommands = s.spokenBreakCommands\n        italianPrecision = s.italianPrecision')
    replace(ui, '        paragraphMaxSentences = paragraphMaxSentences, spokenBreakCommands = spokenBreakCommands,',
        '        paragraphMaxSentences = paragraphMaxSentences, spokenBreakCommands = spokenBreakCommands,\n'
        '        italianPrecision = italianPrecision,')
    replace(ui, '                                    ToggleRowBare("Comandi vocali a capo", spokenBreakCommands)',
        '''                                    if (sttLanguage == "it") {
                                        ToggleRowBare("Precisione italiano", italianPrecision) { italianPrecision = it; persist() }
                                        Text("Più contesto per Parakeet, controllo di frasi, domande ed elenchi. Con Media o Completa corregge anche errori grammaticali certi, senza cambiare il significato.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.height(10.dp))
                                    }
                                    ToggleRowBare("Comandi vocali italiani", spokenBreakCommands)''')
    replace(ui, 'In italiano: pronuncia A capo, Nuova riga o Nuovo paragrafo come comando separato. Per proteggere gli a capo espliciti, queste dettature non vengono riscritte dal modello AI.',
        'Pronuncia «punto interrogativo», «punto esclamativo», «a capo», «vai a capo», «nuova riga» o «nuovo paragrafo» come comandi separati. «Punto» resta una parola. Con comandi riconosciuti il Polish viene saltato.')
    replace(ui, '                        NavRow("Help & feedback",',
        '''                        NavRow("Diagnostica dettatura", "Archivio, audio e regole italiane") {
                            context.startActivity(Intent(context, PlusDiagnosticsActivity::class.java))
                        }
                        Divider()
                        NavRow("Help & feedback",''')
    replace(ui, 'Stored on this device · powers personalization', 'Disattivando cancelli anche le prove e gli audio diagnostici')
    replace(ui, '                                keepHistory = it',
        '                                keepHistory = it\n                                if (!it) { PlusDiagnostics.clear(); PlusArchive.clear(context) }')
    replace(ui, '                                    DictationHistory.all(context).forEach',
        '                                    PlusDiagnostics.clear(); PlusArchive.clear(context)\n                                    DictationHistory.all(context).forEach')
    replace(manifest, '    <application\n        android:allowBackup=',
        '    <application\n        android:name=".PlusApplication"\n        android:allowBackup=')
    replace(manifest, '        <activity\n            android:name=".PlusBackupActivity"',
        '''        <activity android:name=".PlusDiagnosticsActivity" android:exported="false"
            android:label="Laboratorio dettatura" />
        <activity
            android:name=".PlusBackupActivity"''')
    replace(review, '            val s = repo.get(); settings = s', """            val s = repo.get()
            if (PlusArchive.week(this@RewriteActivity) && (s.sttProvider != "local" || s.provider != "local")) {
                error = "Laboratorio attivo. Seleziona voce e Polish locali o chiudi la settimana."
                stage = Stage.ERROR
                return@LaunchedEffect
            }
            settings = s""")
    # Preserve the specific raw sample *before* vocabulary normalization, if the user opted in.
    replace(review, '    private var clipboardSnapshot: ClipData? = null',
        '''    private var clipboardSnapshot: ClipData? = null
    private var diagnosticAudio: ShortArray? = null
    private var diagnosticMode = 0
    private var diagnosticTicket = -1L
    private var diagnosticRaw = ""
    private var diagnosticVocab = ""
    private var diagnosticModel: String? = null
    private var diagnosticStatus = ""
    private var diagnosticProfile = ""
    private var diagnosticParagraphMax = 2
    private var diagnosticStartedNanos = 0L
    private var diagnosticProcessingMs = -1L
    private var dictatedCommands = false''')
    replace(review, '            error = null; notice = null; output = ""; finalText = ""\n            recId?.let { PendingAudio.claim(it) }',
        '            diagnosticStartedNanos = System.nanoTime(); diagnosticProcessingMs = -1L\n            error = null; notice = null; output = ""; finalText = ""\n            recId?.let { PendingAudio.claim(it) }')
    replace(review, '            finalText = text; editText = text; countdown = 1f; editing = false',
        '            if (diagnosticStartedNanos > 0L) diagnosticProcessingMs = (System.nanoTime() - diagnosticStartedNanos) / 1_000_000L\n            finalText = text; editText = text; countdown = 1f; editing = false')
    replace(review, '                    val guardHindi = isTransliteratingModel(s)',
        '''                    diagnosticMode = PlusArchive.start(this@RewriteActivity)
                    diagnosticAudio = if (diagnosticMode == 2) samples else null
                    diagnosticTicket = if (diagnosticMode > 0) Long.MAX_VALUE else PlusDiagnostics.begin()
                    diagnosticRaw = if (diagnosticTicket >= 0) raw else ""
                    val guardHindi = isTransliteratingModel(s)''')
    replace(review, '            transcript = spoken; output = ""; error = null; notice = null',
        '''            transcript = spoken; output = ""; error = null; notice = null
            diagnosticVocab = if (diagnosticTicket >= 0) spoken else ""
            diagnosticModel = null
            diagnosticStatus = "Polish non eseguito"
            diagnosticParagraphMax = s.paragraphMaxSentences
            diagnosticProfile = (if (s.sttProvider == "local") "Voce locale" else "Voce cloud") +
                " · " + (if (s.provider == "local") "Polish locale" else "Polish cloud") +
                " · " + s.polishLevel.label + " · " + s.formattingMode.label + (if (s.sttProvider == "local") " · " + OnDeviceStt.resolveModel(s.sttModel, s.sttLanguage).take(60) else "") + (if (s.provider == "local") " · " + s.model.take(60) + " · T=" + s.temperature else "")
            dictatedCommands = false''')
    replace(review, '        if (!enqueued) setClipboard(result)',
        '''        if (!enqueued) setClipboard(result)
        if (diagnosticTicket >= 0) {
            val capture = PlusDiagnostics.Sample(diagnosticRaw, diagnosticVocab, diagnosticModel,
                diagnosticStatus, result, if (enqueued) PlusDiagnostics.PENDING else "Copiato negli appunti", diagnosticProfile, diagnosticParagraphMax, diagnosticProcessingMs)
            if (diagnosticMode > 0 && PlusArchive.mode(this) > 0)
                PlusArchive.save(this, capture, diagnosticAudio, dictationCategory.key)
            diagnosticAudio = null
            PlusDiagnostics.save(if (diagnosticMode > 0) PlusDiagnostics.begin() else diagnosticTicket, diagnosticRaw, diagnosticVocab, diagnosticModel,
                diagnosticStatus, result, diagnosticProfile,
                if (enqueued) PlusDiagnostics.PENDING else "Copiato negli appunti")
            diagnosticTicket = -1L
            diagnosticRaw = ""; diagnosticVocab = ""; diagnosticModel = null; diagnosticStartedNanos = 0L; diagnosticProcessingMs = -1L
        }''')
    service = java / "OpenWisprAccessibilityService.kt"
    replace(service, '                setClipboard(t)\n                // Say what happened.',
        '''                setClipboard(t)
                PlusDiagnostics.delivered(t, "Nessun campo disponibile. Copiato negli appunti")
                // Say what happened.''')
    replace(service, '            // Worth distinguishing: the paste path leaves the dictation on the clipboard,',
        '''            PlusDiagnostics.delivered(text, if (viaPaste) "Incollato nel campo" else "Inserito nel campo")
            // Worth distinguishing: the paste path leaves the dictation on the clipboard,''')
    replace(review, '            if (explicit != cleaned) { toReview(explicit); return }',
        '''            if (explicit != cleaned) {
                dictatedCommands = true
                diagnosticStatus = "Polish saltato per conservare i comandi vocali"
                toReview(explicit); return
            }''')
    replace(controller, '            emit(settings, explicit)', '            emit(settings, explicit, explicitCommands = true)')
    replace(controller, '    private fun emit(settings: Settings, text: String) {',
        '    private fun emit(settings: Settings, text: String, explicitCommands: Boolean = false) {')
    replace(controller, '''text = PlusFormatter.format(
                    if (settings.sttLanguage == "it" && settings.formattingMode != FormattingMode.ORIGINAL && category != AppContext.Category.CODE) PlusFormatter.fixItalianBreakNoun(text) else text,
                    settings.formattingMode, settings.autoCapitalize, category == AppContext.Category.CODE, settings.paragraphMaxSentences),''',
        '''text = settings.plusFormat(text, category == AppContext.Category.CODE, explicitCommands, PlusRules.current(appContext)),''')
    replace(review, '''            val text = settings?.let {
                val fixed = if (it.sttLanguage == "it" && it.formattingMode != FormattingMode.ORIGINAL && dictationCategory != AppContext.Category.CODE) PlusFormatter.fixItalianBreakNoun(rawText) else rawText
                PlusFormatter.format(fixed, it.formattingMode, it.autoCapitalize, dictationCategory == AppContext.Category.CODE, it.paragraphMaxSentences)
            } ?: rawText''',
        '''            val text = settings?.plusFormat(rawText, dictationCategory == AppContext.Category.CODE, dictatedCommands, PlusRules.current(this@RewriteActivity)) ?: rawText''')
    replace(review, 'VocabCorrector.correct(raw, vocab, guardHindi)',
        'PlusVocab.correct(raw, vocab, guardHindi, s.sttLanguage == "it")')
    replace(controller, 'VocabCorrector.correct(raw, vocab, guardHindi)',
        'PlusVocab.correct(raw, vocab, guardHindi, settings.sttLanguage == "it")')
    # Preserve intentional repetitions. Reject lossy or fabricated polish in both voice paths.
    rewrite_engine = java / "RewriteEngine.kt"
    replace(rewrite_engine, '    fun cleanOutput(s: String): String {',
        '''    fun cleanOutput(s: String): String = cleanOutput(s, false)

    fun cleanOutput(s: String, keepRepetitions: Boolean): String {''')
    replace(rewrite_engine, '        t = collapseRepetition(t)',
        '        if (!keepRepetitions) t = collapseRepetition(t)')
    for file, cfg, out in [(review, "s", "output"), (controller, "settings", "_output.value")]:
        replace(file, 'val prompt = buildString {', 'val precise = ' + cfg + '.useItalianPrecision(isCode)\n'
            '                val prompt = if (precise) ' + cfg + '.italianPrompt(tone, examples) else buildString {')
        replace(file, 'val polished = RewriteEngine.cleanOutput(' + out + ')',
            'val polished = RewriteEngine.cleanOutput(' + out + ', precise)\n'
            '                        val acceptedPolish = if (precise && ' + cfg + '.useItalianGrammar(isCode)) ItalianGrammar.faithful(cleaned, polished)\n'
            '                            else if (precise) ItalianPunctuation.faithful(cleaned, polished)\n'
            '                            else !ItalianPunctuation.echoesPrompt(cleaned, polished) && RewriteEngine.preservesContent(cleaned, polished, relaxed)')
        replace(file, 'if (polished.isBlank() || !RewriteEngine.preservesContent(cleaned, polished, relaxed)) {',
            ('''if (diagnosticTicket >= 0) {
                            diagnosticModel = polished
                            diagnosticStatus = if (polished.isNotBlank() && acceptedPolish) "Polish applicato"
                                else "Proposta scartata dal controllo di fedeltà"
                        }
                        ''' if file == review else '') + 'if (polished.isBlank() || !acceptedPolish) {')
    replace(review, 'notice = "Couldn\'t polish. Using the cleaned text."',
        'diagnosticStatus = "Polish non disponibile. Usata la trascrizione"\\n                        notice = "Couldn\'t polish. Using the cleaned text."'.replace('\\n','\n'))

    # Italian Parakeet only: preserve more context without unbounded single-pass decoding.
    segmenter = java / "PauseSegmenter.kt"
    recorder_file = java / "AudioRecorder.kt"
    replace(segmenter, '    private val silenceProb: Float = 0.35f,',
        '''    private val silenceProb: Float = 0.35f,
    private val keepTailSamples: Int = 0,''')
    replace(segmenter, '        const val SAMPLE_RATE = 16_000',
        '''        const val SAMPLE_RATE = 16_000

        fun italianPrecision() = PauseSegmenter(
            cutSilenceSamples = SAMPLE_RATE,
            minPieceSamples = 16 * SAMPLE_RATE,
            maxPieceSamples = 36 * SAMPLE_RATE,
            fallbackWindowSamples = 10 * SAMPLE_RATE,
            keepTailSamples = 2 * SAMPLE_RATE,
        )''')
    replace(segmenter, '            var best = lo // earliest of equally quiet frames',
        '''            if (keepTailSamples > 0) {
                // Pick the middle of a sustained quiet interval in the 26–34 s window.
                // Keep at least 2 s of audio after a forced cut for the next decode.
                val start = maxOf(firstOfPiece + 1, frames - fallbackWindowSamples / frame)
                val end = frames - (keepTailSamples + frame - 1) / frame
                if (start < end) {
                    var longest = 0
                    var run = 0
                    var middle = start
                    var quietest = start
                    for (f in start until end) {
                        val p = recent[f - firstOfPiece]
                        if (p < recent[quietest - firstOfPiece]) quietest = f
                        run = if (p < silenceProb) run + 1 else 0
                        if (run > longest) {
                            longest = run
                            middle = f + 1 - (run + 1) / 2
                        }
                    }
                    val boundary = if (longest >= 3) middle else quietest
                    return cutAt(boundary * frame)
                }
            }
            var best = lo // earliest of equally quiet frames''')
    replace(recorder_file, '    var onPiece: ((ShortArray) -> Unit)? = null',
        '''    var onPiece: ((ShortArray) -> Unit)? = null
    var useItalianContext: Boolean = false''')
    replace(recorder_file, '        segmenter = if (onPiece != null) PauseSegmenter() else null',
        '''        segmenter = when {
            onPiece == null -> null
            useItalianContext -> PauseSegmenter.italianPrecision()
            else -> PauseSegmenter()
        }''')
    replace(review, '            audioRecorder.onPiece = liveStt?.let',
        '''            audioRecorder.useItalianContext = s.sttLanguage == "it" && s.italianPrecision && s.formattingMode != FormattingMode.ORIGINAL
            audioRecorder.onPiece = liveStt?.let''')
    replace(controller, '        recorder.onPiece = live?.let',
        '''        recorder.useItalianContext = settings.sttLanguage == "it" && settings.italianPrecision && settings.formattingMode != FormattingMode.ORIGINAL
        recorder.onPiece = live?.let''')

    # Plus: apply the saved temperature only to local Italian precision dictation.
    # The caller selects the prompt only for eligible dictations, never for code/rewrites.
    local_llm = java / "LocalLlmEngine.kt"
    llm_root = root / "android/llm/src/main"
    llm_api = llm_root / "java/com/arm/aichat/InferenceEngine.kt"
    llm_impl = llm_root / "java/com/arm/aichat/internal/InferenceEngineImpl.kt"
    llm_cpp = llm_root / "cpp/ai_chat.cpp"
    replace(local_llm, '        val isFinetune = settings.model == LlmModelManager.FINETUNE_MODEL_ID',
        '''        val preciseItalian = settings.provider == "local" && settings.sttLanguage == "it" &&
            prompt.startsWith(ItalianPunctuation.PROMPT)
        val isFinetune = settings.model == LlmModelManager.FINETUNE_MODEL_ID''')
    replace(local_llm, '            engine.setSystemPrompt(system)',
        '''            if (preciseItalian) {
                val temp = settings.temperature.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.2
                engine.setSystemPromptWithTemperature(system, temp.toFloat())
            } else {
                engine.setSystemPrompt(system)
            }''')
    replace(local_llm, '|| RewriteEngine.looksRepeating(acc)) {',
        '''||
                        // Italian lists and questions may legitimately share the same first words.
                        ((!preciseItalian || acc.length > text.length + 64) && RewriteEngine.looksRepeating(acc))) {''')
    # Preserve the old API and leave test doubles and other InferenceEngine implementations valid.
    replace(llm_api, '    suspend fun setSystemPrompt(systemPrompt: String)',
        '''    suspend fun setSystemPrompt(systemPrompt: String)

    suspend fun setSystemPromptWithTemperature(systemPrompt: String, temperature: Float) {
        setSystemPrompt(systemPrompt)
    }''')
    replace(llm_impl, '    private external fun processSystemPrompt(systemPrompt: String): Int',
        '''    private external fun processSystemPrompt(systemPrompt: String): Int

    private external fun setSamplerTemperature(temperature: Float): Int''')
    replace(llm_impl, '    override suspend fun setSystemPrompt(prompt: String) =',
        '''    override suspend fun setSystemPrompt(prompt: String) =
        setSystemPromptWithTemperature(prompt, 0.3f)

    override suspend fun setSystemPromptWithTemperature(systemPrompt: String, temperature: Float) {
        val prompt = systemPrompt''')
    replace(llm_impl, '            Log.i(TAG, "Sending system prompt...")',
        '''            // prepare() and rebuildContext() start every conversation at 0.3.
            // Swap samplers before prefill on the same serialized dispatcher as inference.
            if (temperature != 0.3f) {
                check(setSamplerTemperature(temperature) == 0) { "Unable to set sampler temperature" }
            }
            Log.i(TAG, "Sending system prompt...")''')
    replace(llm_impl, '    /**\n     * Send plain text user prompt to LLM, which starts generating tokens in a [Flow]',
        '''    }

    /**
     * Send plain text user prompt to LLM, which starts generating tokens in a [Flow]''')
    replace(llm_cpp, 'extern "C"\nJNIEXPORT jint JNICALL\nJava_com_arm_aichat_internal_InferenceEngineImpl_processSystemPrompt(',
        '''extern "C"
JNIEXPORT jint JNICALL
Java_com_arm_aichat_internal_InferenceEngineImpl_setSamplerTemperature(
        JNIEnv *, jobject, jfloat temperature
) {
    if (!g_model || !g_context || !g_sampler || !(temperature >= 0.0f && temperature <= 1.0f)) return 1;
    auto *replacement = new_sampler(temperature);
    if (!replacement) return 2;
    common_sampler_free(g_sampler);
    g_sampler = replacement;
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_arm_aichat_internal_InferenceEngineImpl_processSystemPrompt(''')
    # Remove raw prompts, output and token payloads from Android logs. Retain timing counters.
    for marker in ('userTail=', 'Log.i("LocalLlmEngine", "raw='):
        line, = [s for s in read(local_llm).splitlines() if marker in s]
        replace(local_llm, line + '\n', '')
    for marker in ('Formatted and added %s message', 'System prompt received:', 'User prompt received:',
                   'cached: `%s`', 'append to cache', 'IS EOG!'):
        line, = [s for s in read(llm_cpp).splitlines() if marker in s]
        replace(llm_cpp, line + '\n', '')
    for tokens in ('system_tokens', 'user_tokens'):
        replace(llm_cpp, '    for (auto id: ' + tokens + ') {\n' +
            r'        LOGv("token: `%s`\t -> `%d`", common_token_to_piece(g_context, id).c_str(), id);' +
            '\n    }\n', '')

    replace(local_llm, '            system = RewriteEngine.buildLocalSystemPrompt(settings)',
        '            system = RewriteEngine.buildLocalSystemPrompt(settings) + if (preciseItalian) "\\n" + prompt else ""')
    replace(local_llm, '            user = RewriteEngine.buildLocalUserContent(prompt, text) +',
        '            user = (if (preciseItalian) text else RewriteEngine.buildLocalUserContent(prompt, text)) +')
    bubble = java / "BubbleView.kt"
    replace(bubble, 'val alpha = if (!dimmed) 255 else if (dark) 204 else 184', 'val alpha = 255')
    replace(bubble, 'fillPaint.color = surface()\n        shadow(9f, 4f, if (dark) 0xA6000000.toInt() else 0x4D5A4232)\n        roundRect(canvas, content, fillPaint)\n        fillPaint.clearShadowLayer()\n        edgePaint.color = edge()\n        edgePaint.strokeWidth = dp(1f)\n        scratch.set(content)\n        scratch.inset(dp(0.5f), dp(0.5f))\n        roundRect(canvas, scratch, edgePaint)\n        drawMark(canvas, markColor())', 'fillPaint.color = 0xFFFFAD76.toInt()\n        fillPaint.clearShadowLayer()\n        roundRect(canvas, content, fillPaint)\n        edgePaint.color = 0xFF612908.toInt()\n        edgePaint.strokeWidth = dp(1f)\n        roundRect(canvas, content, edgePaint)\n        drawMark(canvas, 0xFF321605.toInt())')
    from ui_italiano import apply_ui
    apply_ui(java, read, replace, changes)
    gradle = root / "android/app/build.gradle.kts"
    replace(gradle, 'applicationId = "com.voicerewriter"',
        'applicationId = "it.giacmartino.openwispr.plus.next"')
    regex_replace(gradle, r'^(\s*versionCode = )(\d+)$',
        lambda m: m[1] + str(int(m[2]) * 1000 + args.revision))
    regex_replace(gradle, r'^(\s*versionName = ")([^"]+)("$)',
        lambda m: m[1] + m[2] + f"-plus.{args.revision}" + m[3])
    strings = root / "android/app/src/main/res/values/strings.xml"
    for key in ["app_name", "process_text_label"]:
        replace(strings, f'<string name="{key}">OpenWispr</string>',
            f'<string name="{key}">OpenWispr Plus {args.revision}</string>')
    for old,new in {
        "Dictation":"Dettatura",
        r"On \u00b7 tap to turn off":"Attiva · tocca per disattivare",
        r"Off \u00b7 tap for Settings":"Disattivata · tocca per le impostazioni",
        r"Dictation off. Banking apps should work now. Turn it back on in Settings \u203a Accessibility \u203a OpenWispr.":"Dettatura disattivata. Riattivala in Impostazioni › Accessibilità › OpenWispr.",
        "Lets OpenWispr show the dictation bubble when you tap a text field, and type dictated and rewritten text directly into it.":"Consente a OpenWispr di mostrare la bolla e inserire il testo dettato nel campo attivo."
    }.items():
        replace(strings, ">"+old+"</string>", ">"+new+"</string>")
    for source in sorted((HERE / "src").glob("*")):
        if source.suffix not in (".java", ".kt"): continue
        dest = java / source.name
        if dest.exists():
            raise ValueError(f"{dest}: already exists; start from a clean upstream checkout")
        changes[dest] = source.read_text(encoding="utf-8")
    test_dir = root / "android/app/src/test/java/com/voicerewriter"
    for source in sorted((HERE / "tests").glob("*.kt")):
        dest = test_dir / source.name
        if dest.exists():
            raise ValueError(f"{dest}: already exists; start from a clean upstream checkout")
        if not dest.parent.is_dir():
            raise ValueError(f"{dest.parent}: upstream test directory missing")
        changes[dest] = source.read_text(encoding="utf-8")
except (OSError, ValueError) as error:
    print(f"INCOMPATIBLE UPSTREAM: {error}", file=sys.stderr)
    sys.exit(2)

if not args.check:
    for path, content in changes.items():
        path.write_text(content, encoding="utf-8")
for path in changes:
    print(("Checked" if args.check else "Patched") + " " + str(path.relative_to(root)))
print("Overlay OK. Android build and device checks are still required.")

