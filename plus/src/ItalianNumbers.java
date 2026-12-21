package com.voicerewriter;

import java.util.*;
import java.util.regex.*;
import java.text.Normalizer;

/** Context-limited number formatting. Never infer missing digits or rewrite arbitrary identifiers. */
final class ItalianNumbers {
    private static final String[] SMALL={"zero","uno","due","tre","quattro","cinque","sei","sette","otto","nove","dieci","undici","dodici","tredici","quattordici","quindici","sedici","diciassette","diciotto","diciannove"};
    private static final String[] TENS={"","","venti","trenta","quaranta","cinquanta","sessanta","settanta","ottanta","novanta"};
    private static final String[] MONTHS={"gennaio","febbraio","marzo","aprile","maggio","giugno","luglio","agosto","settembre","ottobre","novembre","dicembre"};
    private static final Map<String,Integer> CARDINALS=new HashMap<>();
    static {
        for(int i=0;i<=2099;i++)CARDINALS.put(word(i),i);
        CARDINALS.put("un",1);CARDINALS.put("una",1);CARDINALS.put("primo",1);
    }
    private static String word(int n){
        if(n<20)return SMALL[n];
        if(n<100){int rem=n%10;String ten=TENS[n/10];if(rem==1||rem==8)ten=ten.substring(0,ten.length()-1);return ten+(rem==0?"":word(rem));}
        if(n<1000){int rem=n%100;String hundred=(n/100==1?"":word(n/100))+"cento";if(rem>=80&&rem<90)hundred=hundred.substring(0,hundred.length()-1);return hundred+(rem==0?"":word(rem));}
        int rem=n%1000;return (n/1000==1?"mille":word(n/1000)+"mila")+(rem==0?"":word(rem));
    }
    private static String normalize(String s){return Normalizer.normalize(s.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}","");}
    static Integer value(String s){
        if(s.matches("[0-9]{1,4}"))return Integer.parseInt(s);
        return CARDINALS.get(normalize(s));
    }
    static String quantity(String s){
        if(s.matches("[0-9]+(?:[,.][0-9]+)?"))return s;
        Integer n=value(s);return n==null||n==0?s:Integer.toString(n);
    }
    private static final Pattern DATE=Pattern.compile("(?iu)(\\b(?:il|del|dal|in data|data di nascita(?:\\h+è)?|sono nat[oa](?:\\h+il)?|è nat[oa](?:\\h+il)?|data di oggi(?:\\h+che è)?|oggi è|domani è)\\h+)([\\p{L}\\p{M}0-9]+)\\h+(gennaio|febbraio|marzo|aprile|maggio|giugno|luglio|agosto|settembre|ottobre|novembre|dicembre)\\h+([\\p{L}\\p{M}0-9]+)(?![\\p{L}\\p{M}\\p{N}])");
    static String dates(String text){
        Matcher m=DATE.matcher(text);StringBuffer out=new StringBuffer();
        while(m.find()){
            Integer d=value(m.group(2)),y=value(m.group(4));
            int month=Arrays.asList(MONTHS).indexOf(normalize(m.group(3)))+1;
            String replacement=m.group();
            if(d!=null&&y!=null&&y>=1900&&y<=2099&&month>0){
                boolean leap=y%4==0&&(y%100!=0||y%400==0);
                int[] days={31,leap?29:28,31,30,31,30,31,31,30,31,30,31};
                if(d>=1&&d<=days[month-1])replacement=m.group(1)+String.format(Locale.ROOT,"%02d/%02d/%04d",d,month,y);
            }
            m.appendReplacement(out,Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);return out.toString();
    }
}
