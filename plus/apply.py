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
    tone = java / "AppToneActivity.kt"
    replace(tone, '        AppContext.Category.SOCIAL, AppContext.Category.NOTES,',
        '        AppContext.Category.SOCIAL, AppContext.Category.NOTES,\n        AppContext.Category.GENERIC,')
    gradle = root / "android/app/build.gradle.kts"
    replace(gradle, 'applicationId = "com.voicerewriter"',
        'applicationId = "it.giacmartino.openwispr.plus"')
    regex_replace(gradle, r'^(\s*versionCode = )(\d+)$',
        lambda m: m[1] + str(int(m[2]) * 1000 + args.revision))
    regex_replace(gradle, r'^(\s*versionName = ")([^"]+)("$)',
        lambda m: m[1] + m[2] + f"-plus.{args.revision}" + m[3])
    strings = root / "android/app/src/main/res/values/strings.xml"
    for key in ["app_name", "process_text_label"]:
        replace(strings, f'<string name="{key}">OpenWispr</string>',
            f'<string name="{key}">OpenWispr Plus</string>')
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
