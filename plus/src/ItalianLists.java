package com.voicerewriter;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only rebuild simple lists with evidence of a list frame and parallel nominal items. */
final class ItalianLists {
    private static Pattern p(String regex) { return Pattern.compile(regex, ItalianPunctuation.FLAGS); }
    private static final Pattern COUNT = p("^(tre|quattro|cinque|sei|[3-6]) (?:cose|ingredienti|elementi|persone|nomi|prodotti)\\b");
    private static final Pattern MORE_SPECIFIC = p("^(?:le|i) seguenti ");
    private static final Pattern NOMINAL_TAIL = p("^(?:\\S+\\h+)?\\S+\\h+(?:di|da|del|della|con|per|al|alla|in|a|senza|d['’]\\p{L}+)\\b");
    private static final Pattern INTRO = p("\\b(?:(le seguenti (?:cose|voci|persone|attività)|"
        + "i seguenti (?:articoli|prodotti|ingredienti|materiali|punti|nomi)|(?:tre|quattro|cinque|sei|[3-6]) (?:cose|ingredienti|elementi|persone|nomi|prodotti)|"
        + "lista della spesa|ecco (?:la lista|l['’]elenco|gli ingredienti|i nomi|le cose da (?:comprare|portare)))"
        + "|(mi servono|ci servono|servono|occorrono|ho comprato|ho preso|devo comprare|dobbiamo comprare|"
        + "devo prendere|dobbiamo prendere|devo portare|porta|compra|prendi|ho bisogno di))"
        + "([:,.]?\\s+)");
    private static final Pattern ITEM = p("(?:[\\p{L}\\p{M}’'\\d-]+(?:\\h+[\\p{L}\\p{M}’'\\d-]+){0,4})");
    private static final Pattern SEPARATOR = p("(?:[.,;]\\s+(?:e[d]?\\s+)?|\\h+e[d]?\\h+|[.!?;]|$)");
    private static final Pattern START = p("^(?:(?:il|lo|la|i|gli|le|un|una|uno|dei|degli|delle|del|della|"
        + "due|tre|quattro|cinque|sei|sette|otto|nove|dieci|\\d+)\\h+|[lu]n?['’])");
    private static final Pattern COMMON = p("^(?:pane|latte|uova|acqua|olio|vino|sale|pepe|zucchero|farina|pasta|riso|"
        + "patate|carote|verdura|frutta|mele|pere|banane|pomodori|insalata|cipolle|formaggio|caffè|tè|burro|biscotti|"
        + "tempo|libertà|riposo|silenzio|ascolto|pazienza|rispetto|impegno|attenzione|fiducia|carne|pesce|verdure|limoni|arance|yogurt|legumi|fagioli|ceci|lenticchie|piselli|aglio|aceto|"
        + "piatti|posate|bicchieri|tovaglioli|tovaglie|tavoli|sedie|penne|matite|quaderni|libri|carta|cartelle|fogli|"
        + "chiavi|documenti|vestiti|scarpe|maglie|coperte|asciugamani|sapone|detersivo|biglietti)(?:\\h|$)");
    private static final Pattern STOP = p("(?:^|\\h)(?:poi|perché|dopo|ora|oggi|domani|però|mentre|anche|ma|io|tu|noi|voi|loro|ci|mi|ti|"
        + "quando|dove|chi|che|quindi|grazie|va|basta|bene|ok|fine|sono|sei|siamo|sarà|è|hai|ha|ho|abbiamo|hanno|"
        + "arrivo|parto|vengo|riparto|andiamo|dobbiamo|serve|servono|devo|voglio|vanno|manca|fai|vado|viene|torno|si|non|sì|no|come|questo|questa|tutto)(?:\\h|$)");
    private static final Pattern AND = p("\\b(ed?)\\h+$");
    private static final Pattern VERBAL = p("^(?:[\\p{L}]+(?:are|ere|ire)|c['’]è|l['’]ho|l['’]ha)\\b");

