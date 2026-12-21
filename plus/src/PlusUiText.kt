package com.voicerewriter

internal object PlusUiText {
    fun polish(p:PolishLevel)=when(p){
        PolishLevel.OFF->"No"
        PolishLevel.LIGHT->"Leggera"
        PolishLevel.MEDIUM->"Media"
        PolishLevel.FULL->"Completa"
    }
    fun blurb(p:PolishLevel)=when(p){
        PolishLevel.OFF->"Solo correzioni automatiche, senza modello."
        PolishLevel.LIGHT->"Corregge maiuscole, spazi e punteggiatura."
        PolishLevel.MEDIUM->"Divide le frasi troppo lunghe e corregge piccoli errori grammaticali."
        PolishLevel.FULL->"Correzione più ampia, con una lieve riscrittura se necessaria."
    }
    fun language(s:String)=when(s){"Italian"->"Italiano";"English"->"Inglese";"French"->"Francese";"German"->"Tedesco";"Spanish"->"Spagnolo";else->s}
    fun category(s:String)=when(s){"Email & docs"->"Email e documenti";"Chat & messaging"->"Chat e messaggi";"Social"->"Social";"Notes"->"Note";"Code"->"Codice";else->s}
    fun summary(s:String)=s.replace("Italian","Italiano").replace("on-device","sul dispositivo").replace("custom endpoint","server personalizzato")
        .replace("Smart cleanup on","Correzione automatica attiva").replace("Smart cleanup off","Correzione automatica disattivata")
        .replace("AI polish off","AI disattivata").replace("AI polish light","AI leggera").replace("AI polish medium","AI media").replace("AI polish full","AI completa")
        .replace("Only in text fields","Solo nei campi di testo").replace("Always visible","Sempre visibile").replace("Off","Disattivata")
        .replace("History off · nothing is saved","Cronologia disattivata").replace("History on · audio","Cronologia attiva · audio")
        .replace("kept forever","conservato senza scadenza").replace("kept ","conservato ").replace(" days"," giorni")
}
