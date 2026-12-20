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
        System.out.println("OK: " + count + " formatter tests");
    }
}
