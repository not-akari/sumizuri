package com.sumizuri.app.feature.widget

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.sumizuri.app.data.widget.HomeWidget
import com.sumizuri.app.data.widget.HomeWidgets
import com.sumizuri.app.feature.settings.SettingsPageFrame
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.home_widgets_add
import com.sumizuri.app.shared.resources.home_widgets_hint
import com.sumizuri.app.shared.resources.home_widgets_title
import com.sumizuri.app.ui.kit.setting.SettingIcon
import com.sumizuri.app.ui.kit.setting.SettingRow
import com.sumizuri.app.ui.kit.setting.SettingsSection
import org.jetbrains.compose.resources.stringResource

// The widgets of the home screen, each with what it shows. Where the home screen allows it a tap puts one there, and elsewhere the page tells how.
@Composable
internal fun WidgetsRoute(onBack: () -> Unit) {
    val canAdd = HomeWidgets.canAdd
    val how: String? = if (canAdd) null else stringResource(HomeWidgets.howTo)
    SettingsPageFrame(Res.string.home_widgets_title, onBack, subtitle = Res.string.home_widgets_hint) {
        SettingsSection(null, how) {
            for (widget in HomeWidgets.offered) {
                row {
                    SettingRow(
                        stringResource(widget.title),
                        subtitle = stringResource(widget.hint),
                        leading = { SettingIcon(iconOf(widget)) },
                        trailing = if (canAdd) {
                            {
                                TextButton(
                                    { HomeWidgets.add(widget) },
                                ) { Text(stringResource(Res.string.home_widgets_add)) }
                            }
                        } else {
                            null
                        },
                        onClick = if (canAdd) {
                            { HomeWidgets.add(widget) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

private fun iconOf(widget: HomeWidget): ImageVector = when (widget) {
    HomeWidget.Continue -> Icons.Outlined.AutoStories
    HomeWidget.News -> Icons.Outlined.NewReleases
    HomeWidget.NewsList -> Icons.AutoMirrored.Outlined.ViewList
    HomeWidget.Year -> Icons.Outlined.CalendarMonth
}
