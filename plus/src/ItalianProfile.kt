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
    if (useItalianGrammar(false)) append(" Correggi errori grammaticali e ortografici certi: congiuntivi, concordanze, articoli, apostrofi, preposizioni richieste dal verbo, parole chiaramente mal scritte e frasi spezzate. Ricostruisci l’intero periodo: non spezzare subordinate, preposizioni o verbo e complemento. Trasforma date complete e quantità degli acquisti in cifre; per elenchi espliciti usa una voce per riga. Non parafrasare. Conserva nomi, negazioni, tempi logici e valori numerici.")
    else append(" Conserva esattamente ogni parola.")
    when (polishLevel) {
        PolishLevel.FULL -> append(" Controlla l’intero periodo, distingui cause e domande, preserva le subordinate e separa le frasi autonome.")
        PolishLevel.MEDIUM -> append(" Ricomponi solo le frasi spezzate con sicurezza.")
        else -> append(" Intervieni il minimo necessario.")
    }
    if (formattingMode == FormattingMode.PARAGRAPHS && paragraphMaxSentences == 0) append(" Separa i paragrafi solo a un cambio effettivo di argomento; mantieni insieme le frasi sullo stesso tema, senza contare le frasi.")
    if (tone.isNotBlank()) append("\nStile richiesto: ").append(tone)
    if (examples.isNotEmpty()) append("\n").append(examples)
}

