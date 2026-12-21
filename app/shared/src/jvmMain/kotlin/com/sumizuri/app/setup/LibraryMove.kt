package com.sumizuri.app.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.sumizuri.app.data.storage.places.LibraryHome
import com.sumizuri.app.data.storage.places.rememberFolderPicker
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.app_name
import com.sumizuri.app.shared.resources.library_gone
import com.sumizuri.app.shared.resources.library_gone_choose
import com.sumizuri.app.shared.resources.library_gone_hint
import com.sumizuri.app.shared.resources.library_gone_none
import com.sumizuri.app.shared.resources.library_gone_usual
import com.sumizuri.app.shared.resources.library_moving
import com.sumizuri.app.shared.resources.library_moving_hint
import com.sumizuri.app.shared.resources.library_moving_line
import com.sumizuri.app.shared.resources.try_again
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.art.InkLinearProgressIndicator
import com.sumizuri.app.ui.kit.art.InkTextButton
import com.sumizuri.app.ui.kit.window.appIcon
import com.sumizuri.app.ui.text.byteSizeText
import com.sumizuri.app.ui.theme.SumizuriTheme
import com.sumizuri.app.ui.theme.ThemeMode
import com.sumizuri.app.ui.theme.spec.ThemePresets
import org.jetbrains.compose.resources.stringResource
import java.io.File
import kotlin.system.exitProcess

private val CardSize = DpSize(520.dp, 320.dp)

// Gives the folder of the library once it is ready to open. A move that was planned is done here, behind a small window that shows how far it is, and a library whose drive is out asks for it instead of opening an empty one. The window of the app comes after this.
fun readyLibrary(usual: File, isOpen: (File) -> Boolean): File {
    // The build and the installed app may share a library, and it never moves while one of them has it open.
    val moves = LibraryHome.hasWork(usual) && !isOpen(LibraryHome.folderOf(usual))
    if (!moves && LibraryHome.isThere(usual)) return LibraryHome.use(usual)
    LaunchSplash.close()
    var ready = false
    application(exitProcessOnExit = false) {
        var there by remember { mutableStateOf(LibraryHome.isThere(usual)) }
        val finish = {
            ready = true
            exitApplication()
        }
        Window(
            // Closing it in the middle of a move ends the app. The library is still whole where it was, and the next start does the move again.
            onCloseRequest = ::exitApplication,
            title = stringResource(Res.string.app_name),
            icon = appIcon(),
            state = rememberWindowState(size = CardSize, position = WindowPosition(Alignment.Center)),
            resizable = false,
        ) {
            SumizuriTheme(ThemeMode.System, ThemePresets.first()) {
                Surface(Modifier.fillMaxSize()) {
                    if (there) {
                        Moving(usual, moves, finish)
                    } else {
                        Missing(usual) { there = LibraryHome.isThere(usual) }
                    }
                }
            }
        }
    }
    if (!ready) exitProcess(0)
    return LibraryHome.use(usual)
}

@Composable
private fun Moving(usual: File, moves: Boolean, onDone: () -> Unit) {
    var done by remember { mutableStateOf(0L to 0L) }
    LaunchedEffect(Unit) {
        if (moves) LibraryHome.carryOut(usual) { now, all -> done = now to all }
        onDone()
    }
    MovingText(done.first, done.second)
}

@Composable
private fun MovingText(now: Long, all: Long) {
    Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.library_moving), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.library_moving_hint), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        InkLinearProgressIndicator(
            progress = { if (all > 0) now.toFloat() / all else 0f },
            modifier = Modifier.fillMaxWidth().height(6.dp),
        )
        Text(
            stringResource(Res.string.library_moving_line, byteSizeText(now), byteSizeText(all)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

// Says that the folder of the library is not there, and lets the person look again, show where it is now, or open the one in the usual folder.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Missing(usual: File, onAgain: () -> Unit) {
    var none by remember { mutableStateOf(false) }
    val pick = rememberFolderPicker { picked ->
        val chosen = picked?.let(::File)
        // The person may pick the folder the library is in, or the one above it.
        val found = listOfNotNull(chosen, chosen?.let { File(it, "Sumizuri") }).firstOrNull(LibraryHome::hasLibrary)
        none = found == null
        if (found != null) {
            LibraryHome.point(usual, found)
            onAgain()
        }
    }
    Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.library_gone), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(Res.string.library_gone_hint, LibraryHome.folderOf(usual).absolutePath),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (none) {
            Text(
                stringResource(Res.string.library_gone_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InkButton(onAgain) { Text(stringResource(Res.string.try_again)) }
            pick?.let { InkTextButton(it) { Text(stringResource(Res.string.library_gone_choose)) } }
            InkTextButton({
                LibraryHome.point(usual, null)
                onAgain()
            }) { Text(stringResource(Res.string.library_gone_usual)) }
        }
    }
}
