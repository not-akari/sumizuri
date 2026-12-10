package com.sumizuri.app.feature.rescue

import com.sumizuri.app.core.quietly
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.sumizuri.app.AppStart
import com.sumizuri.app.core.log.CrashReport
import com.sumizuri.app.core.log.RescueReason
import com.sumizuri.app.core.log.StartGuard
import com.sumizuri.app.data.backup.copySize
import com.sumizuri.app.data.backup.rescueCopy
import com.sumizuri.app.data.backup.zipRescueCopy
import com.sumizuri.app.data.share.Incoming
import com.sumizuri.app.data.storage.visibleFolder
import com.sumizuri.app.navigation.AppLinks
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.backup_auto_open
import com.sumizuri.app.shared.resources.rescue_auto_copy
import com.sumizuri.app.shared.resources.rescue_body
import com.sumizuri.app.shared.resources.rescue_copied
import com.sumizuri.app.shared.resources.rescue_copy
import com.sumizuri.app.shared.resources.rescue_copy_failed
import com.sumizuri.app.shared.resources.rescue_copy_report
import com.sumizuri.app.shared.resources.rescue_copying
import com.sumizuri.app.shared.resources.rescue_error
import com.sumizuri.app.shared.resources.rescue_normal_start
import com.sumizuri.app.shared.resources.rescue_open_files
import com.sumizuri.app.shared.resources.rescue_report_copied
import com.sumizuri.app.shared.resources.rescue_safe_hint
import com.sumizuri.app.shared.resources.rescue_safe_start
import com.sumizuri.app.shared.resources.rescue_save
import com.sumizuri.app.shared.resources.rescue_save_failed
import com.sumizuri.app.shared.resources.rescue_saved
import com.sumizuri.app.shared.resources.rescue_saving
import com.sumizuri.app.shared.resources.rescue_title
import com.sumizuri.app.shared.resources.rescue_where_app
import com.sumizuri.app.shared.resources.rescue_where_files
import com.sumizuri.app.shared.resources.rescue_where_folder
import com.sumizuri.app.shared.resources.safe_body_asked
import com.sumizuri.app.shared.resources.safe_title
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.art.InkTextButton
import com.sumizuri.app.ui.kit.art.InkTonalButton
import com.sumizuri.app.ui.kit.canOpenFolder
import com.sumizuri.app.ui.kit.input.rememberCopyText
import com.sumizuri.app.ui.kit.input.rememberFileSaver
import com.sumizuri.app.ui.kit.openFolder
import com.sumizuri.app.ui.text.byteSizeText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path
import org.jetbrains.compose.resources.stringResource

// The line of a report that names the error.
private const val ErrorLine = "Error: "

private sealed interface CopyState {
    data object Idle : CopyState

    data object Copying : CopyState

    data class Done(val copy: Path) : CopyState

    data class Failed(val why: String) : CopyState
}

// Saving a copy as one file: it is packed first, then waits while the person picks where it goes.
private enum class SaveState { Idle, Packing, Choosing, Saved, Failed }

// Leaves safe mode for the app, in safe mode or as it normally starts. Safe mode lets go of the links and the file the app was opened with, in case one of them is what closed it.
private fun start(safe: Boolean) {
    if (safe) {
        AppLinks.dropAll()
        Incoming.openedTaken()
    }
    StartGuard.release(safe)
}

