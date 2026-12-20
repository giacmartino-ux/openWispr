package com.voicerewriter

internal fun Settings.useItalianPrecision(code: Boolean) =
    italianPrecision && sttLanguage == "it" && !code && formattingMode != FormattingMode.ORIGINAL

internal fun Settings.plusFormat(text: String, code: Boolean, explicit: Boolean, rules: PlusRules.Pack? = null): String {
    val result = if (sttLanguage == "it" && formattingMode != FormattingMode.ORIGINAL && !code) {
        val fixed = PlusFormatter.fixItalianBreakNoun(text)
        val repaired = if (italianPrecision) ItalianPunctuation.finish(fixed, explicit) else fixed
        rules?.transform(repaired) ?: repaired
    } else text
    return PlusFormatter.format(result, formattingMode, autoCapitalize, code, paragraphMaxSentences)
}

internal fun Settings.italianPrompt(tone: String, examples: String) = buildString {
    append(ItalianPunctuation.PROMPT)
    when (polishLevel) {
        PolishLevel.FULL -> append(" Controlla l’intero periodo, distingui cause e domande, preserva le subordinate e separa le frasi autonome.")
        PolishLevel.MEDIUM -> append(" Ricomponi solo le frasi spezzate con sicurezza.")
        else -> append(" Intervieni il minimo necessario.")
    }
    if (tone.isNotBlank()) append("\nStile richiesto: ").append(tone)
    if (examples.isNotEmpty()) append("\n").append(examples)
}
