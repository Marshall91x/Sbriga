package it.manu.sbriga

import android.app.Application
import it.manu.sbriga.di.AppContainer

class SbrigaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
