package com.sumizuri.app.feature.settings.reading

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumizuri.app.core.DeviceFeatures
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.model.reader.ReaderBackground
import com.sumizuri.app.data.model.reader.ReaderControls
import com.sumizuri.app.data.model.reader.ReaderDual
import com.sumizuri.app.data.model.reader.ReaderFont
import com.sumizuri.app.data.model.reader.ReaderGap
import com.sumizuri.app.data.model.reader.ReaderLookup
import com.sumizuri.app.data.model.reader.ReaderMode
import com.sumizuri.app.data.model.reader.ReaderOrientation
import com.sumizuri.app.data.model.reader.ReaderProgressBar
import com.sumizuri.app.data.model.reader.ReaderQuality
import com.sumizuri.app.data.model.reader.ReaderScale
import com.sumizuri.app.data.model.reader.ReaderSettings
import com.sumizuri.app.data.model.reader.ReaderTextAlign
import com.sumizuri.app.data.model.reader.ReaderWide
import com.sumizuri.app.data.model.reader.ReaderZoomStart
import com.sumizuri.app.feature.reader.controls.PageTurnSetting
import com.sumizuri.app.feature.reader.controls.stripWidth
import com.sumizuri.app.feature.settings.GlobalReaderViewModel
import com.sumizuri.app.feature.settings.JumpSection
import com.sumizuri.app.feature.settings.SettingsPageFrame
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.manga_group_appearance
import com.sumizuri.app.shared.resources.manga_group_mode
import com.sumizuri.app.shared.resources.manga_group_pages
import com.sumizuri.app.shared.resources.novel_group_spacing
import com.sumizuri.app.shared.resources.novel_group_text
import com.sumizuri.app.shared.resources.reader_auto_speed
import com.sumizuri.app.shared.resources.reader_background
import com.sumizuri.app.shared.resources.reader_brightness
import com.sumizuri.app.shared.resources.reader_control_shade
import com.sumizuri.app.shared.resources.reader_controls
import com.sumizuri.app.shared.resources.reader_crop_borders
import com.sumizuri.app.shared.resources.reader_crop_borders_hint
import com.sumizuri.app.shared.resources.reader_default_mode
import com.sumizuri.app.shared.resources.reader_dual
import com.sumizuri.app.shared.resources.reader_dual_wide
import com.sumizuri.app.shared.resources.reader_dual_wide_hint
import com.sumizuri.app.shared.resources.reader_font
import com.sumizuri.app.shared.resources.reader_gap
import com.sumizuri.app.shared.resources.reader_grayscale
import com.sumizuri.app.shared.resources.reader_hide_bars
import com.sumizuri.app.shared.resources.reader_inline_next
import com.sumizuri.app.shared.resources.reader_invert_colors
import com.sumizuri.app.shared.resources.reader_invert_taps
import com.sumizuri.app.shared.resources.reader_keep_on
import com.sumizuri.app.shared.resources.reader_line_height
import com.sumizuri.app.shared.resources.reader_lookup
import com.sumizuri.app.shared.resources.reader_orientation
import com.sumizuri.app.shared.resources.reader_page_number
import com.sumizuri.app.shared.resources.reader_panel_zoom
import com.sumizuri.app.shared.resources.reader_panel_zoom_hint
import com.sumizuri.app.shared.resources.reader_paragraph_gap
import com.sumizuri.app.shared.resources.reader_part_general
import com.sumizuri.app.shared.resources.reader_part_manga
import com.sumizuri.app.shared.resources.reader_part_novel
import com.sumizuri.app.shared.resources.reader_progress_bar
import com.sumizuri.app.shared.resources.reader_quality
import com.sumizuri.app.shared.resources.reader_scale
import com.sumizuri.app.shared.resources.reader_text_align
import com.sumizuri.app.shared.resources.reader_text_size
import com.sumizuri.app.shared.resources.reader_warmth
import com.sumizuri.app.shared.resources.reader_wide
import com.sumizuri.app.shared.resources.reader_wpm
import com.sumizuri.app.shared.resources.reader_zoom_start
import com.sumizuri.app.shared.resources.reading_group_screen
import com.sumizuri.app.shared.resources.reading_group_scroll
import com.sumizuri.app.shared.resources.reading_group_speed
import com.sumizuri.app.shared.resources.reading_group_turning
import com.sumizuri.app.shared.resources.settings_reading
import com.sumizuri.app.shared.resources.settings_reading_hint
import com.sumizuri.app.ui.kit.setting.ChoiceSetting
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.setting.SliderSetting
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import com.sumizuri.app.ui.text.percentText
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// The parts of the page of the reader, one under the other with pills that jump to each.
private enum class ReaderPart(val label: StringResource) {
    General(Res.string.reader_part_general),
    Manga(Res.string.reader_part_manga),
    Novel(Res.string.reader_part_novel),
}

