package com.penutflow.app

import android.app.Application
import com.penutflow.app.data.AppPrefs
import com.penutflow.app.data.ModelManager
import com.penutflow.app.engine.DictationController
import com.penutflow.app.engine.TinyAsrEngine

class PenutFlowApp : Application() {
    lateinit var prefs: AppPrefs
        private set
    lateinit var modelManager: ModelManager
        private set
    lateinit var engine: TinyAsrEngine
        private set
    lateinit var dictation: DictationController
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = AppPrefs(this)
        modelManager = ModelManager(this, prefs)
        engine = TinyAsrEngine()
        dictation = DictationController(this, prefs, modelManager, engine)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            dictation.unloadModel()
        }
    }
}
