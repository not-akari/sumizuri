package com.sumizuri.app

import android.app.Application
import android.content.pm.ApplicationInfo
import com.sumizuri.app.core.AppBuild
import com.sumizuri.app.core.log.AndroidLogSink
import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.log.CrashReport
import com.sumizuri.app.core.log.LogFile
import com.sumizuri.app.data.AppContainer
import com.sumizuri.app.data.db.databaseBuilder
import com.sumizuri.app.data.db.legacyDatabaseFile
import com.sumizuri.app.data.profile.ProfileHost
import com.sumizuri.app.data.profile.ProfileRegistry
import com.sumizuri.app.source.browser.page.AndroidRenderPageFactory
import com.sumizuri.app.widget.WidgetPins
import com.sumizuri.app.widget.Widgets
import okio.Path.Companion.toPath

// The database lives as long as the process, so a rotation does not open it a second time.
class SumizuriApplication : Application() {
    val profiles by lazy {
        val pages = AndroidRenderPageFactory(this)
        val solver = AndroidChallengeSolver(this)
        val registry = ProfileRegistry(filesDir.absolutePath.toPath(), legacyDatabaseFile(this).toPath())
        ProfileHost(
            registry,
        ) { file -> AppContainer(databaseBuilder(this, file.toString()), pages, solver, file.toString()) }
    }

    override fun onCreate() {
        super.onCreate()
        // The log also goes to a file, so what happened can be read when the phone was not on a computer.
        val logFile = LogFile(filesDir.absolutePath.toPath(), AndroidLogSink())
        AppLog.sink = logFile
        CrashReport.install(filesDir.absolutePath.toPath(), logFile.earlier)
        AppBuild.isDebug = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        // The check while the app is closed reaches the profiles through this.
        AndroidApp.context = this
        AndroidApp.profiles = { profiles }
        AndroidApp.libraryChanged = { Widgets.refresh(this) }
        // The TV app shares this code but has no widgets.
        if (!AndroidApp.tvApp) AndroidApp.widgets = WidgetPins(this)
        AppLog.info("app", "android start")
    }
}
