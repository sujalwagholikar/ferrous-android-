package com.sujalwagholikar.ferrous

import android.app.Application
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.sujalwagholikar.ferrous.bridge.PythonBridge

/**
 * Starts the embedded Python runtime once, for the lifetime of the
 * process, and hands the bridge the app's files directory so the
 * SQLite database lands in app-private storage (never external/shared
 * storage, which matters once offline downloads are added too).
 *
 * Chaquopy's [Python] instance is a singleton for the whole process —
 * starting it here (rather than lazily on first use) means the first
 * screen the user sees never pays the Python-interpreter-boot cost;
 * it happens once, before any Activity is created.
 */
class FerrousApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(this))
        }

        val dbPath = filesDir.resolve("ferrous.db").absolutePath
        PythonBridge.init(dbPath)
    }
}
