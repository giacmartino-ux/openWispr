package com.voicerewriter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.HashSet;
import java.util.Arrays;
import java.util.regex.Pattern;

/** Formatting only: never calls a model, never deletes spoken words, never touches code. */
public final class PlusFormatter {
    private PlusFormatter() {}

    private static final Set<String> ABBREVIATIONS = new HashSet<>(Arrays.asList(
        "dott", "dott.ssa", "prof", "prof.ssa", "sig", "sig.ra", "sig.na",
        "avv", "ing", "arch", "on", "mons", "s", "sant", "sr", "fr", "p",
        "art", "n", "pag", "pagg", "cap", "fig", "es", "dr", "mr", "mrs", "ms",
        "st", "vs", "cfr", "tel", "a.c", "d.c"));
    private static final Pattern SHIFT = Pattern.compile(
        "^(?:cambio (?:completamente |nuovamente )?argomento|cambiamo argomento|"
        + "a proposito|passando ad altro|passiamo ad altro|un['’]altra cosa|"
        + "per quanto riguarda|quanto a|d['’]altra parte|a questo punto|"
        + "in conclusione|infine|adesso (?:facciamo|faccio|vorrei|passiamo)|"
        + "ora (?:vorrei|passiamo)|a parte questo)(?:\\b|$)",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern PROTECTED_START = Pattern.compile(
        "^(?:https?://|www\\.|[^\\s]+@[^\\s]+\\.[^\\s]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern WORDS = Pattern.compile("\\s+");
    private static final Pattern LIST = Pattern.compile("^\\s*(?:[-*•]\\s+|\\d+[.)]\\s+)");

    public static String format(String input, FormattingMode mode, boolean capitalize, boolean codeContext) {
        if (input == null || input.trim().isEmpty() || mode == null || mode == FormattingMode.ORIGINAL || codeContext)
            return input;
        List<String> lines = new ArrayList<>();
        // Respect existing layout, including lists, and avoid blank lines in the new modes.
        for (String line : input.split("\\r\\n|[\\n\\r\\u0085\\u2028\\u2029]", -1)) {
            if (line.trim().isEmpty()) continue;
            if (LIST.matcher(line).find()) { lines.add(line.trim()); continue; }
            List<String> sentences = splitSentences(line.trim());
            if (mode == FormattingMode.SENTENCES) {
                for (String sentence : sentences) lines.add(capitalize ? sentenceCase(sentence) : sentence);
            } else {
                StringBuilder paragraph = new StringBuilder();
                int count = 0, words = 0;
                for (String raw : sentences) {
                    String sentence = capitalize ? sentenceCase(raw) : raw;
                    int nextWords = wordCount(sentence);
                    boolean newTopic = SHIFT.matcher(sentence).find();
                    boolean lengthBreak = count >= 4 || (count >= 2 && words + nextWords > 65);
                    if (paragraph.length() > 0 && (newTopic || lengthBreak)) {
                        lines.add(paragraph.toString());
                        paragraph.setLength(0); count = 0; words = 0;
                    }
                    if (paragraph.length() > 0) paragraph.append(' ');
                    paragraph.append(sentence); count++; words += nextWords;
                }
                if (paragraph.length() > 0) lines.add(paragraph.toString());
            }
        }
        return String.join("\n", lines);
    }

    private static int wordCount(String s) {
        return s.trim().isEmpty() ? 0 : WORDS.split(s.trim()).length;
    }

    static List<String> splitSentences(String text) {
        List<String> result = new ArrayList<>();
        int start = 0, length = text.length();
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c != '.' && c != '?' && c != '!' && c != '…') continue;
            int punctuationEnd = i + 1;
            while (punctuationEnd < length && ".?!…".indexOf(text.charAt(punctuationEnd)) >= 0)
                punctuationEnd++;
            int end = punctuationEnd;
            while (end < length && "\"'’”»)]}".indexOf(text.charAt(end)) >= 0) end++;
            if (end < length && !Character.isWhitespace(text.charAt(end))) {
                i = punctuationEnd - 1; continue;
            }
            int next = end;
            while (next < length && Character.isWhitespace(text.charAt(next))) next++;
            if (next < length && c == '.' && punctuationEnd == i + 1 && isAbbreviation(text, start, i, next)) {
                i = punctuationEnd - 1; continue;
            }
            String part = text.substring(start, end).trim();
            if (!part.isEmpty()) result.add(part);
            start = next;
            i = next - 1;
        }
        if (start < length) {
            String tail = text.substring(start).trim();
            if (!tail.isEmpty()) result.add(tail);
        }
        return result;
    }

    private static boolean isAbbreviation(String text, int start, int dot, int next) {
        int begin = dot;
        while (begin > start) {
            char prev = text.charAt(begin - 1);
            if (!Character.isLetter(prev) && prev != '.') break;
            begin--;
        }
        String token = text.substring(begin, dot).toLowerCase(Locale.ROOT);
        if (ABBREVIATIONS.contains(token)) return true;
        // Initials in names and acronym groups (G. Martino, U.S.A.).
        if (dot - begin == 1 && Character.isUpperCase(text.charAt(begin))
            && Character.isUpperCase(text.charAt(next))) return true;
        return token.matches("(?:[a-z]\\.)+[a-z]");
    }

    private static String sentenceCase(String s) {
        if (s.isEmpty() || PROTECTED_START.matcher(s).find()) return s;
        for (int i = 0; i < s.length();) {
            int cp = s.codePointAt(i);
            if (Character.isLetter(cp)) {
                int upper = Character.toUpperCase(cp);
                if (cp == upper) return s;
                return s.substring(0, i) + new String(Character.toChars(upper))
                    + s.substring(i + Character.charCount(cp));
            }
            // Do not capitalize words after a number, a URL, or an identifier.
            if (Character.isDigit(cp)) return s;
            i += Character.charCount(cp);
        }
        return s;
    }
}
