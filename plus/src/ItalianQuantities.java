package com.voicerewriter;
import java.util.regex.*;
import java.util.*;
/** Turn a clearly introduced shopping/quantity list into parallel lines with numeric quantities. */
final class ItalianQuantities {
    private static final String N="(?:[\\p{L}\\p{M}]+|\\d+(?:[,.]\\d+)?)";
    private static final String UNIT="(?:kg|g|chili?|chilo|chilogramm[oi]|gramm[oi]|l|litri?|litro|pacch[io]|confezion[ei]|bottigli[ae]|scatol[ae]|mazz[oi]|sacchett[oi]|pezzi?)";
    private static final String PRODUCT="(?:cotolette?|pane|panini|uova|mele|pere|banane|arance|limoni|patate|pomodori|carote|cipolle|formaggi|biscotti|piatti|posate|bicchieri|tovaglioli|pasti|porzioni|teglie|vassoi|confezioni|bottiglie|scatole|pacchi|sacchetti|persone|biglietti|quaderni|penne)";
    private static final Pattern INTRO=Pattern.compile("(?iu)\\b(?:appunti|elenco(?:\\h+di\\h+(?:cibi|alimenti|prodotti|cose|ingredienti|materiali|oggetti))?|lista della spesa|lista|ingredienti|prodotti|seguenti|spesa|ordine|cose da comprare)\\h*:\\h*(?:(?:parliamo di|ecco|mi servono)\\h*:?\\h*)?");
    private static final Pattern BUY=Pattern.compile("(?iu)\\b(?:devo comprare|dobbiamo comprare|mi servono|ci servono|occorrono|compra|prendi|devo prendere|dobbiamo prendere)\\h+");
    private static final Pattern ITEM=Pattern.compile("(?iu)("+N+")\\h+((?:"+UNIT+"\\h+(?:di|d['’])\\h*[\\p{L}\\p{M}’'-]+(?:\\h+(?!e\\h+(?:[\\p{L}\\p{M}]+|\\d+)\\h)[\\p{L}\\p{M}’'-]+){0,3})|(?:"+PRODUCT+"(?:\\h+di\\h+[\\p{L}\\p{M}’'-]+)?))");
    private static final Pattern STOP=Pattern.compile("(?iu)\\b(?:poi|dopo|ora|oggi|domani|perché|sono|è|sarà|voglio|devo|questo|questa|quindi|grazie|non)\\b");
    private static String item(Matcher m){
        String n=ItalianNumbers.quantity(m.group(1));
        if(!n.matches("[0-9]+(?:[,.][0-9]+)?"))return null;
        String rest=m.group(2).replaceFirst("(?iu)^(?:chilo|chili|chilogrammo|chilogrammi)\\b","kg")
            .replaceFirst("(?iu)^(?:grammo|grammi)\\b","g").replaceFirst("(?iu)^(?:litro|litri)\\b","l");
        return n+" "+rest;
    }
    static String repair(String text) {
        if(text==null || ItalianPunctuation.protectedText(text))return text;
        return lists(lists(text,INTRO,true),BUY,false);
    }
    private static String lists(String text,Pattern intro,boolean label){
        Matcher start=intro.matcher(text);StringBuilder out=new StringBuilder();int tail=0;
        while(start.find()){
            if(start.start()<tail)continue;
            int pos=start.end(),end=pos;
            List<String> items=new ArrayList<>();
            while(items.size()<30 && pos<text.length()){
                Matcher m=ITEM.matcher(text).region(pos,text.length());
                if(!m.lookingAt())break;
                String value=item(m);
                if(value==null||STOP.matcher(value).find())break;
                boolean and=m.end()<text.length() && text.substring(m.end()).matches("(?isu)^\\h+e\\h+.*");
                if(m.end()<text.length() && ",;.!?\n".indexOf(text.charAt(m.end()))<0 && !and)break;
                items.add(value);end=m.end();
                if(end>=text.length())break;
                if(and){
                    Matcher conjunction=Pattern.compile("(?iu)\\h+e\\h+").matcher(text).region(end,text.length());
                    if(!conjunction.lookingAt())break;
                    pos=conjunction.end();continue;
                }
                if(",;".indexOf(text.charAt(end))<0)break;
                pos=end+1;while(pos<text.length() && Character.isWhitespace(text.charAt(pos)))pos++;
            }
            if(items.size()<2 || (end<text.length() && (",;".indexOf(text.charAt(end))>=0 || text.substring(end).matches("(?isu)^\\h+e\\h+.*"))))continue;
            out.append(text,tail,start.end());
            if(label && !text.substring(start.start(),start.end()).trim().endsWith(":"))out.append(":");
            out.append(label?"\n":":\n");
            for(int i=0;i<items.size();i++){if(i>0)out.append('\n');out.append(items.get(i));}
            tail=end;
            // Keep the text following the list on its own line, rather than appending
            // an independent sentence to the last purchase.
            if(end<text.length() && ".!?".indexOf(text.charAt(end))>=0){
                int after=end+1;
                while(after<text.length() && Character.isWhitespace(text.charAt(after)))after++;
                if(after<text.length() && after>end+1){
                    out.append(text.charAt(end)).append('\n');tail=after;
                }
            }
        }
        return out.append(text.substring(tail)).toString().replaceAll("(?m)\\h+:(?=\\n)",":").replaceAll("(?m):\\h+\\n",":\n");
    }
}
