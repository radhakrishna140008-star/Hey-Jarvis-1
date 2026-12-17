package com.example

import android.app.Application

class JarvisApplication : Application() {
    val assistantRuntime: JarvisAssistantRuntime by lazy {
        JarvisAssistantRuntime.getInstance(this)
    }
}
