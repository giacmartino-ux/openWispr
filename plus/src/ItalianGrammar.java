package com.voicerewriter;

import java.util.*;
import java.util.regex.*;
import java.util.function.Function;

/** Conservative, local and auditable transformations. Does not paraphrase or change facts.
 * Grammar audit is intentionally a lower bound: absence of flags is not proof of correctness. */
public final class ItalianGrammar {
    private ItalianGrammar() {}
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static Pattern p(String regex) { return Pattern.compile(regex, FLAGS); }
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}]+(?:['’][\\p{L}\\p{M}]+)*");
    private static final String TRIGGER = "(?:spero|speriamo|credo|crediamo|penso|pensiamo|temo|temiamo|dubito|dubitiamo)";
    private static final String PREFIX = "(\\b"+TRIGGER+"\\h+che\\h+(?:(?:non)\\h+)?)";
    private static Map<String,String> dictionary(String... pairs) {
        Map<String,String> out=new LinkedHashMap<>();
        for(int i=0;i<pairs.length;i+=2) out.put(pairs[i],pairs[i+1]);
        return Collections.unmodifiableMap(out);
    }
    private static final Map<String,String> SINGULAR = dictionary(
        "è","sia","ha","abbia","funziona","funzioni","va","vada","può","possa","deve","debba",
        "viene","venga","sta","stia","fa","faccia","riesce","riesca","sa","sappia","capisce","capisca");
    private static final Map<String,String> FIRST = dictionary("sono","sia","ho","abbia","posso","possa","devo","debba","vado","vada");
    private static final Map<String,String> SECOND = dictionary("sei","sia","hai","abbia","puoi","possa","devi","debba","vai","vada","fai","faccia","sai","sappia","riesci","riesca","capisci","capisca");
    private static final Map<String,String> PLURAL = dictionary("sono","siano","hanno","abbiano","possono","possano","devono","debbano","vanno","vadano","riescono","riescano","capiscono","capiscano");
    private static final Map<String,String> AGREEMENT = dictionary("è","sono","era","erano","ha","hanno","aveva","avevano");
    private static final String SUBJECT = "(?:(?:le|i|gli)\\h+(?:persone|ragazzi|ragazze|bambini|bambine|amici|amiche|cose|parole|famiglie|domande|risposte|case|libri|giorni|nonni|nonne|studenti|studentesse))";
    private static final Pattern DATE = p("(\\b(?:sono nat[oa]|è nat[oa]|data di nascita(?:\\h+è)?)\\h+(?:il\\h+)?)([0-9]{1,2})\\h+([0-9]{1,2})\\h+([0-9]{4}|[0-9]{2})(?![0-9/])");
    // General dates require a date cue or the article "il", plus a four-digit year.
    private static final Pattern GENERAL_DATE = p("(\\b(?:il|del|dal|data(?: di oggi)?(?: che)?(?: è)?|oggi è|domani è|in data)\\h+)([0-9]{1,2})[ .]+([0-9]{1,2})[ .]+((?:19|20)[0-9]{2})(?![0-9/])");
    private static final class Rule {
        final Pattern regex; final Function<Matcher,String> change; final boolean grammar;
        Rule(String s, Function<Matcher,String> c, boolean grammar){regex=p(s);change=c;this.grammar=grammar;}
    }
    private static String alternatives(Map<String,String> m) {
        List<String> keys=new ArrayList<>(m.keySet());
        keys.sort(Comparator.comparingInt(String::length).reversed());
        StringBuilder out=new StringBuilder();
        for(String k:keys){if(out.length()>0)out.append('|');out.append(k);}
        return out.toString();
    }
    private static String caseLike(String src,String dst) {
        return Character.isUpperCase(src.codePointAt(0))?Character.toUpperCase(dst.charAt(0))+dst.substring(1):dst;
    }
    private static Rule mapped(String prefix,Map<String,String> dictionary) {
        return new Rule(prefix+"("+alternatives(dictionary)+")(?![\\p{L}\\p{M}\\p{N}])", m ->
            m.group(1)+caseLike(m.group(2),dictionary.get(m.group(2).toLowerCase(Locale.ROOT))),true);
    }
    private static final List<Rule> RULES = Arrays.asList(
        new Rule("\\bmannaggia\\h+(me|te|lui|lei|noi|voi|loro)\\b",m->m.group().replaceFirst("(?iu)\\h+"," a "),true),
        new Rule("\\bchat\\h+cpt\\b",m->"ChatGPT",true),
        new Rule("\\b(giro)[.]\\s+(poveri)\\b",m->m.group(1)+" "+m.group(2).toLowerCase(Locale.ROOT),true),
        mapped("(\\b"+TRIGGER+"\\h+che\\h+(?:lui|lei|egli|ella)\\h+(?:non\\h+)?)",SINGULAR),
        mapped("(\\b"+TRIGGER+"\\h+che\\h+io\\h+(?:non\\h+)?)",FIRST),
        mapped("(\\b"+TRIGGER+"\\h+che\\h+tu\\h+(?:non\\h+)?)",SECOND),
        mapped("(\\b"+TRIGGER+"\\h+che\\h+loro\\h+(?:non\\h+)?)",PLURAL),
        mapped(PREFIX,SINGULAR),
        mapped("(\\b(?:in modo\\h+che|affinché|così\\h+che)\\h+(?:"+SUBJECT+"|loro)\\h+(?:non\\h+)?)",PLURAL),
        // Only a sentence-initial plural subject, not a plural object of an infinitive
        // ("Aiutare le persone è importante") or a left-dislocated complement.
        new Rule("((?:^|[.!?]\\s+)"+SUBJECT+"(?:\\h+che\\h+(?:ho|hai|ha|abbiamo|avete|hanno)\\h+[\\p{L}]+(?:ato|uto|ito))?\\h+(?:non\\h+)?)"
            +"("+alternatives(AGREEMENT)+")(?![\\p{L}\\p{M}\\p{N}])(?!\\h+(?:meglio|peggio|bene|male|necessario|importante|giusto|sbagliato|possibile|impossibile|utile|inutile|facile|difficile|vietato|obbligatorio|il caso)\\b)",
            m->m.group(1)+caseLike(m.group(2),AGREEMENT.get(m.group(2).toLowerCase(Locale.ROOT))),true),
        new Rule("\\b(un)\\h+(amica|idea|occasione|esperienza|ora|isola|emozione|iniziativa|opportunità|esigenza|abitudine)\\b",
            m -> m.group(1)+"'"+m.group(2),true),
        new Rule("\\b(un)['’]\\h*(uomo|amico|anno|attimo|esempio|errore|oggetto|ufficio|incontro|evento)\\b",
            m -> m.group(1)+" "+m.group(2),true),
        // Only a duplicated copula inside an unfinished relative clause: not rhetorical repeats.
        new Rule("(\\b(?:quell[oa]|ciò)\\h+che\\h+)(è|era)[.,…]\\s*(?:\\.\\s*)?\\2(?![\\p{L}\\p{M}\\p{N}])(?=\\h+(?:il|lo|la|un|una|l['’]))",
            m -> m.group(1)+m.group(2),true),
        new Rule("\\bqual['’]è(?![\\p{L}\\p{M}\\p{N}])",m->caseLike(m.group(),"qual è"),true),
        new Rule("\\b(un)\\h+pò(?![\\p{L}\\p{M}\\p{N}])",m->m.group(1)+" po'",true),
        new Rule("\\bdaccordo\\b",m->caseLike(m.group(),"d'accordo"),true),
        // High-confidence missing prepositions with a restricted set of infinitives.
        new Rule("(\\b(?:spero|speriamo|speravo|speravamo|cerco|cerchiamo|cercavo|dimenticato|dimenticata|in grado|bisogno|intenzione|ho voglia|hai voglia|abbiamo voglia))\\h+(?=(?:non\\h+)?(?:riuscire|dormire|fare|andare|venire|parlare|capire|sapere|vedere|trovare|aiutare|mangiare|scrivere|leggere|arrivare|tornare|incontrare|poter|potere|essere|avere|finire|ripartire|continuare|lavorare|ricordare|ascoltare|studiare|risolvere|pagare|stare|vivere|restare)\\b)",
            m->m.group(1)+" di ",true),
        new Rule("(\\b(?:riesco|riesci|riesce|riusciamo|riuscite|riescono|provo|proviamo|provi|provate))\\h+(?=(?:fare|dire|capire|dormire|scrivere|andare|venire|trovare|parlare|finire|mangiare|leggere|risolvere|ricordare|stare|vivere|restare|aprire|chiudere|pagare)\\b)",
            m->m.group(1)+" a ",true),
        new Rule("(\\b(?:finalmente|anche|ancora|proprio)\\h+senza)[.]\\s+(Il|Lo|La|I|Gli|Le|Un|Una)\\h+(?=\\p{L})",
            m->m.group(1)+" "+m.group(2).toLowerCase(Locale.ROOT)+" ",true),
        new Rule("(\\b(?:della mia|della nostra|di una)\\h+barca)[.?]\\s+A\\h+vela\\b",
            m->m.group(1)+" a vela",true),
        new Rule("\\b(?:cot{2,}olet{2,}|cotolet{3,})(ta|te|a|e)\\b",
            m->caseLike(m.group(),m.group(1).endsWith("a")?"cotoletta":"cotolette"),true),
        new Rule("\\b(cuoc[ao]|persona|chef|professionista|amico|amica|ospite|guida|maestro|maestra)\\h+dicezione\\b",
            m->m.group(1)+" d'eccezione",true),
        new Rule("\\b(cuoc[ao]|persona|chef|professionista|amico|amica|ospite|guida|maestro|maestra)\\h+di\\h+eccezione\\b",
            m->m.group(1)+" d'eccezione",false),
        new Rule("\\b(ce)\\h+(lo|la)\\h+(ho|hai|ha|abbiamo|avete|hanno)\\b",
            m->m.group(1)+" l'"+m.group(3),true),
        new Rule("\\b(purtroppo)\\h+(?:non)\\h+(ci)\\h+(?:lo)\\h+(ho|hai|ha)\\b",
            m->m.group(1)+" non ce l'"+m.group(3),true),
        new Rule("\\b(qual)\\h+e'(?=\\s|[.,!?]|$)",m->m.group(1)+" è",true),
        new Rule("(\\b(?:a meno che|purché|affinché|è necessario che|è importante che)\\h+(?:(?:lui|lei)\\h+)?(?:non\\h+)?)"+"("+alternatives(SINGULAR)+")\\b",
            m->m.group(1)+caseLike(m.group(2),SINGULAR.get(m.group(2).toLowerCase(Locale.ROOT))),true),
        new Rule("\\b(ce)\\h+(lo|la)\\h+(avevo|avevi|aveva|avevamo|avevate|avevano)\\b",
            m->m.group(1)+" l'"+m.group(3),true),
        new Rule("\\b(uno|una)\\h+(?:dei|delle)\\h+(cose)\\b",m->caseLike(m.group(1),"una")+" delle "+m.group(2),true),
        // A common plural noun + explicit plural copula unambiguously requires a plural adjective.
        new Rule("(\\b(?:le persone|le cose|le parole|le domande|le risposte|le frasi|le regole|le famiglie|le prove|i risultati|i ragazzi|i messaggi|i testi)\\h+(?:sono|erano|saranno)\\h+)(felice|triste|importante|difficile|facile|utile|inutile|divertente|interessante|sufficiente|insufficiente|evidente|necessario|corretto|sbagliato)\\b",
            m->{String v=m.group(2);String lower=v.toLowerCase(Locale.ROOT);String last=lower.endsWith("o")?(m.group(1).toLowerCase(Locale.ROOT).startsWith("le ")?"e":"i"):"i";return m.group(1)+v.substring(0,v.length()-1)+last;},true),
        new Rule("(\\b(?:la frase|la parola|la domanda|la risposta|la prova|la regola|la persona)\\h+(?:è|era|sarà)\\h+)(corretto|sbagliato|pronto|finito|completo|necessario)\\b",
            m->m.group(1)+m.group(2).substring(0,m.group(2).length()-1)+"a",true),
        new Rule("(\\b(?:il testo|il messaggio|il risultato|il discorso)\\h+(?:è|era|sarà)\\h+)(corretta|sbagliata|pronta|finita|completa|necessaria)\\b",
            m->m.group(1)+m.group(2).substring(0,m.group(2).length()-1)+"o",true),
        new Rule("\\b(senzaltro)\\b",m->caseLike(m.group(),"senz'altro"),true)
    );
    public static final class Audit {
        public final int grammarErrors,words; public final boolean available;
        Audit(int e,int w,boolean a){grammarErrors=e;words=w;available=a;}
    }
    private static final class Scan {
        final String text; final int errors;
        Scan(String t,int e){text=t;errors=e;}
    }
    private static Scan scan(String text) {
        String fixed=text;int errors=0;
        for(Rule rule:RULES) {
            Matcher m=rule.regex.matcher(fixed);StringBuffer out=new StringBuffer();
            while(m.find()){
                String replacement=rule.change.apply(m);
                if(rule.grammar && !replacement.equals(m.group()))errors++;
                m.appendReplacement(out,Matcher.quoteReplacement(replacement));
            }
            m.appendTail(out);fixed=out.toString();
        }
        return new Scan(fixed,errors);
    }
    public static final class Finding {
        public final String original,correction,reason;
        Finding(String original,String correction,String reason){this.original=original;this.correction=correction;this.reason=reason;}
    }
    public static List<Finding> findings(String text) {
        List<Finding> out=new ArrayList<>();
        if(text==null||text.isEmpty())return out;
        String checked=text.replaceAll("«[^»]*»|“[^”]*”|\"[^\"]*\"|\u0060[^\u0060]*\u0060|https?://\\S+|www\\.\\S+|\\S+@\\S+"," ");
        for(Rule rule:RULES){
            if(!rule.grammar)continue;
            Matcher m=rule.regex.matcher(checked);
            while(m.find()){
                String before=m.group().trim(),after=rule.change.apply(m).trim();
                if(before.isEmpty()||before.equals(after)||!text.contains(before))continue;
                if(out.stream().anyMatch(f->f.original.equals(before)))continue;
                String reason=before.toLowerCase(Locale.ROOT).startsWith("mannaggia")?"Preposizione a mancante":
                    before.toLowerCase(Locale.ROOT).matches("chat\\s+cpt")?"Grafia di ChatGPT":
                    before.toLowerCase(Locale.ROOT).startsWith("giro.")?"Punto all’interno di un’espressione":
                    "Correzione grammaticale o ortografica verificata dalle regole italiane";
                out.add(new Finding(before,after,reason));
            }
        }
        return out;
    }
    public static Audit audit(String text) {
        if(text==null)return new Audit(0,0,false);
        // Keep quoted speech and technical tokens out of the rule-based check, not the entire document.
        String checked=text.replaceAll("«[^»]*»|“[^”]*”|\"[^\"]*\"|\u0060[^\u0060]*\u0060|https?://\\S+|www\\.\\S+|\\S+@\\S+"," ");
        int words=0;Matcher m=WORD.matcher(checked);while(m.find())words++;
        if(words==0)return new Audit(0,words,false);
        return new Audit(scan(checked).errors,words,true);
    }
    private static String dates(String fixed,Pattern pattern) {
        Matcher m=pattern.matcher(fixed);StringBuffer out=new StringBuffer();
        while(m.find()){
            String day=m.group(2), month=m.group(3), year=m.group(4);
            int y=Integer.parseInt(year), d=Integer.parseInt(day), mo=Integer.parseInt(month);
            if(year.length()==2)y+=2000;
            boolean leap=y%4==0 && (y%100!=0 || y%400==0);
            int[] days={31,leap?29:28,31,30,31,30,31,31,30,31,30,31};
            if(y>0 && mo>=1 && mo<=12 && d>=1 && d<=days[mo-1])
                m.appendReplacement(out,Matcher.quoteReplacement(m.group(1)+day+"/"+month+"/"+year));
            else m.appendReplacement(out,Matcher.quoteReplacement(m.group()));
        }
        m.appendTail(out);return out.toString();
    }
    public static String repair(String text) {
        if(text==null || text.isEmpty() || ItalianPunctuation.protectedText(text))return text;
        return ItalianNumbers.dates(dates(dates(scan(text).text,DATE),GENERAL_DATE));
    }
    public static boolean faithful(String original,String candidate) {
        if(original==null || candidate==null || ItalianPunctuation.echoesPrompt(original,candidate))return false;
        // Exact old safeguard remains after canonicalizing only recognized rules.
        return ItalianPunctuation.faithful(ItalianQuantities.repair(repair(original)),ItalianQuantities.repair(repair(candidate)));
    }
}