// Says why safe mode opened, offers to copy the library before anything else is tried, to save that copy as one file and to show where it is, and lets the person start in safe mode or as normal. The first button takes the focus, so a TV remote or a keyboard can use the page at once.
@Composable
internal fun SafeModePage(windowBar: (@Composable () -> Unit)?) {
    LaunchedEffect(Unit) { AppStart.markDrawn() }
    val report by CrashReport.last.collectAsState()
    val autoCopy by StartGuard.autoCopy.collectAsState()
    val crashes = StartGuard.reason == RescueReason.Crashes
    val error =
        remember(report) { report?.lineSequence()?.firstOrNull { it.startsWith(ErrorLine) }?.removePrefix(ErrorLine) }
    var copy by remember { mutableStateOf<CopyState>(CopyState.Idle) }
    var save by remember { mutableStateOf(SaveState.Idle) }
    var reportCopied by remember { mutableStateOf(false) }
    // The copy that is ready to save or show, the one made here or else the one made on its own.
    val ready = (copy as? CopyState.Done)?.copy ?: autoCopy
    val size by produceState<Long?>(null, ready) { value = ready?.let { runCatching { copySize(it) }.getOrNull() } }
    val busy = copy is CopyState.Copying || save == SaveState.Packing || save == SaveState.Choosing
    // The packed file waits here while the person picks where it goes, and is deleted once it is saved.
    var packed by remember { mutableStateOf<Path?>(null) }
    val saver = rememberFileSaver { saved ->
        save = if (saved) SaveState.Saved else SaveState.Idle
        packed?.let { quietly { FileSystem.SYSTEM.delete(it) } }
        packed = null
    }
    val scope = rememberCoroutineScope()
    val copyText = rememberCopyText()
    val first = remember { FocusRequester() }
    val saveFocus = remember { FocusRequester() }
    // The focus starts on making a copy, and moves to saving it once there is one.
    LaunchedEffect(ready != null) { quietly { if (ready == null) first.requestFocus() else saveFocus.requestFocus() } }
    PlainTheme {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            windowBar?.invoke()
            Box(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(if (crashes) Res.string.rescue_title else Res.string.safe_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        if (crashes) {
                            stringResource(Res.string.rescue_body, StartGuard.failedStarts)
                        } else {
                            stringResource(Res.string.safe_body_asked)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (crashes && (error != null || report != null)) {
                        // The error, with a button at its end that copies the whole report for a bug report.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                error?.let { stringResource(Res.string.rescue_error, it) }.orEmpty(),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                            )
                            report?.let { text ->
                                IconButton({
                                    copyText(text)
                                    reportCopied = true
                                }) {
                                    Icon(
                                        if (reportCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                        stringResource(
                                            if (reportCopied) Res.string.rescue_report_copied else Res.string.rescue_copy_report,
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    CopyNote(copy, ready, size)
                    // A copy made on its own at this start is as new as one made now, so the page offers to save it instead.
                    if (ready == null) {
                        InkButton(
                            onClick = {
                                val folder = StartGuard.folder ?: return@InkButton
                                copy = CopyState.Copying
                                save = SaveState.Idle
                                scope.launch {
                                    copy = try {
                                        CopyState.Done(rescueCopy(folder, StartGuard.library))
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        CopyState.Failed(e.message ?: e::class.simpleName.orEmpty())
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().focusRequester(first),
                            enabled = !busy,
                        ) { Text(stringResource(Res.string.rescue_copy)) }
                    }
                    ready?.let { done ->
                        SaveNote(save)
                        InkButton(
                            onClick = {
                                save = SaveState.Packing
                                scope.launch {
                                    val zip = try {
                                        zipRescueCopy(done)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        save = SaveState.Failed
                                        return@launch
                                    }
                                    packed = zip
                                    save = SaveState.Choosing
                                    saver(zip.name, zip)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().focusRequester(saveFocus),
                            enabled = !busy,
                        ) { Text(stringResource(Res.string.rescue_save)) }
                        if (canOpenFolder(done.toString())) {
                            InkTextButton({ openFolder(done.toString()) }, Modifier.fillMaxWidth()) {
                                Text(
                                    stringResource(
                                        if (visibleFolder() != null) Res.string.rescue_open_files else Res.string.backup_auto_open,
                                    ),
                                )
                            }
                        }
                    }
                    InkTonalButton({ start(safe = true) }, Modifier.fillMaxWidth(), enabled = !busy) {
                        Text(stringResource(Res.string.rescue_safe_start))
                    }
                    Text(
                        stringResource(Res.string.rescue_safe_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    InkTextButton({ start(safe = false) }, Modifier.fillMaxWidth(), enabled = !busy) {
                        Text(stringResource(Res.string.rescue_normal_start))
                    }
                }
            }
        }
    }
}

// Says how far the copy got, how big it is and where the person finds it: in the Files app, in a folder of the computer, or inside the app, where only saving it as a file gets it out.
@Composable
private fun CopyNote(copy: CopyState, ready: Path?, size: Long?) {
    val style = MaterialTheme.typography.bodyMedium
    when (copy) {
        CopyState.Copying -> {
            Text(stringResource(Res.string.rescue_copying), style = style)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        is CopyState.Failed -> Text(
            stringResource(Res.string.rescue_copy_failed, copy.why),
            color = MaterialTheme.colorScheme.error,
            style = style,
        )

        else -> Unit
    }
    if (ready == null || size == null) return
    Text(
        stringResource(
            if (copy is CopyState.Done) Res.string.rescue_copied else Res.string.rescue_auto_copy,
            byteSizeText(size),
        ),
        style = style,
    )
    Text(
        when {
            visibleFolder() != null -> stringResource(Res.string.rescue_where_files)
            canOpenFolder(ready.toString()) -> stringResource(Res.string.rescue_where_folder, ready.toString())
            else -> stringResource(Res.string.rescue_where_app)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SaveNote(save: SaveState) {
    val style = MaterialTheme.typography.bodyMedium
    when (save) {
        SaveState.Packing -> {
            Text(stringResource(Res.string.rescue_saving), style = style)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        SaveState.Saved -> Text(stringResource(Res.string.rescue_saved), style = style)

        SaveState.Failed -> Text(
            stringResource(Res.string.rescue_save_failed),
            color = MaterialTheme.colorScheme.error,
            style = style,
        )

        else -> Unit
    }
}
