package com.sumizuri.app.feature.trackers

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.tracker_ended_later
import com.sumizuri.app.shared.resources.tracker_ended_message
import com.sumizuri.app.shared.resources.tracker_ended_sign_in
import com.sumizuri.app.shared.resources.tracker_ended_title
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.art.InkOutlinedButton
import com.sumizuri.app.ui.kit.dialog.AppDialog
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// Tells the person once when a tracker stopped taking their login, which stops its sync, and takes them to the trackers to sign in again.
@Composable
fun TrackerEndedPrompt(onOpenTrackers: () -> Unit) {
    val trackers = LocalAppContainer.current.trackers
    val scope = rememberCoroutineScope()
    val accounts by remember(trackers) { trackers.signedIn }.collectAsStateWithLifecycle(emptyMap())
    val tracker = accounts.entries.firstOrNull { it.value.ended && !it.value.told }?.key ?: return

    fun told(then: () -> Unit = {}) = scope.launch {
        trackers.markTold(tracker)
        then()
    }
    AppDialog(
        { told() },
        confirmButton = {
            InkButton({ told(onOpenTrackers) }) { Text(stringResource(Res.string.tracker_ended_sign_in)) }
        },
        dismissButton = {
            InkOutlinedButton({ told() }) { Text(stringResource(Res.string.tracker_ended_later)) }
        },
        title = { Text(stringResource(Res.string.tracker_ended_title, tracker.label)) },
        text = { Text(stringResource(Res.string.tracker_ended_message, tracker.label)) },
    )
}