// The one page for every reader, in three parts: what every reader shares, how the pictures of a manga are shown, and how the text of a novel is set, one under the other with pills that jump to each. What a title sets for itself in the reader wins over these.
@Composable
fun ReadingRoute(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val model = viewModel { GlobalReaderViewModel(container.reading) }
    val settings by model.settings.collectAsStateWithLifecycle()
    SettingsPageFrame(
        Res.string.settings_reading,
        onBack,
        subtitle = Res.string.settings_reading_hint,
        onReset = { model.update { ReaderSettings() } },
        jumps = ReaderPart.entries.map { stringResource(it.label) },
    ) {
        JumpSection(stringResource(ReaderPart.General.label)) { GeneralPart(settings, model) }
        JumpSection(stringResource(ReaderPart.Manga.label)) { MangaPart(settings, model) }
        JumpSection(stringResource(ReaderPart.Novel.label)) { NovelPart(settings, model) }
    }
}

@Composable
private fun GeneralPart(settings: ReaderSettings, model: GlobalReaderViewModel) {
    SettingsSection(Res.string.manga_group_mode) {
        padded {
            ChoiceSetting(Res.string.reader_default_mode, ReaderMode.entries, settings.mode, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(mode = value) } }
        }
    }
    // How a page turns and what moves on to the next one.
    SettingsSection(Res.string.reading_group_turning) {
        padded {
            PageTurnSetting(settings) { next ->
                model.update {
                    it.copy(animatePages = next.animatePages, pageTurn = next.pageTurn)
                }
            }
        }
        padded {
            SwitchSetting(
                Res.string.reader_invert_taps,
                settings.invertTaps,
                { on -> model.update { it.copy(invertTaps = on) } },
            )
        }
        padded {
            SwitchSetting(
                Res.string.reader_inline_next,
                settings.inlineNext,
                { on -> model.update { it.copy(inlineNext = on) } },
            )
        }
        padded {
            SliderSetting(Res.string.reader_auto_speed, settings.autoSpeed.toFloat(), 20f..600f, {
                it.roundToInt().toString()
            }) { value -> model.update { it.copy(autoSpeed = value.roundToInt()) } }
        }
    }
    SettingsSection(Res.string.reading_group_scroll) {
        padded {
            ChoiceSetting(Res.string.reader_controls, ReaderControls.entries, settings.controls, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(controls = value) } }
        }
        padded {
            ChoiceSetting(Res.string.reader_progress_bar, ReaderProgressBar.entries, settings.progressBar, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(progressBar = value) } }
        }
        padded {
            SwitchSetting(
                Res.string.reader_page_number,
                settings.pageNumber,
                { on -> model.update { it.copy(pageNumber = on) } },
            )
        }
        padded {
            SliderSetting(Res.string.reader_control_shade, settings.controlShade, 0f..1f, {
                percentText(it)
            }) { value ->
                model.update { it.copy(controlShade = value) }
            }
        }
    }
    // The screen around the pages. The settings a device cannot do are left out on it.
    SettingsSection(Res.string.reading_group_screen) {
        if (DeviceFeatures.keepAwake) {
            padded {
                SwitchSetting(
                    Res.string.reader_keep_on,
                    settings.keepScreenOn,
                    { on -> model.update { it.copy(keepScreenOn = on) } },
                )
            }
        }
        if (DeviceFeatures.systemBars) {
            padded {
                SwitchSetting(Res.string.reader_hide_bars, settings.hideSystemBars, { on ->
                    model.update { it.copy(hideSystemBars = on) }
                })
            }
        }
        if (DeviceFeatures.screenTurn) {
            padded {
                ChoiceSetting(Res.string.reader_orientation, ReaderOrientation.entries, settings.orientation, {
                    stringResource(it.label)
                }) { value -> model.update { it.copy(orientation = value) } }
            }
        }
        // Manga and novels share one background.
        padded {
            ChoiceSetting(Res.string.reader_background, ReaderBackground.entries, settings.background, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(background = value) } }
        }
        // Brightness is the opposite of how much the screen is dimmed, as the slider in the reader shows it.
        padded {
            SliderSetting(Res.string.reader_brightness, 1f - settings.dim, 0f..1f, {
                percentText(it)
            }) { value -> model.update { it.copy(dim = 1f - value) } }
        }
        padded {
            SliderSetting(Res.string.reader_warmth, settings.warmth, 0f..1f, {
                percentText(it)
            }) { value -> model.update { it.copy(warmth = value) } }
        }
    }
    BedtimeSection(settings, model)
}

