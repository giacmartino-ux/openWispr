package com.voicerewriter

import com.voicerewriter.textproc.VocabCorrector
import com.voicerewriter.textproc.VocabEntry
import java.util.Locale

/** Italian: conservative exact matching. No phonetic substitution and no automatically
 * learned single-word aliases. Explicit multi-word snippets and manual aliases still work. */
internal object PlusVocab {
    private val protected = setOf(
        "mandi","manda","mando","mandare","mandato","mandiamo","mandate","qualcuno","qualcosa",
        "che","chi","come","quando","dove","perché","perche","anche","solo","sono","siamo","siete",
        "stai","stiamo","stanno","stato","stati","stata","state","avere","avuto","abbiamo","avete",
        "voglio","vorrei","vogliono","credo","penso","spero","posso","possiamo","devo","dobbiamo",
        "fare","fatto","dire","detto","dico","dice","dici","vado","vai","viene","vieni","venire",
        "grazie","ciao","bene","male","domani","oggi","ieri","tempo","casa","mare","punto",
        "questo","questa","quello","quella","qui","qua","loro","nostro","vostro","mamma","papà",
        "scusa","scusami","aspetta","aspetto","parlo","parla","parlare","tutti","tutte","tutto",
        "non","mai","ancora","allora","dunque","però","quindi","prima","dopo","sì","no")
    private fun norm(s:String)=s.trim().lowercase(Locale.ROOT)
    fun correct(text:String, vocab:List<VocabEntry>, hindi:Boolean, italian:Boolean):String {
        if(!italian) return VocabCorrector.correct(text,vocab,hindi)
        return VocabCorrector.correct(text,vocab,hindi,guardItalian=true)
    }
    fun allow(source:String,replacement:String,snippet:Boolean,learned:Boolean):Boolean {
        if(snippet) return true
        val s=norm(source); val r=norm(replacement)
        if(s==r) return !source.firstOrNull().let { it?.isUpperCase()==true } ||
            replacement.firstOrNull()?.isUpperCase()==true
        if(!s.contains(' ')) {
            if(s in protected || learned) return false
            // A correctly capitalized word must not be replaced by a lowercase alias target.
            if(source.firstOrNull()?.isUpperCase()==true && replacement.firstOrNull()?.isUpperCase()!=true) return false
        }
        return true
    }
}