    static String repair(String text) {
        Matcher intro = INTRO.matcher(text);
        int start = 0;
        StringBuilder out = new StringBuilder();
        while (intro.find()) {
            if (intro.start()<start) continue;
            boolean label = intro.group(1)!=null;
            if (!label && (COUNT.matcher(text).region(intro.end(),text.length()).lookingAt() ||
                    MORE_SPECIFIC.matcher(text).region(intro.end(),text.length()).lookingAt())) continue;
            Matcher count = COUNT.matcher(label ? intro.group(1) : "");
            int requested = 0;
            if (count.find()) {
                String n = count.group(1).toLowerCase(Locale.ROOT);
                requested = n.equals("tre") ? 3 : n.equals("quattro") ? 4 : n.equals("cinque") ? 5 :
                    n.equals("sei") ? 6 : Integer.parseInt(n);
            }
            boolean names = label && intro.group(1).toLowerCase(Locale.ROOT).matches(".*(?:nomi|persone)$");
            int pos = intro.end(), end = pos;
            ArrayList<String> items = new ArrayList<>();
            String conjunction = "";
            boolean mixed = false;
            for (int n=0; n<24 && pos<text.length(); n++) {
                Matcher sep = SEPARATOR.matcher(text).region(pos, Math.min(pos+80, text.length()));
                if (!sep.find() || (sep.start()==sep.regionEnd() && sep.regionEnd()<text.length())) break;
                String item = text.substring(pos, sep.start()).trim();
                if (!ITEM.matcher(item).matches() || STOP.matcher(item).find() || VERBAL.matcher(item).find()) break;
                if (sep.group().startsWith("?") || sep.group().startsWith("!")) break;
                boolean article = START.matcher(item).find();
                boolean common = COMMON.matcher(item).find();
                boolean plain = label && item.indexOf(' ')<0 && item.length()>=2;
                if (!article && !common && !plain) break;
                // A trailing independent clause is not another entry. Only accept simple noun
                // groups or a clear quantity/complement when crossing an ASR full stop.
                int words = item.split("\\h+").length;
                if (words > (article ? 2 : 1) && !NOMINAL_TAIL.matcher(item).find()) break;
                if (plain && !article && !common && !names && requested == 0 && n > 1 &&
                    pos>=2 && text.charAt(pos - 2) == '.' && conjunction.isEmpty()) break;
                if (!names && item.length()>1 && Character.isUpperCase(item.charAt(0)) && (Character.isLowerCase(item.charAt(1)) || item.charAt(1)==' ' || item.charAt(1)=='’' || item.charAt(1)==39)
                    && (article || common)) item = Character.toLowerCase(item.charAt(0)) + item.substring(1);
                items.add(item);
                end = sep.start();
                if (items.size()==requested || !conjunction.isEmpty() || sep.end()==sep.start() || sep.end()==text.length()) break;
                if (sep.group().equals(".") || sep.group().equals(";")) break;
                Matcher and = AND.matcher(sep.group());
                if (and.find()) conjunction = and.group(1).toLowerCase(Locale.ROOT);
                if (sep.group().startsWith(".") || sep.group().startsWith(";")) mixed=true;
                pos = sep.end();
            }
            if (items.size()<3 || (requested>0 && items.size()!=requested) || (!label && !mixed)) continue;
            // Do not guess which nouns are names. Unknown upper-case words stay upper-case.
            if (end < text.length() && ",;".indexOf(text.charAt(end))>=0) continue;
            if (!conjunction.isEmpty() && pos>=end) continue;
            out.append(text,start,intro.end(2)>0 ? intro.end(2) : intro.end(1));
            out.append(label ? ": " : " ");
            for (int i=0; i<items.size(); i++) {
                if (i>0) out.append(i==items.size()-1 && !conjunction.isEmpty() ? " "+conjunction+" " : ", ");
                out.append(items.get(i));
            }
            start=end;
        }
        return out.append(text.substring(start)).toString();
    }
}
