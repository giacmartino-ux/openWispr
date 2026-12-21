package com.voicerewriter;
import java.util.regex.*;
import java.util.*;
/** Only format a clearly introduced list, retaining the original quantities and words. */
final class ItalianQuantities {
    private static final String Q="(?:un|uno|una|due|tre|quattro|cinque|sei|sette|otto|nove|dieci|\\d+(?:[,.]\\d+)?)\\h+(?:kg|g|chili?|chilo|chilogramm[oi]|gramm[oi]|l|litri?|litro|pacch[io]|confezion[ei]|bottigli[ae]|scatol[ae])\\h+(?:di|d['’])\\h*[\\p{L}\\p{M}’'-]+(?:\\h+[\\p{L}\\p{M}’'-]+){0,3}";
    private static final Pattern INTRO=Pattern.compile("(?iu)\\b(?:appunti|elenco|lista della spesa|lista|ingredienti|prodotti|seguenti|spesa|ordine)\\h*:\\h*");
    private static final Pattern ITEM=Pattern.compile("(?iu)"+Q);
    static String repair(String text) {
        if(text==null || ItalianPunctuation.protectedText(text))return text;
        Matcher start=INTRO.matcher(text);StringBuilder out=new StringBuilder();int tail=0;
        while(start.find()){
            if(start.start()<tail)continue;
            int pos=start.end(),end=pos;
            List<String> items=new ArrayList<>();
            while(items.size()<30 && pos<text.length()){
                Matcher m=ITEM.matcher(text).region(pos,text.length());
                if(!m.lookingAt())break;
                String item=m.group();
                if(item.matches("(?iu).*\\b(?:poi|dopo|ora|oggi|domani|perché|sono|è|sarà|voglio|devo|questo|questa|quindi|grazie|non)\\b.*"))break;
                if(m.end()<text.length() && ",;.!?\n".indexOf(text.charAt(m.end()))<0)break;
                items.add(item);end=m.end();
                if(end>=text.length() || ",;".indexOf(text.charAt(end))<0)break;
                pos=end+1;while(pos<text.length() && Character.isWhitespace(text.charAt(pos)))pos++;
            }
            if(items.size()<3 || (end<text.length() && ",;".indexOf(text.charAt(end))>=0))continue;
            out.append(text,tail,start.end()).append('\n');
            for(int i=0;i<items.size();i++){if(i>0)out.append('\n');out.append(items.get(i));}
            tail=end;
        }
        return out.append(text.substring(tail)).toString();
    }
}
