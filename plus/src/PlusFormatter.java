package com.voicerewriter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.HashSet;
import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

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
    private static final Pattern STRONG_SHIFT = Pattern.compile(
        "^(?:cambio (?:completamente |nuovamente )?argomento|cambiamo argomento|a proposito|passando ad altro|passiamo ad altro|un['’]altra cosa|per quanto riguarda|quanto a|in conclusione|a parte questo)(?:\\b|$)",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Set<String> COMMON_WORDS = new HashSet<>(Arrays.asList(
        "questa","questo","quello","quella","questi","quelle","quindi","perché","allora","adesso","ancora","facciamo","voglio","vorrei","penso","credo","dobbiamo","abbiamo","avete","avere","essere","stiamo","stanno","anche","molto","proprio","tutto","tutte","tutti","delle","della","degli","dello","nella","nelle","quando","mentre","come","cosa","cose","quale","quanto","prima","dopo"));
    private static final Pattern TOPIC_WORD = Pattern.compile("[\\p{L}\\p{M}]{5,}");
    private static Set<String> topicWords(String text) {
        Set<String> out=new HashSet<>();
        Matcher m=TOPIC_WORD.matcher(text.toLowerCase(Locale.ROOT));
        while(m.find()){
            String w=m.group();
            if(COMMON_WORDS.contains(w))continue;
            // Group usual Italian final-vowel inflections without changing the displayed text.
            if(w.length()>5 && "aeio".indexOf(w.charAt(w.length()-1))>=0)w=w.substring(0,w.length()-1);
            out.add(w);
        }
        return out;
    }
    static boolean topicShift(String previous,String next) {
        if(STRONG_SHIFT.matcher(next).find())return true;
        if(!SHIFT.matcher(next).find())return false;
        Set<String> a=topicWords(previous),b=topicWords(next);
        if(a.size()<2||b.size()<2)return false;
        for(String word:b)if(a.contains(word))return false;
        return true;
    }
    private static final Pattern PROTECTED_START = Pattern.compile(
        "^(?:https?://|www\\.|[^\\s]+@[^\\s]+\\.[^\\s]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern WORDS = Pattern.compile("\\s+");
    private static final Pattern LIST = Pattern.compile("^\\s*(?:[-*•]\\s+|\\d+[.)]\\s+)");

    public static String spokenBreaks(String input, boolean enabled, boolean codeContext) {
        if (input == null || input.isEmpty() || !enabled || codeContext) return input;
        return ItalianCommands.apply(input);
    }

    /** Narrow, context-bound repair for the specific recurring Italian recognition error. */
    private static final Pattern BREAK_NOUN = Pattern.compile(
        "\\bla[ \t]+capo(?=[ \t]+(?:regolare|automatico|corretto|manuale|effettivo)\\b)",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public static String fixItalianBreakNoun(String input) {
        if (input == null || input.isEmpty()) return input;
        Matcher m = BREAK_NOUN.matcher(input);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String replacement = Character.isUpperCase(m.group().charAt(0)) ? "L'a capo" : "l'a capo";
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }

    public static String format(String input, FormattingMode mode, boolean capitalize, boolean codeContext) {
        return format(input, mode, capitalize, codeContext, 3);
    }

    public static String format(String input, FormattingMode mode, boolean capitalize, boolean codeContext, int maxSentences) {
        if (input == null || input.trim().isEmpty() || mode == null || mode == FormattingMode.ORIGINAL || codeContext)
            return input;
        boolean adaptive = maxSentences == 0;
        int target = Math.max(2, Math.min(4, maxSentences));
        boolean trailingBreak = input.endsWith("\n") || input.endsWith("\r");
        boolean leadingBreak = input.startsWith("\n") || input.startsWith("\r");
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
                    boolean newTopic = adaptive ? topicShift(paragraph.toString(),sentence) : SHIFT.matcher(sentence).find();
                    boolean question = nextWords <= 15 && endsWithQuestion(sentence);
                    boolean lengthBreak = adaptive ? (words >= 65 && words + nextWords > 90) : (count >= target || (count >= 2 && words + nextWords > 45));
                    if (paragraph.length() > 0 && (newTopic || lengthBreak || question)) {
                        lines.add(paragraph.toString());
                        paragraph.setLength(0); count = 0; words = 0;
                    }
                    if (paragraph.length() > 0) paragraph.append(' ');
                    paragraph.append(sentence); count++; words += nextWords;
                    if (question) {
                        lines.add(paragraph.toString());
                        paragraph.setLength(0); count = 0; words = 0;
                    }
                }
                if (paragraph.length() > 0) lines.add(paragraph.toString());
            }
        }
        String result = String.join("\n", lines);
        if (result.isEmpty()) return input;
        return (leadingBreak ? "\n" : "") + result + (trailingBreak ? "\n" : "");
    }

    private static boolean endsWithQuestion(String s) {
        int i = s.length() - 1;
        while (i >= 0 && "\"'’”»)]}".indexOf(s.charAt(i)) >= 0) i--;
        while (i >= 0 && ".?!…".indexOf(s.charAt(i)) >= 0) {
            if (s.charAt(i) == '?') return true;
            i--;
        }
        return false;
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

