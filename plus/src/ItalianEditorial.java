package com.voicerewriter;

import java.util.*;
import java.util.regex.*;

/** Strictly bounded editorial commands and explicitly introduced nominal lists. */
final class ItalianEditorial {
    private static final int FLAGS=Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE;
    private static Pattern p(String s){return Pattern.compile(s,FLAGS);}
    private static final String FOOD="(?:pane|pasta|frutt[ae]|verdur[ae]|carne|latte|uova|burro|zucchero|sale|farina|riso|cotolette|pesce|olio|formaggio|formaggi|patate|pomodori|carote|cipolle|mele|pere|banane|arance|biscotti|acqua|vino|caffè|tè|legumi|fagioli|ceci|lenticchie|piselli|insalata|panini|yogurt|piatti|posate|bicchieri|tovaglioli|quaderni|penne|matite|libri|fogli|documenti|vestiti|scarpe)";
    private static final Pattern INTRO=p("\\b(?:elenco(?:\\h+di\\h+(?:cibi|alimenti|prodotti|cose|ingredienti|materiali|oggetti))?|lista(?:\\h+della\\h+spesa)?|ingredienti|appunti|spesa|prodotti)\\h*[:.]\\h*(?:(?:parliamo di|ecco|mi servono)\\h*:?\\h*)?");
    private static final Pattern ITEM=p(FOOD+"(?![\\p{L}\\p{M}\\p{N}])");
    private static final Pattern SEP=p("(?:[.,;]\\s*|\\h+)(?:e\\h+)?");
    private static final Pattern NEXT_SENTENCE=p("(?:,\\h*|[.]\\h+)(?=(?:ricordati|ricorda|quest[oa]|poi|adesso|ora|domani|oggi|fammi|dimmi|non|devo|voglio|vorrei)\\b)");
    private static final Pattern QUOTED_NAME=p("\\b(?:fra|tra)\\h+virgolette\\h*[,;:]?\\h*(il\\h+giro[.]?\\s+poveri)(?![\\p{L}\\p{M}\\p{N}])");
    private static final Pattern PAIRED=p("\\b(?:apri|aperte)\\h+virgolette\\h*[,;:]?\\h*([^«»\\n]{1,160}?)\\h*[,;:]?\\h*(?:chiudi|chiuse)\\h+virgolette\\b");
    static String repair(String text) {
        if(text==null||text.isEmpty())return text;
        String fixed=lists(text);
        // Only a known complete name or explicitly delimited quote: never guess the end of a quote.
        fixed=quote(fixed,QUOTED_NAME,true);
        fixed=quote(fixed,PAIRED,false);
        return fixed.replaceAll("(?iu)\\b(per),\\h+(?=«)","$1 ");
    }
    private static String quote(String text,Pattern pattern,boolean known){
        Matcher m=pattern.matcher(text);StringBuffer out=new StringBuffer();
        while(m.find()){
            String value=m.group(1).trim();
            if(known)value=value.replaceAll("[.]\\s+"," ");
            m.appendReplacement(out,Matcher.quoteReplacement("«"+value+"»"));
        }
        m.appendTail(out);return out.toString();
    }
    private static String lists(String text){
        if(ItalianPunctuation.protectedText(text))return text;
        Matcher intro=INTRO.matcher(text);StringBuilder out=new StringBuilder();int tail=0;
        while(intro.find()){
            if(intro.start()<tail)continue;
            int pos=intro.end(),end=pos;
            List<String> items=new ArrayList<>();
            while(items.size()<30){
                Matcher m=ITEM.matcher(text).region(pos,text.length());
                if(!m.lookingAt())break;
                items.add(m.group().toLowerCase(Locale.ROOT));end=m.end();
                Matcher s=SEP.matcher(text).region(end,text.length());
                if(!s.lookingAt()||s.end()==end)break;
                if(!ITEM.matcher(text).region(s.end(),text.length()).lookingAt())break;
                pos=s.end();
            }
            if(items.size()<3)continue;
            Matcher next=NEXT_SENTENCE.matcher(text).region(end,text.length());
            boolean nextSentence=next.lookingAt();
            if(end<text.length()&&!nextSentence&&",;".indexOf(text.charAt(end))>=0)continue;
            if(end<text.length()&&!nextSentence&&".!?\n".indexOf(text.charAt(end))<0)continue;
            String heading=text.substring(intro.start(),intro.end()).trim().replaceAll("[:.]$","");
            out.append(text,tail,intro.start()).append(heading).append(":\n");
            for(int i=0;i<items.size();i++){if(i>0)out.append('\n');out.append(items.get(i));}
            tail=end;
            if(nextSentence){out.append(".\n");tail=next.end();if(tail<text.length()){out.append(Character.toUpperCase(text.charAt(tail)));tail++;}}
        }
        return out.append(text.substring(tail)).toString();
    }
}
