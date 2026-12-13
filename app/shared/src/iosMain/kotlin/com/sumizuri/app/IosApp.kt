@file:OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class)

package com.sumizuri.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeUIViewController
import com.sumizuri.app.core.AppBuild
import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.log.CrashReport
import com.sumizuri.app.core.log.IosLogSink
import com.sumizuri.app.core.log.LogFile
import com.sumizuri.app.core.log.StartGuard
import com.sumizuri.app.core.perf.PerfWatch
import com.sumizuri.app.core.perf.markUiThread
import com.sumizuri.app.data.AppContainer
import com.sumizuri.app.data.db.databaseBuilder
import com.sumizuri.app.data.profile.ProfileHost
import com.sumizuri.app.data.profile.ProfileRegistry
import com.sumizuri.app.data.share.Incoming
import com.sumizuri.app.data.storage.bringIntoSight
import com.sumizuri.app.data.widget.WidgetWriter
import com.sumizuri.app.feature.rescue.StartGate
import com.sumizuri.app.navigation.AppLinks
import com.sumizuri.app.source.browser.IosChallengeSolver
import com.sumizuri.app.source.browser.page.IosRenderPageFactory
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath
import platform.Foundation.*
import platform.UIKit.*
import platform.UserNotifications.*
import platform.darwin.*
import kotlin.experimental.ExperimentalNativeApi

// The folder the app keeps its libraries, settings and log in, which the person cannot reach from the Files app.
private fun appFolder(): String {
    val url = NSFileManager.defaultManager.URLForDirectory(
        NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return url?.path ?: error("The folder of the app could not be made")
}

// A notice that comes while the app is open is shown like one that comes while it is closed.
private class NoticeShower :
    NSObject(),
    UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) {
        withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionSound)
    }
}

// What the screen of the iPhone needs from the app: the libraries, which live as long as the process, and the start of the things that run without a screen. The project in iosApp calls these.
object IosApp {
    // The sides the screen may take when nothing holds it: every side on an iPad, and all but upside down on an iPhone, as the Info.plist of the app says.
    val freeSides: ULong
        get() = if (UIDevice.currentDevice.userInterfaceIdiom ==
            UIUserInterfaceIdiomPad
        ) {
            UIInterfaceOrientationMaskAll
        } else {
            UIInterfaceOrientationMaskAllButUpsideDown
        }

    // The sides the screen may take now, which the delegate of the app answers iOS with. A video that holds the screen on its side narrows them.
    var screenSides: ULong = freeSides

    val profiles: ProfileHost by lazy {
        val folder = appFolder()
        val pages = IosRenderPageFactory()
        val solver = IosChallengeSolver()
        val registry = ProfileRegistry(folder.toPath(), "$folder/sumizuri.db".toPath())
        ProfileHost(registry) { file -> AppContainer(databaseBuilder(file.toString()), pages, solver, file.toString()) }
    }

    // Set by the Swift side, which alone can tell iOS to draw the widgets again.
    var widgetsChanged: () -> Unit = {}

    // Set by the Swift side, which can ask iOS 16 and newer to turn the screen without breaking the start of the app on iOS 15.
    var turnScreen: () -> Unit = {}

    // Set by the Swift side when the app was started from the safe mode action of its icon on the home screen.
    var askedSafe = false

    // The safe mode action used while the app was still open, which asks the next start for it before the Swift side closes the app. Leaving this way is not an end the next start should report.
    fun askSafeNextStart() {
        StartGuard.askNextStart(true)
        CrashReport.inUse(false)
    }

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var widgetJob: Job? = null

    // Leaves what the widgets show on the way out, asking iOS for the moment it takes.
    private fun writeWidgets() {
        val look = AppStart.look ?: return
        val app = UIApplication.sharedApplication
        var task = UIBackgroundTaskInvalid

        fun done() {
            if (task != UIBackgroundTaskInvalid) app.endBackgroundTask(task)
            task = UIBackgroundTaskInvalid
        }
        val before = widgetJob
        val job = widgetScope.launch(start = CoroutineStart.LAZY) {
            // An older write must not finish after this one, since it may hold titles that are hidden by now.
            before?.cancelAndJoin()
            try {
                WidgetWriter.write(profiles.container.value, look) {
                    dispatch_async(dispatch_get_main_queue()) { widgetsChanged() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.warn("widget", "not written: ${e.message}")
            } finally {
                dispatch_async(dispatch_get_main_queue()) { done() }
            }
        }
        widgetJob = job
        task = app.beginBackgroundTaskWithExpirationHandler {
            job.cancel()
            done()
        }
        job.start()
    }

    private val shower = NoticeShower()
    private var started = false

    // Sets up the log, the build kind and the lock that counts the time the app is away. It is safe to call again.
    fun start() {
        if (started) return
        started = true
        markUiThread()
        // The log also goes to a file, so what happened can be read when the phone was not on a computer.
        val logFile = LogFile(appFolder().toPath(), IosLogSink())
        AppLog.sink = logFile
        CrashReport.install(appFolder().toPath(), logFile.earlier)
        StartGuard.begin(appFolder().toPath(), askedSafe)
        bringIntoSight(appFolder().toPath())
        AppBuild.isDebug = Platform.isDebugBinary
        UNUserNotificationCenter.currentNotificationCenter().delegate = shower
        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(
            UIApplicationDidEnterBackgroundNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) {
            // The rescue page keeps the library closed, so leaving it touches nothing.
            if (!StartGuard.holding.value) {
                profiles.container.value.lock
                    .onAway()
                writeWidgets()
            }
        }
        center.addObserverForName(
            UIApplicationWillEnterForegroundNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) {
            if (!StartGuard.holding.value) {
                profiles.container.value.lock
                    .onBack()
            }
        }
        // While the app is on screen, an end that comes without leaving it is reported on the next start.
        center.addObserverForName(
            UIApplicationDidBecomeActiveNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) {
            CrashReport.inUse(true)
        }
        center.addObserverForName(
            UIApplicationWillResignActiveNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) {
            CrashReport.inUse(false)
        }
        // The system closes an app that keeps using too much memory after this warning, so it goes in the log with the screen.
        center.addObserverForName(
            UIApplicationDidReceiveMemoryWarningNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) {
            AppLog.warn("perf", "the system warned that memory is low on ${PerfWatch.screen}")
        }
        AppLog.info("app", "ios start")
    }

    // A link of the app the system opened, such as from a button on a site.
    fun open(link: String) {
        AppLinks.open(link)
    }

    // A file the system opened the app with, copied by the app where it may read it, which goes to the import page.
    fun openFile(path: String) {
        Incoming.open(path.toPath())
    }
}

// The screen the project in iosApp shows. Each frame is put together for the graphics chip on a thread of its own, which leaves the main thread more of each frame. A start that opens on the rescue page, asked for or after the app ended early three times, draws the plain way, in case that ever goes wrong on some iPhone.
@OptIn(ExperimentalComposeUiApi::class)
fun MainViewController(): UIViewController {
    IosApp.start()
    return ComposeUIViewController(configure = { parallelRendering = !StartGuard.holding.value }) {
        StartGate { App(IosApp.profiles) }
    }
}
