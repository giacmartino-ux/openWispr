package com.voicerewriter;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Italian spoken editing commands. Keep "punto" as a word. Never consume a quoted mention. */
final class ItalianCommands {
    private static final String BREAK = "(?:vai\\h+)?(?:a\\h+capo|accapo)|la\\h+capo|nuova\\h+riga|nuovo\\h+paragrafo";
    private static final String SIGN = "(?:punto\\h+(?:interrogativo|esclamativo)|due\\h+punti)";
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern COMMAND = Pattern.compile(
        "(?<![\\p{L}\\p{N}'’_])(" + SIGN + "|" + BREAK + ")(?![\\p{L}\\p{N}_])", FLAGS);
    private static final Pattern MENTION = Pattern.compile(
        "(?:^|\\s)(?:il|un|quel|del|dal|col|sul|al|ogni|questo|quale|primo|secondo|ultimo|"
        + "dico|detto|dire|parola|parole|comando|scrivi|significa|chiama|metti|usa|di|"
        + "andare|vado|va|vai|andiamo|torna|torno|mettere|mette|mandare|manda|"
        + "una|la|della|in|su|alla|come|da|è|essere|sono)\\s*[,;:]?\\h*$", FLAGS);
    private static final Pattern STRUCTURE = Pattern.compile("^[,;:.!?\\s]*$");
    private static boolean boundary(char c) { return ".,;:!?\n".indexOf(c) >= 0; }

    static String apply(String input) {
        String text = input.replace("\r\n", "\n").replace('\r', '\n');
        Matcher m = COMMAND.matcher(text);
        int last = 0;
        StringBuilder out = new StringBuilder();
        boolean applied = false, previousCommand = false;
        Matcher quotes = Pattern.compile("«[^»]*»|“[^”]*”|\"[^\"]*\"|\u0060[^\u0060]*\u0060|‘[^’]*’").matcher(text);
        boolean hasQuote = quotes.find();
        while (m.find()) {
            while (hasQuote && quotes.end() <= m.start()) hasQuote = quotes.find();
            if (hasQuote && quotes.start() <= m.start()) continue;
            int left = m.start(), right = m.end();
            while (left > last && (text.charAt(left-1)==' ' || text.charAt(left-1)=='\t')) left--;
            while (right < text.length() && (text.charAt(right)==' ' || text.charAt(right)=='\t')) right++;
            String token = m.group().toLowerCase(Locale.ROOT).replaceAll("\\h+", " ");
            boolean colon = token.equals("due punti");
            boolean sign = token.startsWith("punto ") || colon;
            boolean nextCommand = right < text.length() && COMMAND.matcher(text).region(right, text.length()).lookingAt();
            boolean standalone = left == 0 || boundary(text.charAt(left-1));
            boolean end = right == text.length() || boundary(text.charAt(right));
            String chunk = text.substring(last, m.start());
            boolean chained = previousCommand && STRUCTURE.matcher(chunk).matches();
            if (left > 0 && !standalone && left == m.start() && !chained) continue;
            if (!chained && !colon && MENTION.matcher(chunk).find()) continue;
            if (colon && !chained && !text.substring(Math.max(last,m.start()-120),m.start()).trim().matches("(?is).*\\b(?:appunti|elenco|lista|ingredienti|seguenti|spesa|testo|messaggio|ordine|nota|scrivi|parliamo\\h+di|mi\\h+servono|ci\\h+servono|cose\\h+da\\h+comprare)[\\h,.;:]*$")  ) continue;
            if (!end && !nextCommand && !chained && !colon) continue;
            if (!standalone && !chained && !(sign || token.startsWith("vai ") ||
                    token.equals("nuova riga") || token.equals("nuovo paragrafo") ||
                    token.equals("a capo") || token.equals("accapo"))) continue;
            if (!standalone && !chained && !sign && !end) continue;
            if (!standalone && !chained && !sign &&
                    chunk.trim().toLowerCase(Locale.ROOT).matches("(?s).*\\b(?:andare|va|vado|andato|a|la|un|una|dalla|siamo|sei|era|sta|stare|fare|faccio|finito|finire|metto|senza|cambia|cambiare|lascia|scrivere|inizia|creare|apri|leggi|della|per|non)")) continue;
            out.append(text, last, left);
            while (out.length()>0 && " \t,;:".indexOf(out.charAt(out.length()-1))>=0) out.setLength(out.length()-1);
            if (sign) {
                if (out.length()>0 && ".!?".indexOf(out.charAt(out.length()-1))>=0 && !chained &&
                    !(out.length()>1 && out.charAt(out.length()-2)=='.')) out.setLength(out.length()-1);
                out.append(colon ? ':' : token.endsWith("interrogativo") ? '?' : '!');
            } else if (out.length()==0 || out.charAt(out.length()-1)!='\n') out.append('\n');
            while (right<text.length() && " \t.,;:!?".indexOf(text.charAt(right))>=0) right++;
            if (sign && right<text.length() && text.charAt(right)!='\n') out.append(' ');
            if (!sign) while (right<text.length() && Character.isWhitespace(text.charAt(right))) right++;
            last = right;
            applied = previousCommand = true;
        }
        if (!applied) return input;
        out.append(text, last, text.length());
        return out.toString().replaceAll("\\h+\\n", "\n").replaceAll("\\n{2,}", "\n");
    }
}

