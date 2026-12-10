package com.sumizuri.app.feature.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.blocks.ProfileTop
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.profile.Profile
import com.sumizuri.app.data.text.monthYearText
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.profile_edit_short
import com.sumizuri.app.shared.resources.profile_reading_since
import com.sumizuri.app.shared.resources.profile_switch
import com.sumizuri.app.shared.resources.profiles_count
import com.sumizuri.app.ui.kit.card.AppCard
import com.sumizuri.app.ui.kit.card.softFill
import com.sumizuri.app.ui.kit.chips.SoftActionChip
import com.sumizuri.app.ui.kit.cover.WindowCover
import com.sumizuri.app.ui.kit.cover.focus.rememberCoverFrame
import com.sumizuri.app.ui.kit.cover.focus.window
import com.sumizuri.app.ui.kit.page.PageGutter
import com.sumizuri.app.ui.kit.page.bleed
import com.sumizuri.app.ui.motion.AppMotion
import com.sumizuri.app.ui.motion.motionMs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The picture in the card, and the bigger one of the plain top, which reaches halfway into a banner.
private val CardAvatar = 56.dp
private val PlainAvatar = 96.dp
private val AvatarOverlap = 48.dp

// The top a layout shows. A layout saved before there was a choice shows the banner when it was turned on back when it was being tried out, and the card when not.
internal fun shownTop(saved: String?, hadBanner: Boolean): ProfileTop =
    ProfileTop.of(saved) ?: if (hadBanner) ProfileTop.Banner else ProfileTop.Card

// The top of the profile in the look the layout chose. The card holds the picture in a ring, the name, since when the reader has read and how many profiles there are, and a tap on it switches the profile. The plain top sets the same on the page with the ways to switch and edit under them. The banner puts the covers read lately behind the plain top, with the picture over its lower edge, so the two melt into one.
@Composable
internal fun ProfileHeader(
    profile: Profile,
    profileCount: Int,
    // The titles read lately, for the covers of the banner.
    covers: List<Title>,
    top: ProfileTop,
    onSwitch: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    // The bar of the page, drawn on the top of the banner so there is no gap above it.
    bar: (@Composable () -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth()) {
        when (top) {
            ProfileTop.Card -> ProfileCard(profile, profileCount, onSwitch, onEdit)

            ProfileTop.Plain -> PlainTop(profile, profileCount, onSwitch, onEdit, overlap = false)

            ProfileTop.Banner -> {
                Banner(covers, bar)
                PlainTop(profile, profileCount, onSwitch, onEdit, overlap = true)
            }
        }
    }
}

@Composable
private fun ProfileCard(profile: Profile, profileCount: Int, onSwitch: () -> Unit, onEdit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AppCard(Modifier.fillMaxWidth(), onClick = onSwitch) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ProfileAvatar(
                profile.name,
                profile.avatar,
                CardAvatar,
                Modifier.border(2.5.dp, colors.primary, CircleShape).padding(4.dp).clip(CircleShape),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    profile.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Since(profile, profileCount)
            }
            IconButton(onEdit) {
                Icon(Icons.Outlined.Edit, stringResource(Res.string.profile_edit_short), Modifier.size(20.dp))
            }
            Icon(
                Icons.Outlined.UnfoldMore,
                stringResource(Res.string.profile_switch),
                Modifier.padding(end = 8.dp),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlainTop(profile: Profile, profileCount: Int, onSwitch: () -> Unit, onEdit: () -> Unit, overlap: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().then(if (overlap) Modifier.offsetUp(AvatarOverlap) else Modifier)) {
        Row(
            Modifier.padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProfileAvatar(
                profile.name,
                profile.avatar,
                PlainAvatar,
                Modifier
                    .background(colors.background, CircleShape)
                    .border(3.dp, colors.primary, CircleShape)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onEdit),
            )
            Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
                Text(
                    profile.name,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Since(profile, profileCount)
            }
        }
        Actions(onSwitch, onEdit, Modifier.padding(top = 12.dp))
    }
}

// The ways to switch the profile and to edit it.
@Composable
private fun Actions(onSwitch: () -> Unit, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoftActionChip(onSwitch, { Text(stringResource(Res.string.profile_switch)) }, leadingIcon = {
            Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(18.dp))
        })
        SoftActionChip(onEdit, { Text(stringResource(Res.string.profile_edit_short)) }, leadingIcon = {
            Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp))
        })
    }
}

// Since when the reader has read, and how many profiles there are when there is more than one.
@Composable
private fun Since(profile: Profile, profileCount: Int) {
    val since = stringResource(Res.string.profile_reading_since, monthYearText(profile.createdAt))
    val count = pluralStringResource(Res.plurals.profiles_count, profileCount, profileCount)
    Text(
        if (profileCount > 1) "$since · $count" else since,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

// Draws a part higher by the given room and gives back that room below it, so it reaches over what is above.
private fun Modifier.offsetUp(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val up = by.roundToPx()
    layout(placeable.width, (placeable.height - up).coerceAtLeast(0)) { placeable.place(0, -up) }
}
