package com.voicerewriter

import android.app.Application

class PlusApplication:Application() {
    override fun onCreate() {
        super.onCreate()
        // Run before any activity, bubble or receiver can write a new dictation.
        runCatching { PlusArchive.resetOnce(this) }.onFailure {
            PlusArchive.warning.value="Azzeramento storico non riuscito. Non iniziare il laboratorio prima di verificare l’archivio."
        }
    }
}
