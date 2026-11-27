package com.ayomancing.surfia

import android.app.Application
import com.ayomancing.surfia.di.AppContainer
import com.ayomancing.surfia.di.createAppContainer

/** Builds the Firebase-backed [AppContainer] once per process. */
class SurfiaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = createAppContainer(this)
    }
}
