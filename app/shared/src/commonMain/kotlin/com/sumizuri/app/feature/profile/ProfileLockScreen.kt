package com.sumizuri.app.feature.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.sumizuri.app.data.profile.LocalProfiles
import com.sumizuri.app.data.profile.Profile
import com.sumizuri.app.data.profile.ProfileLock
import com.sumizuri.app.feature.tv.profile.WhoAsked
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.profile_pin_ask
import com.sumizuri.app.shared.resources.profile_pin_forgot
import com.sumizuri.app.shared.resources.profile_pin_others
import com.sumizuri.app.shared.resources.profile_pin_recover_back
import com.sumizuri.app.shared.resources.profile_pin_recover_hint
import com.sumizuri.app.shared.resources.profile_pin_recovery
import com.sumizuri.app.shared.resources.profile_pin_recovery_wrong
import com.sumizuri.app.ui.kit.art.InkTextButton
import com.sumizuri.app.ui.security.PinEntry
import com.sumizuri.app.ui.tv.LocalTv
import com.sumizuri.app.ui.tv.TvButton
import com.sumizuri.app.ui.tv.tvCard
import org.jetbrains.compose.resources.stringResource

private val OpenFace = 84.dp
private val OtherFace = 52.dp

// Takes the place of the app while the open profile waits for its PIN: whose profile it is, the PIN, and the other profiles to go to instead. A forgotten PIN is opened with its recovery code. Back never leads into the app.
@Composable
internal fun ProfileLockScreen(lock: ProfileLock) {
    val profiles = LocalProfiles.current
    val registry by profiles.state.collectAsStateWithLifecycle()
    val active = registry.active
    var recovering by remember { mutableStateOf(false) }
    // The other profiles are offered here already, so a TV does not ask who is watching once more after it.
    SideEffect { WhoAsked.done = true }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true) {
        recovering = false
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(24.dp).widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ProfileAvatar(active.name, active.avatar, OpenFace)
                Text(
                    if (recovering) active.name else stringResource(Res.string.profile_pin_ask, active.name),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                if (recovering) {
                    Text(
                        stringResource(Res.string.profile_pin_recover_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                // Made anew for the other kind of code, so nothing typed for one is left for the other.
                key(recovering) {
                    if (recovering) {
                        PinEntry(
                            label = Res.string.profile_pin_recovery,
                            wrongText = Res.string.profile_pin_recovery_wrong,
                            waitLeft = lock::waitLeft,
                            onTry = lock::recover,
                        )
                    } else {
                        PinEntry(waitLeft = lock::waitLeft, onTry = lock::open)
                    }
                }
                val other = if (recovering) Res.string.profile_pin_recover_back else Res.string.profile_pin_forgot
                if (LocalTv.current) {
                    TvButton(stringResource(other), { recovering = !recovering }, main = false)
                } else {
                    InkTextButton({ recovering = !recovering }) { Text(stringResource(other)) }
                }
                Others(registry.profiles.filter { it.id != active.id }, profiles::switchTo)
            }
        }
    }
}

@Composable
private fun Others(profiles: List<Profile>, onPick: (Long) -> Unit) {
    if (profiles.isEmpty()) return
    Text(
        stringResource(Res.string.profile_pin_others),
        Modifier.padding(top = 12.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (profile in profiles) {
            val pick = { onPick(profile.id) }
            Column(
                Modifier.width(OtherFace + 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val press = if (LocalTv.current) {
                    Modifier.tvCard(pick, CircleShape)
                } else {
                    Modifier.clip(CircleShape).clickable(onClickLabel = profile.name, onClick = pick)
                }
                Box(press.padding(4.dp)) { ProfileAvatar(profile.name, profile.avatar, OtherFace) }
                Text(
                    profile.name,
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
