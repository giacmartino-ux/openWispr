package com.voicerewriter;
public final class FormatterCheck {
    private static int count = 0;
    private static void test(String expected, String actual) {
        count++;
        if (!expected.equals(actual)) throw new AssertionError("Expected: ["+expected+"]\nActual: ["+actual+"]");
    }
    public static void main(String[] args) {
        test("Oggi sto bene. come stai?", PlusFormatter.format("Oggi sto bene. come stai?", FormattingMode.ORIGINAL, true, false));
        test("Oggi sto bene.\nCome stai?\nBene!", PlusFormatter.format("Oggi sto bene. come stai? bene!", FormattingMode.SENTENCES, true, false));
        test("Il dott. Rossi arriva.\nPoi esce.", PlusFormatter.format("Il dott. Rossi arriva. Poi esce.", FormattingMode.SENTENCES, true, false));
        test("Il valore è 3.14.\nVisita https://esempio.it.\nPoi scrivi.", PlusFormatter.format("Il valore è 3.14. Visita https://esempio.it. Poi scrivi.", FormattingMode.SENTENCES, true, false));
        test("G. Martino arriva.\nPoi parte.", PlusFormatter.format("G. Martino arriva. Poi parte.", FormattingMode.SENTENCES, true, false));
        test("Disse «ciao!».\nPoi uscì.", PlusFormatter.format("Disse «ciao!». Poi uscì.", FormattingMode.SENTENCES, true, false));
        test("Primo.\nSecondo?", PlusFormatter.format("Primo.\n\nSecondo?", FormattingMode.SENTENCES, true, false));
        test("A. b.", PlusFormatter.format("A. b.", FormattingMode.SENTENCES, false, true));
        test("Oggi fa freddo. Ho preso una giacca.\nCambio argomento. Domani lavoro.", PlusFormatter.format("Oggi fa freddo. Ho preso una giacca. Cambio argomento. Domani lavoro.", FormattingMode.PARAGRAPHS, true, false));
        test("1. Primo elemento.\n2. Secondo.", PlusFormatter.format("1. Primo elemento.\n2. Secondo.", FormattingMode.SENTENCES, true, false));
        test("Primo.\nsecondo.", PlusFormatter.format("Primo. secondo.", FormattingMode.SENTENCES, false, false));
        test("Faccio una prova. Vediamo se funziona. Non voglio troppi punti.\nProviamo anche il punto interrogativo.\nCosa ne dici?\nAdesso faccio una seconda prova.", PlusFormatter.format("Faccio una prova. Vediamo se funziona. Non voglio troppi punti. Proviamo anche il punto interrogativo. Cosa ne dici? Adesso faccio una seconda prova.", FormattingMode.PARAGRAPHS, true, false));
        test("Prima frase. Seconda frase.\nTerza frase. Quarta frase.", PlusFormatter.format("Prima frase. Seconda frase. Terza frase. Quarta frase.", FormattingMode.PARAGRAPHS, true, false, 2));
        test("Prima frase. Seconda frase. Terza frase. Quarta frase.", PlusFormatter.format("Prima frase. Seconda frase. Terza frase. Quarta frase.", FormattingMode.PARAGRAPHS, true, false, 4));
        test("Cosa ne dici?\nIo sto bene.\nSei pronto?", PlusFormatter.format("Cosa ne dici? Io sto bene. Sei pronto?", FormattingMode.PARAGRAPHS, true, false));
        test("Oggi sto bene.\nDomani vado al mare.", PlusFormatter.spokenBreaks("Oggi sto bene. A capo. Domani vado al mare.", true, false));
        test("Primo.\nSecondo.", PlusFormatter.spokenBreaks("Primo. La capo. Secondo.", true, false));
        test("Oggi lavoro\nDomani riposo.", PlusFormatter.spokenBreaks("Oggi lavoro, nuovo paragrafo, Domani riposo.", true, false));
        test("Prima.\nSeconda.", PlusFormatter.spokenBreaks("Prima. Vai a capo. Seconda.", true, false));
        test("Voglio capire l'a capo regolare. Non devi andare a capo ogni volta.", PlusFormatter.spokenBreaks("Voglio capire l'a capo regolare. Non devi andare a capo ogni volta.", true, false));
        test("Il comando «a capo» è utile. scrivi la parola a capo.", PlusFormatter.spokenBreaks("Il comando «a capo» è utile. scrivi la parola a capo.", true, false));
        test("Ciao. A capo. Ciao.", PlusFormatter.spokenBreaks("Ciao. A capo. Ciao.", false, false));
        test("Ciao. A capo. Ciao.", PlusFormatter.spokenBreaks("Ciao. A capo. Ciao.", true, true));
        test("Ciao.\n", PlusFormatter.format(PlusFormatter.spokenBreaks("Ciao. A capo.", true, false), FormattingMode.PARAGRAPHS, true, false, 3));
        test("\nCiao.", PlusFormatter.format(PlusFormatter.spokenBreaks("A capo. Ciao.", true, false), FormattingMode.PARAGRAPHS, true, false));
        test("\n", PlusFormatter.spokenBreaks("A capo.", true, false));
        test("Visita https://esempio.it.\nIl dott. Rossi arriva.", PlusFormatter.format("Visita https://esempio.it. Il dott. Rossi arriva.", FormattingMode.SENTENCES, true, false));
        test("Vediamo se funziona l'a capo regolare.", PlusFormatter.fixItalianBreakNoun("Vediamo se funziona la capo regolare."));
        test("La capo del gruppo.", PlusFormatter.fixItalianBreakNoun("La capo del gruppo."));
        test("L'a capo automatico è utile.", PlusFormatter.fixItalianBreakNoun("La capo automatico è utile."));
        System.out.println("OK: " + count + " formatter tests");
    }
}
