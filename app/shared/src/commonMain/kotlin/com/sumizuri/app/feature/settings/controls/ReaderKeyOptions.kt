package com.sumizuri.app.feature.settings.controls

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.sumizuri.app.core.DeviceFeatures
import com.sumizuri.app.data.model.controls.ReaderControls
import com.sumizuri.app.data.model.controls.ScrollSteps
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.long_tap_menu
import com.sumizuri.app.shared.resources.long_tap_menu_hint
import com.sumizuri.app.shared.resources.scroll_arrow
import com.sumizuri.app.shared.resources.scroll_page
import com.sumizuri.app.shared.resources.scroll_steps_title
import com.sumizuri.app.shared.resources.scroll_tap
import com.sumizuri.app.shared.resources.volume_keys
import com.sumizuri.app.shared.resources.volume_keys_hint
import com.sumizuri.app.shared.resources.volume_keys_invert
import com.sumizuri.app.shared.resources.volume_keys_invert_hint
import com.sumizuri.app.shared.resources.volume_keys_title
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.setting.SliderSetting
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import kotlin.math.roundToInt

// The settings of the reader that sit with its keys: the volume keys of a phone, the long tap on a page, and how far the long scroll moves for a key or a tap.
@Composable
internal fun ReaderKeyOptions(reader: ReaderControls, onReader: ((ReaderControls) -> ReaderControls) -> Unit) {
    // Only a phone with volume keys gets them.
    if (DeviceFeatures.volumeKeys) {
        SettingsSection(Res.string.volume_keys_title) {
            padded {
                SwitchSetting(Res.string.volume_keys, reader.volumeKeys, { on ->
                    onReader {
                        it.withVolumeKeys(on)
                    }
                }, Res.string.volume_keys_hint)
            }
            padded {
                SwitchSetting(Res.string.volume_keys_invert, reader.volumeInverted, { on ->
                    onReader {
                        it.withVolumeInverted(on)
                    }
                }, Res.string.volume_keys_invert_hint, enabled = reader.volumeKeys)
            }
        }
    }
    SettingsSection {
        padded {
            SwitchSetting(Res.string.long_tap_menu, reader.longTapMenu, { on ->
                onReader {
                    it.withLongTapMenu(on)
                }
            }, Res.string.long_tap_menu_hint)
        }
    }
    val steps = reader.scroll
    SettingsSection(Res.string.scroll_steps_title) {
        padded {
            SliderSetting(Res.string.scroll_arrow, steps.arrowDp, ScrollSteps.ArrowRange, {
                "${it.roundToInt()} dp"
            }) { value -> onReader { it.withScroll(it.scroll.copy(arrowDp = value)) } }
        }
        padded {
            SliderSetting(Res.string.scroll_page, steps.pageFraction, ScrollSteps.FractionRange, {
                "${(it * 100).roundToInt()} %"
            }) { value -> onReader { it.withScroll(it.scroll.copy(pageFraction = value)) } }
        }
        padded {
            SliderSetting(Res.string.scroll_tap, steps.tapFraction, ScrollSteps.FractionRange, {
                "${(it * 100).roundToInt()} %"
            }) { value -> onReader { it.withScroll(it.scroll.copy(tapFraction = value)) } }
        }
    }
}
