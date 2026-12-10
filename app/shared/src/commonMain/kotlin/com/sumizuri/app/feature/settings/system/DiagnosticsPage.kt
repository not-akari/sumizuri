package com.sumizuri.app.feature.settings.system

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.sumizuri.app.BuildInfo
import com.sumizuri.app.core.AppBuild
import com.sumizuri.app.core.log.StartGuard
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.storage.StorageUse
import com.sumizuri.app.feature.settings.SettingsPageFrame
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.app_name
import com.sumizuri.app.shared.resources.diagnostics_copy
import com.sumizuri.app.shared.resources.diagnostics_copy_hint
import com.sumizuri.app.shared.resources.diagnostics_crash_test
import com.sumizuri.app.shared.resources.diagnostics_crash_test_hint
import com.sumizuri.app.shared.resources.diagnostics_group_app
import com.sumizuri.app.shared.resources.diagnostics_group_tools
import com.sumizuri.app.shared.resources.diagnostics_library
import com.sumizuri.app.shared.resources.diagnostics_safe_next
import com.sumizuri.app.shared.resources.diagnostics_safe_next_hint
import com.sumizuri.app.shared.resources.diagnostics_sources
import com.sumizuri.app.shared.resources.settings_diagnostics
import com.sumizuri.app.shared.resources.settings_diagnostics_hint
import com.sumizuri.app.shared.resources.settings_logs
import com.sumizuri.app.shared.resources.settings_logs_hint
import com.sumizuri.app.shared.resources.settings_version
import com.sumizuri.app.ui.kit.card.ListChevron
import com.sumizuri.app.ui.kit.input.rememberCopyText
import com.sumizuri.app.ui.kit.setting.SettingIcon
import com.sumizuri.app.ui.kit.setting.SettingRow
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import com.sumizuri.app.ui.text.byteSizeText
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

// How many starts the test of safe mode closes after the one it closes at once, so the start after them opens safe mode.
private const val CrashTestStarts = 3

// The page of what a bug report needs: the version, how big the library is, how many sources are installed, a button that copies all of it, and a way to the log.
@Composable
fun DiagnosticsRoute(onBack: () -> Unit, onOpenLogs: () -> Unit) {
    val container = LocalAppContainer.current
    val copy = rememberCopyText()
    val use by produceState(StorageUse()) { value = container.storage.use() }
    val sources by produceState(0) {
        value = container.sources.installed
            .first()
            .size
    }
    val askSafe by StartGuard.askNext.collectAsState()
    val name = stringResource(Res.string.app_name)
    val version = stringResource(Res.string.settings_version, BuildInfo.Version)
    val library =
        stringResource(Res.string.diagnostics_library, use.titles, use.chapters, byteSizeText(use.databaseBytes))
    val installed = stringResource(Res.string.diagnostics_sources, sources)
    SettingsPageFrame(Res.string.settings_diagnostics, onBack, subtitle = Res.string.settings_diagnostics_hint) {
        SettingsSection(Res.string.diagnostics_group_app) {
            row { SettingRow(name, subtitle = version, leading = { SettingIcon(Icons.Outlined.Info) }) }
            row { SettingRow(library, subtitle = installed, leading = { SettingIcon(Icons.Outlined.Storage) }) }
        }
        SettingsSection(Res.string.diagnostics_group_tools) {
            row {
                SettingRow(
                    stringResource(Res.string.diagnostics_copy),
                    leading = { SettingIcon(Icons.Outlined.ContentCopy) },
                    subtitle = stringResource(Res.string.diagnostics_copy_hint),
                    onClick = { copy("$name\n$version\n$library\n$installed") },
                )
            }
            row {
                SettingRow(
                    stringResource(Res.string.settings_logs),
                    leading = { SettingIcon(Icons.AutoMirrored.Outlined.Article) },
                    subtitle = stringResource(Res.string.settings_logs_hint),
                    trailing = { ListChevron() },
                    onClick = onOpenLogs,
                )
            }
            row {
                SwitchSetting(
                    stringResource(Res.string.diagnostics_safe_next),
                    checked = askSafe,
                    onChange = { StartGuard.askNextStart(it) },
                    hint = stringResource(Res.string.diagnostics_safe_next_hint),
                    icon = Icons.Outlined.HealthAndSafety,
                )
            }
            // Only builds for testing can close the app on purpose, to try safe mode.
            if (AppBuild.isDebug) {
                row {
                    SettingRow(
                        stringResource(Res.string.diagnostics_crash_test),
                        leading = { SettingIcon(Icons.Outlined.BugReport) },
                        subtitle = stringResource(Res.string.diagnostics_crash_test_hint),
                        onClick = { StartGuard.crashTest(CrashTestStarts) },
                    )
                }
            }
        }
    }
}
