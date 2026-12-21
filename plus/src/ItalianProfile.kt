package com.voicerewriter

internal fun Settings.useItalianPrecision(code: Boolean) =
    italianPrecision && sttLanguage == "it" && !code && formattingMode != FormattingMode.ORIGINAL

internal fun Settings.useItalianGrammar(code: Boolean) = useItalianPrecision(code) &&
    (polishLevel == PolishLevel.MEDIUM || polishLevel == PolishLevel.FULL)

internal fun Settings.plusFormat(text: String, code: Boolean, explicit: Boolean, rules: PlusRules.Pack? = null): String {
    val result = if (sttLanguage == "it" && formattingMode != FormattingMode.ORIGINAL && !code) {
        val fixed = PlusFormatter.fixItalianBreakNoun(text)
        val punctuated = if (italianPrecision) ItalianPunctuation.finish(fixed, explicit) else fixed
        val repaired = if (useItalianGrammar(code)) {
            if (explicit) punctuated.split("\n").joinToString("\n"){ ItalianGrammar.repair(it) } else ItalianGrammar.repair(punctuated)
        } else punctuated
        val listed = if (italianPrecision) ItalianEditorial.repair(ItalianQuantities.repair(repaired)) else repaired
        rules?.transform(listed) ?: listed
    } else text
    return PlusFormatter.format(result, formattingMode, autoCapitalize, code, paragraphMaxSentences)
}

internal fun Settings.italianPrompt(tone: String, examples: String) = buildString {
    append(ItalianPunctuation.PROMPT)
    if (useItalianGrammar(false)) append(" Correggi ortografia, vocali finali palesemente errate, articoli, accordi, congiuntivi e reggenze. Ricostruisci i periodi spezzati. Usa cifre per quantità esplicite; interpreta i comandi vocali. Non inventare o cambiare informazioni.")
    else append(" Conserva esattamente ogni parola.")
    when (polishLevel) {
        PolishLevel.FULL -> append(" Rendi scorrevole la sintassi dello scritto, anche ricomponendo la frase, senza cambiare senso.")
        PolishLevel.MEDIUM -> append(" Correggi gli errori certi e unisci le frasi spezzate.")
        else -> append(" Intervieni il minimo necessario.")
    }
    if (formattingMode == FormattingMode.PARAGRAPHS && paragraphMaxSentences == 0) append(" Un paragrafo per argomento, non dopo un numero fisso di frasi. Mantieni insieme i periodi collegati; va a capo se cambia il tema.")
    if (tone.isNotBlank()) append("\nStile richiesto: ").append(tone)
    if (examples.isNotEmpty()) append("\n").append(examples)
}

