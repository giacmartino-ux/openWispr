package com.voicerewriter;

/** A final formatting pass, independent from cloud or local speech and polish engines. */
public enum FormattingMode {
    ORIGINAL("original", "Continuo", "Mantiene il comportamento originale di OpenWispr."),
    SENTENCES("sentences", "Frasi", "Una frase completa per riga, senza righe vuote."),
    PARAGRAPHS("paragraphs", "Paragrafi", "Rispetta gli a capo esistenti e raggruppa le frasi per cambi di tema e lunghezza.");

    public final String key;
    public final String label;
    public final String description;

    FormattingMode(String key, String label, String description) {
        this.key = key;
        this.label = label;
        this.description = description;
    }

    public static FormattingMode from(String key) {
        for (FormattingMode mode : values()) if (mode.key.equals(key)) return mode;
        return ORIGINAL;
    }
}