@Composable
private fun MangaPart(settings: ReaderSettings, model: GlobalReaderViewModel) {
    // How the pages are sized and laid out.
    SettingsSection(Res.string.manga_group_pages) {
        padded {
            ChoiceSetting(Res.string.reader_scale, ReaderScale.entries, settings.scale, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(scale = value) } }
        }
        padded {
            ChoiceSetting(Res.string.reader_wide, ReaderWide.entries, settings.wide, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(wide = value) } }
        }
        padded {
            ChoiceSetting(Res.string.reader_dual, ReaderDual.entries, settings.dual, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(dual = value) } }
        }
        // Only dual page pairs pages, so the choice shows with it.
        if (settings.dual != ReaderDual.Off) {
            padded {
                SwitchSetting(Res.string.reader_dual_wide, settings.dualWideAlone, { value ->
                    model.update { it.copy(dualWideAlone = value) }
                }, Res.string.reader_dual_wide_hint)
            }
        }
        padded {
            ChoiceSetting(Res.string.reader_gap, ReaderGap.entries, settings.gap, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(gap = value) } }
        }
        stripWidth(settings) { changed -> model.update { changed } }
        padded {
            ChoiceSetting(Res.string.reader_zoom_start, ReaderZoomStart.entries, settings.zoomStart, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(zoomStart = value) } }
        }
        padded {
            SwitchSetting(Res.string.reader_panel_zoom, settings.panelZoom, { on ->
                model.update { it.copy(panelZoom = on) }
            }, Res.string.reader_panel_zoom_hint)
        }
    }
    // How the pictures themselves look.
    SettingsSection(Res.string.manga_group_appearance) {
        padded {
            ChoiceSetting(Res.string.reader_quality, ReaderQuality.entries, settings.quality, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(quality = value) } }
        }
        padded {
            SwitchSetting(Res.string.reader_crop_borders, settings.cropBorders, { on ->
                model.update { it.copy(cropBorders = on) }
            }, Res.string.reader_crop_borders_hint)
        }
        padded {
            SwitchSetting(
                Res.string.reader_grayscale,
                settings.grayscale,
                { on -> model.update { it.copy(grayscale = on) } },
            )
        }
        padded {
            SwitchSetting(Res.string.reader_invert_colors, settings.invertColors, { on ->
                model.update { it.copy(invertColors = on) }
            })
        }
        padded { PageColorFilters(settings, model) }
    }
}

@Composable
private fun NovelPart(settings: ReaderSettings, model: GlobalReaderViewModel) {
    SettingsSection(Res.string.novel_group_text) {
        padded {
            ChoiceSetting(Res.string.reader_font, ReaderFont.entries, settings.font, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(font = value) } }
        }
        padded {
            SliderSetting(Res.string.reader_text_size, settings.fontSize.toFloat(), 12f..40f, {
                it.roundToInt().toString()
            }) { value -> model.update { it.copy(fontSize = value.roundToInt()) } }
        }
        padded {
            ChoiceSetting(Res.string.reader_text_align, ReaderTextAlign.entries, settings.textAlign, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(textAlign = value) } }
        }
        padded {
            ChoiceSetting(Res.string.reader_lookup, ReaderLookup.entries, settings.lookup, {
                stringResource(it.label)
            }) { value -> model.update { it.copy(lookup = value) } }
        }
    }
    SettingsSection(Res.string.novel_group_spacing) {
        padded {
            SliderSetting(Res.string.reader_line_height, settings.lineHeight, 1f..3f, {
                ((it * 10).roundToInt() / 10f).toString()
            }) { value -> model.update { it.copy(lineHeight = value) } }
        }
        padded {
            SliderSetting(Res.string.reader_paragraph_gap, settings.paragraphGap.toFloat(), 0f..40f, {
                it.roundToInt().toString()
            }) { value -> model.update { it.copy(paragraphGap = value.roundToInt()) } }
        }
    }
    SettingsSection(Res.string.reading_group_speed) {
        padded {
            SliderSetting(Res.string.reader_wpm, settings.readingWpm.toFloat(), 80f..600f, {
                it.roundToInt().toString()
            }) { value -> model.update { it.copy(readingWpm = value.roundToInt()) } }
        }
    }
}
