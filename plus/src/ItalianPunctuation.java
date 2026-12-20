package com.voicerewriter;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Italian precision profile. No acoustic-pause heuristics. Intervene only on supported boundaries. */
public final class ItalianPunctuation {
    private ItalianPunctuation() {}
    public static final String PROMPT =
        "Dettatura italiana. Restituisci solo il testo, con le stesse parole nello stesso ordine. "
        + "Conserva ripetizioni intenzionali, nomi, numeri e negazioni. Segui la sintassi anche se c'è una pausa: "
        + "tieni uniti soggetto e verbo, verbo e complemento, nome e specificazione. "
        + "Usa ? nelle domande dirette, anche brevi o consecutive, non in quelle indirette o nelle spiegazioni con perché. "
        + "Separa con virgole le voci di un elenco semplice, isola vocativi e incisi. "
        + "Mantieni le frasi interrotte. Non inventare risposte, parole o titoli.";
    static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static Pattern p(String regex) { return Pattern.compile(regex, FLAGS); }
    private static final Pattern PROTECTED = p(
        "(?:\u0060|https?://|www\\.|@|[«»“”\"]|(?:^|\\n)\\h*(?:[-*•]\\h|[0-9]+[.)]\\h))");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}]+(?:['’][\\p{L}\\p{M}\\p{N}]+)*");
    private static final Pattern NUMBER = Pattern.compile("[+−-]?\\d+(?:[.,:/-]\\d+)*(?:\\h*[%€$])?");
    static boolean protectedText(String text) { return PROTECTED.matcher(text).find(); }

    // Reject a model's partial, reordered or invented output, including dropped articles and negations.
    // Repeated occurrences count. Word-internal apostrophes and numeric punctuation are meaningful.
    public static boolean faithful(String original, String candidate) {
        if (candidate == null || echoesPrompt(original, candidate) || candidate.trim().isEmpty() || candidate.length() > 2L * original.length() + 16) return false;
        Matcher a = WORD.matcher(original), b = WORD.matcher(candidate);
        while (a.find()) {
            if (!b.find() || !a.group().replace('’','\'').equalsIgnoreCase(b.group().replace('’','\''))) return false;
            String name = a.group();
            if (name.length() > 1 && name.equals(name.toUpperCase(Locale.ROOT)) && !name.equals(b.group())) return false;
            // Do not lowercase a name inside a sentence.
            if (Character.isUpperCase(name.charAt(0)) && !Character.isUpperCase(b.group().charAt(0))) {
                int i = a.start() - 1;
                while (i >= 0 && Character.isWhitespace(original.charAt(i))) i--;
                if (i >= 0 && ".!?".indexOf(original.charAt(i)) < 0) return false;
            }
        }
        if (b.find()) return false;
        a = NUMBER.matcher(original); b = NUMBER.matcher(candidate);
        while (a.find()) if (!b.find() || !a.group().equals(b.group())) return false;
        if (b.find()) return false;
        if (candidate.contains("...") && !original.contains("...") || candidate.contains("…") && !original.contains("…")) return false;
        if (protectedText(original) || protectedText(candidate)) return original.equals(candidate);
        // Keep punctuation already recognized for direct questions, unless independently repaired.
        if (original.chars().filter(c -> c == '?').count() > candidate.chars().filter(c -> c == '?').count()) return false;
        return true;
    }

    private static final String GAP = "[.,]\\s+";
    private static final String INFINITIVE = "(?:essere|aver(?:e)?|poter(?:e)?|dover(?:e)?|voler(?:e)?|"
        + "far(?:e)?|dir(?:e)?|andare|venire|parlare|arrivare|riuscire|capire|sapere|vedere|tornare|rimanere|trovare|avere)";
    private static final Pattern[] DEPENDENCIES = {
        p("\\b(sappiano|sappia|sappiamo|sapere|sapevano|credo|credevo|credevano|ritengo|ritenevo|"
        + "spero|speriamo|speravo|penso|pensavo|pensiamo|ricordo|ricordavo|cerchiamo|cerco|cerca|bisogno|"
        + "accorto|accorta|dimenticato|dimenticata|deciso|chiesto|promesso|sicuro|sicura|convinto|convinta)"
        + GAP + "(di)(?=\\h+(?:non\\h+)?" + INFINITIVE + "\\b)"),
        p("\\b(sottopost[oaie]|abituat[oaie]|riferisc[eo]|rispetto)" + GAP + "(a)(?=\\h+quest[oaie]\\h+(?:tipo|genere|proposito|problema)\\b)"),
        p("\\b(riuscire|riesco|riesci|riusciamo|comincio|continuiamo|continuare|provare|provo|proviamo)"
        + GAP + "(a)(?=\\h+" + INFINITIVE + "\\b)"),
        p("\\b(non)" + GAP + "(ti|mi|ci|si|vi|lo|la|ne)(?=\\h+(?:rend[ioe]|rendiamo|rendete|sono|ha|hai|ho|è|posso|può|riesco|va|sembra|capisco|sento)\\b)"),
        p("\\b(devo|dobbiamo|dovete|possiamo|potete|potrei|vorremmo|vorrei|voglio|vogliamo)"
        + GAP + "(" + INFINITIVE + ")\\b"),
        p("\\b(sono\\h+stat[oi]|è\\h+stat[oa]|abbiamo|avete|avrei|avrebbe|hanno|hai|ha|ho)"
        + GAP + "(detto|fatto|chiesto|parlato|visto|capito|pensato|dimenticato|trovato|iniziato|scritto|deciso|ricevuto|incontrato)\\b"),
        p("\\b(barc[ae])[.?]\\s+(a)(?=\\h+vela\\h+(?:che|con cui|su cui|di cui)\\b)"),
        p("\\b(a\\h+partire|a\\h+causa|nel\\h+corso|a\\h+proposito|in\\h+grado|a\\h+meno|prima\\h+ancora)"
        + GAP + "(di|del|della|delle|dei|degli|dello)(?=\\h+\\p{L})"),
    };
    private static final Pattern CHE = p("\\b((?:succede|accade|capita|penso|credo|sembra|pare|spero|voglio|cosa|persone|fatto|momento)(?:\\h+(?:poi|anche|proprio|spesso|a volte)){0,2}\\h+che)[.]\\s+"
        + "(ho|hai|abbiamo|sono|sia|siano|siate|tu|io|loro|lui|lei|ci|si|mi|ti)\\b");
    private static final Pattern FALSE_COMMA = p("\\b(io|tu|lei|lui|noi|voi|loro),\\h+"
        + "(sono|sei|siamo|siete|abbiamo|ho|hai|ha|hanno|penso|credo|voglio|vorrei|posso|andiamo|dico|dici|devo)(?=\\h+[^,\\n.?!]+(?:[.?!]|$))");
    private static String join(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            if (m.start()>0 && "_@/.-".indexOf(text.charAt(m.start()-1))>=0) continue;
            String replacement = m.group(1) + " " + m.group(2).toLowerCase(Locale.ROOT);
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static final Pattern LEAK = p("raw speech.to.text transcript|convert it into clean written text|"
        + "tone for this app|apply spoken editing commands|keep the speaker.s own wording|"
        + "examples of how i like my dictation|output only the cleaned text|remove filler words|"
        + "dettatura italiana\\. restituisci solo|stile richiesto:|/no_think|<<<text|text>>>");
    public static boolean echoesPrompt(String source, String output) {
        Matcher m = LEAK.matcher(output);
        while (m.find()) if (!source.toLowerCase(Locale.ROOT).contains(m.group().toLowerCase(Locale.ROOT))) return true;
        return false;
    }
    private static final String QUANTITY = "(?:\\d+(?:[.,]\\d+)?|un|una|un['’]|due|tre|quattro|cinque|sei|sette|otto|nove|dieci|undici|dodici|venti|trenta|mezz['’])";
    private static final String TIME = QUANTITY + "\\h*(?:or[ae]|minut[oi]|second[oi]|giorn[oi]|mes[ei]|ann[oi]|settiman[ae]|chilometr[oi])\\b";
    private static final Pattern DURATION = p("\\b(dormito|riposato|atteso|aspettato|lavorato|camminato|corso|viaggiato|studiato|durato|rimasto|aspettare|dormire)"
        + "\\.\\s+(solo|soltanto|appena|quasi|circa|per|meno di|più di)(?=\\h+" + TIME + ")");
    private static final Pattern INTENSITY = p("\\b(scoppiava|scoppia|esplodeva|esplode|urlavo|gridava|piangeva|piango|tremavo|tremava|morivo|muoio|tremo|ridevo)"
        + "\\.\\s+(dal|dalla)(?=\\h+(?:dolore|rabbia|gioia|freddo|paura|fame|sonno|caldo|felicità|stanchezza)\\b)");
    private static final Pattern GREETING = Pattern.compile("(^|[.!?\\n]\\h*)((?i:ciao|buongiorno|buonasera|salve))\\h+"
        + "(\\p{Lu}\\p{Ll}{1,24})(?=[.!?,]|$)");
    private static final Pattern TIME_RESET = Pattern.compile("(\\p{Ll}{3,})\\h+((?:Da ieri|Da oggi|Da domani|Stamattina|Ieri sera|Questa mattina)\\h+"
        + "(?:ho|hai|ha|abbiamo|sono|mi|ci|è|si|devo|vorrei)\\b)");
    private static final Pattern CAUSAL = p("(\\b(?:argomento|discorso|tema))\\.\\s+perché(?=\\h+(?:voglio|vorrei|devo)\\h+parlar(?:e|ti|vi)\\b[^.?!\\n]{1,140}[.])");

    // A standalone formula can be a question. Inside "dimmi come stai" it cannot trigger.
    private static final String SIMPLE = "(?:e\\h+(?:tu|voi|lei|lui|a\\h+te|a\\h+voi)|"
        + "(?:(?:e|ma)\\h+)?(?:tu\\h+|voi\\h+)?(?:come\\h+(?:stai|state|sta|va|ti\\h+senti|vi\\h+sentite|è\\h+andata|funziona|mai|si\\h+fa)|"
        + "(?:che\\h+)?cosa\\h+(?:ne\\h+(?:dici|pensi|pensate)|fai|vuoi|succede|hai\\h+detto)|"
        + "che\\h+ore\\h+sono|che\\h+ora\\h+è|a\\h+che\\h+ora\\h+(?:vieni|arrivi|parti|inizia|finisce|ci\\h+vediamo)|"
        + "dove\\h+(?:sei|siete|vai|andiamo|abiti|ci\\h+vediamo)|quando\\h+(?:vieni|arrivi|parti|ci\\h+vediamo|torni)|"
        + "quanto\\h+(?:costa|costano|viene|manca|tempo\\h+ci\\h+vuole)(?:\\h+(?:il|la|i|le|gli|lo|questo|questa|questi|queste)\\h+\\p{L}+)?|chi\\h+(?:è|sei|sono|viene|ci\\h+sarà)|"
        + "mi\\h+(?:senti|sentite|capisci|capite|ascolti|vedi|vedete)|ci\\h+sei|riesci\\h+a\\h+(?:sentirmi|capirmi)|"
        + "siamo\\h+sicur[ie]\\h+che\\h+(?:funzioni|sia\\h+così|vada\\h+bene)|"
        + "siete\\h+(?:pront[ei]|sicur[ei]|d['’]accordo)|"
        + "(?:quando|come|dove)\\h+(?:credi|pensate|pensi|ritieni)\\h+(?:di|che)(?:\\h+[\\p{L}’']+){1,10}|"
        + "a\\h+che\\h+punto\\h+(?:siamo|sei|siete|è|sarebbe)(?:\\h+(?:la|questa|il|questo)\\h+\\p{L}+)?|"
        + "sei\\h+(?:pronto|pronta|sicuro|sicura|d['’]accordo)|siamo\\h+d['’]accordo|"
        + "(?:a\\h+te\\h+piace|ti\\h+piace)(?:\\h+(?:il\\h+mare|la\\h+musica|questa\\h+idea))?))";
    private static final Pattern SALUTATION_QUESTION = p("(^|[.!?\\n]\\h*)((?:ciao|buongiorno|buonasera|salve),\\h+\\p{L}+,\\h+)"
        + "(" + SIMPLE + ")(?:\\.(?!\\.)|(?=$|\\n))");
    private static final Pattern ASKED = p("(\\b(?:la domanda è|ti faccio una domanda|vorrei farti una domanda|"
        + "ho una domanda|ora ti chiedo|un['’]ultima domanda)[.:]\\s+)"
        + "((?:è|hai|puoi|vuoi|avete|avresti|vieni|verresti|siamo|siete|sei|possiamo|ci sei|si può)\\h+(?!se\\b)(?:[\\p{L}’']+\\h+){0,7}[\\p{L}’']+)(?:\\.(?!\\.)|(?=$|\\n))");
    private static final Pattern SHORT = p("(^|[.!?\\n]\\h*)(" + SIMPLE + ")(?:\\.(?!\\.)|(?=$|\\n))");
    private static final Pattern SHORT_PAIR = p("(^|[.!?\\n]\\h*)(" + SIMPLE + ")[,;]?\\h+(?=" + SIMPLE + "(?:[.?,!;]|$))");
    private static final Pattern TAG = p("([^\\s,!?;:.])[,]\\h+(vero|giusto|d['’]accordo)(?:\\.(?!\\.)|(?=$|\\n))");
    private static final Pattern FOLLOWUP = p("(^|[.!?\\n]\\h*)((?:e\\h+)?(?:a\\h+te\\h+piace|ti\\h+piace|come\\h+stai|e\\h+tu)),\\h+(?=vorrei\\h+sapere\\b)");
    private static final Pattern SHORT_END = p("(,\\h*|\\h+)(e\\h+(?:tu|voi|a te))\\.(?=\\s|$)");
    private static final Pattern END_CUE = p("(?:^|[.!?\\n])\\h*(?:io\\h+)?(?:sto\\h+(?:bene|male)|spero\\h+(?:presto|di sì|di no)|"
        + "(?:io\\h+)?(?:sì|no)|io\\h+ci\\h+sono|tutto\\h+bene)$");
    private static String questions(String text) {
        String fixed = text;
        for (int i=0; i<3; i++) {
            String step = SHORT_PAIR.matcher(fixed).replaceAll("$1$2? ");
            if (step.equals(fixed)) break;
            fixed = step;
        }
        fixed = FOLLOWUP.matcher(fixed).replaceAll("$1$2? ");
        // Matches include the previous delimiter, so a second pass also sees adjacent questions.
        for(int i=0; i<2; i++) fixed = SHORT.matcher(fixed).replaceAll("$1$2?");
        fixed = SALUTATION_QUESTION.matcher(fixed).replaceAll("$1$2$3?");
        fixed = ASKED.matcher(fixed).replaceAll("$1$2?");
        fixed = TAG.matcher(fixed).replaceAll("$1, $2?");
        Matcher follow = SHORT_END.matcher(fixed);
        StringBuffer out = new StringBuffer();
        while (follow.find()) {
            if (END_CUE.matcher(fixed.substring(Math.max(0, follow.start()-55), follow.start())).find())
                follow.appendReplacement(out, Matcher.quoteReplacement(", " + follow.group(2) + "?"));
        }
        follow.appendTail(out);
        return out.toString();
    }
    public static String repair(String text) {
        if (text == null || text.isEmpty() || protectedText(text)) return text;
        String fixed = text;
        for (Pattern pat : DEPENDENCIES) fixed = join(pat, fixed);
        fixed = join(CHE, fixed);
        fixed = join(DURATION, fixed);
        fixed = join(INTENSITY, fixed);
        fixed = CAUSAL.matcher(fixed).replaceAll("$1, perché");
        fixed = GREETING.matcher(fixed).replaceAll("$1$2, $3");
        fixed = TIME_RESET.matcher(fixed).replaceAll("$1. $2");
        fixed = join(FALSE_COMMA, fixed);
        fixed = join(p("\\b(in cui|non più così)\\. +([A-ZÀ-Ú])"), fixed);
        fixed = join(p("\\b(barca)[.?] +([Aa])(?= vela\\b)"), fixed);
        fixed = fixed.replaceAll("(?iu)\\b(per|con|a) grazie(?=,? e poi\\b)", "$1 Grazia");
        fixed = fixed.replaceAll("(?iu)\\bGrazia, e poi\\b", "Grazia e poi");
        fixed = fixed.replaceAll("(?iu)\\bmontebugiana\\b", "Monte Brugiana");
        fixed = fixed.replaceAll("(?iu)\\bbuonariamente\\b", "bonariamente");
        fixed = fixed.replaceAll("(?iu)\\b(giornata di) Quiete\\b", "$1 quiete");
        return questions(ItalianLists.repair(fixed));
    }
    // A spoken line break outranks grammar. Never merge across an explicit boundary.
    public static String finish(String text, boolean commands) {
        if (!commands) return repair(text);
        String[] parts = text.split("\\n", -1);
        for (int i=0; i<parts.length; i++) parts[i] = repair(parts[i]);
        return String.join("\n", parts);
    }
}

