package com.voicerewriter

internal fun Settings.useItalianPrecision(code: Boolean) =
    italianPrecision && sttLanguage == "it" && !code && formattingMode != FormattingMode.ORIGINAL

internal fun Settings.useItalianGrammar(code: Boolean) = useItalianPrecision(code) &&
    (polishLevel == PolishLevel.MEDIUM || polishLevel == PolishLevel.FULL)

internal fun Settings.plusFormat(text: String, code: Boolean, explicit: Boolean, rules: PlusRules.Pack? = null): String {
    val result = if (sttLanguage == "it" && formattingMode != FormattingMode.ORIGINAL && !code) {
        val fixed = PlusFormatter.fixItalianBreakNoun(text)
        val punctuated = if (italianPrecision) ItalianPunctuation.finish(fixed, explicit) else fixed
        val repaired = if (useItalianGrammar(code) && !explicit) ItalianGrammar.repair(punctuated) else punctuated
        rules?.transform(repaired) ?: repaired
    } else text
    return PlusFormatter.format(result, formattingMode, autoCapitalize, code, paragraphMaxSentences)
}

internal fun Settings.italianPrompt(tone: String, examples: String) = buildString {
    append(if (useItalianGrammar(false)) ItalianPunctuation.PROMPT.replace("stesse parole", "stesse informazioni") else ItalianPunctuation.PROMPT)
    if (useItalianGrammar(false)) append(" Correggi solo errori grammaticali certi: congiuntivi, concordanze, articoli e apostrofi. Non parafrasare. Conserva nomi, negazioni, tempi logici e dati numerici.")
    when (polishLevel) {
        PolishLevel.FULL -> append(" Controlla l’intero periodo, distingui cause e domande, preserva le subordinate e separa le frasi autonome.")
        PolishLevel.MEDIUM -> append(" Ricomponi solo le frasi spezzate con sicurezza.")
        else -> append(" Intervieni il minimo necessario.")
    }
    if (tone.isNotBlank()) append("\nStile richiesto: ").append(tone)
    if (examples.isNotEmpty()) append("\n").append(examples)
}

