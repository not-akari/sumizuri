package com.sumizuri.app.data.model.controls

import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.reader_action_animate
import com.sumizuri.app.shared.resources.reader_action_auto_faster
import com.sumizuri.app.shared.resources.reader_action_auto_slower
import com.sumizuri.app.shared.resources.reader_action_auto_speed
import com.sumizuri.app.shared.resources.reader_action_bedtime
import com.sumizuri.app.shared.resources.reader_action_bookmark
import com.sumizuri.app.shared.resources.reader_action_brighter
import com.sumizuri.app.shared.resources.reader_action_chapters
import com.sumizuri.app.shared.resources.reader_action_close
import com.sumizuri.app.shared.resources.reader_action_comments
import com.sumizuri.app.shared.resources.reader_action_controls
import com.sumizuri.app.shared.resources.reader_action_cooler
import com.sumizuri.app.shared.resources.reader_action_crop
import com.sumizuri.app.shared.resources.reader_action_darker
import com.sumizuri.app.shared.resources.reader_action_dual
import com.sumizuri.app.shared.resources.reader_action_first_page
import com.sumizuri.app.shared.resources.reader_action_fullscreen
import com.sumizuri.app.shared.resources.reader_action_grayscale
import com.sumizuri.app.shared.resources.reader_action_hide_controls
import com.sumizuri.app.shared.resources.reader_action_incognito
import com.sumizuri.app.shared.resources.reader_action_invert
import com.sumizuri.app.shared.resources.reader_action_invert_taps
import com.sumizuri.app.shared.resources.reader_action_keep_on
import com.sumizuri.app.shared.resources.reader_action_last_page
import com.sumizuri.app.shared.resources.reader_action_less_contrast
import com.sumizuri.app.shared.resources.reader_action_less_line_space
import com.sumizuri.app.shared.resources.reader_action_mode_continuous
import com.sumizuri.app.shared.resources.reader_action_mode_ltr
import com.sumizuri.app.shared.resources.reader_action_mode_rtl
import com.sumizuri.app.shared.resources.reader_action_mode_vertical
import com.sumizuri.app.shared.resources.reader_action_more_contrast
import com.sumizuri.app.shared.resources.reader_action_more_line_space
import com.sumizuri.app.shared.resources.reader_action_next_align
import com.sumizuri.app.shared.resources.reader_action_next_background
import com.sumizuri.app.shared.resources.reader_action_next_chapter
import com.sumizuri.app.shared.resources.reader_action_next_font
import com.sumizuri.app.shared.resources.reader_action_next_gap
import com.sumizuri.app.shared.resources.reader_action_next_mode
import com.sumizuri.app.shared.resources.reader_action_next_orientation
import com.sumizuri.app.shared.resources.reader_action_next_page
import com.sumizuri.app.shared.resources.reader_action_next_scale
import com.sumizuri.app.shared.resources.reader_action_next_width
import com.sumizuri.app.shared.resources.reader_action_options
import com.sumizuri.app.shared.resources.reader_action_page_left
import com.sumizuri.app.shared.resources.reader_action_page_menu
import com.sumizuri.app.shared.resources.reader_action_page_number
import com.sumizuri.app.shared.resources.reader_action_page_right
import com.sumizuri.app.shared.resources.reader_action_pages_back
import com.sumizuri.app.shared.resources.reader_action_pages_on
import com.sumizuri.app.shared.resources.reader_action_panel_zoom
import com.sumizuri.app.shared.resources.reader_action_previous_chapter
import com.sumizuri.app.shared.resources.reader_action_previous_page
import com.sumizuri.app.shared.resources.reader_action_reset_look
import com.sumizuri.app.shared.resources.reader_action_scroll_down
import com.sumizuri.app.shared.resources.reader_action_scroll_up
import com.sumizuri.app.shared.resources.reader_action_sepia
import com.sumizuri.app.shared.resources.reader_action_set_cover
import com.sumizuri.app.shared.resources.reader_action_show_controls
import com.sumizuri.app.shared.resources.reader_action_system_bars
import com.sumizuri.app.shared.resources.reader_action_text_bigger
import com.sumizuri.app.shared.resources.reader_action_text_smaller
import com.sumizuri.app.shared.resources.reader_action_toggle_auto
import com.sumizuri.app.shared.resources.reader_action_translate
import com.sumizuri.app.shared.resources.reader_action_warmer
import com.sumizuri.app.shared.resources.reader_action_web
import org.jetbrains.compose.resources.StringResource

// Everything the reader can be told to do from a key or a tap: its words, the group it is listed under, how its value is set, and whether a tap zone may hold it. The page left and page right turn the way the book reads, and the next and previous page turn forward and back.
enum class ReaderAction(
    val label: StringResource,
    val group: BindGroup,
    val value: ValueSpec? = null,
    val tap: Boolean = false,
) {
    NextPage(Res.string.reader_action_next_page, BindGroup.Pages, tap = true),
    PreviousPage(Res.string.reader_action_previous_page, BindGroup.Pages, tap = true),
    PageRight(Res.string.reader_action_page_right, BindGroup.Pages, tap = true),
    PageLeft(Res.string.reader_action_page_left, BindGroup.Pages, tap = true),
    ScrollDown(Res.string.reader_action_scroll_down, BindGroup.Pages, BindValues.ScrollShare, tap = true),
    ScrollUp(Res.string.reader_action_scroll_up, BindGroup.Pages, BindValues.ScrollShare, tap = true),
    ToggleControls(Res.string.reader_action_controls, BindGroup.Menus, tap = true),
    NextChapter(Res.string.reader_action_next_chapter, BindGroup.Chapters, tap = true),
    PreviousChapter(Res.string.reader_action_previous_chapter, BindGroup.Chapters, tap = true),
    OpenSettings(Res.string.reader_action_options, BindGroup.Menus, tap = true),
    OpenChapters(Res.string.reader_action_chapters, BindGroup.Menus, tap = true),
    OpenInBrowser(Res.string.reader_action_web, BindGroup.Menus, tap = true),
    ToggleBookmark(Res.string.reader_action_bookmark, BindGroup.Chapters, tap = true),
    PageMenu(Res.string.reader_action_page_menu, BindGroup.Menus, tap = true),
    ToggleAutoScroll(Res.string.reader_action_toggle_auto, BindGroup.Auto, tap = true),
    AutoScrollFaster(Res.string.reader_action_auto_faster, BindGroup.Auto, BindValues.AutoStep, tap = true),
    AutoScrollSlower(Res.string.reader_action_auto_slower, BindGroup.Auto, BindValues.AutoStep, tap = true),
    Close(Res.string.reader_action_close, BindGroup.Menus, tap = true),
    FirstPage(Res.string.reader_action_first_page, BindGroup.Pages, tap = true),
    LastPage(Res.string.reader_action_last_page, BindGroup.Pages, tap = true),
    PagesOn(Res.string.reader_action_pages_on, BindGroup.Pages, BindValues.Pages),
    PagesBack(Res.string.reader_action_pages_back, BindGroup.Pages, BindValues.Pages),
    OpenComments(Res.string.reader_action_comments, BindGroup.Chapters, tap = true),
    ShowControls(Res.string.reader_action_show_controls, BindGroup.Menus),
    HideControls(Res.string.reader_action_hide_controls, BindGroup.Menus),
    SetCover(Res.string.reader_action_set_cover, BindGroup.Menus),
    Translate(Res.string.reader_action_translate, BindGroup.Menus, tap = true),
    SetAutoSpeed(Res.string.reader_action_auto_speed, BindGroup.Auto, BindValues.AutoSet),
    Brighter(Res.string.reader_action_brighter, BindGroup.Look, BindValues.LightStep),
    Darker(Res.string.reader_action_darker, BindGroup.Look, BindValues.LightStep),
    Warmer(Res.string.reader_action_warmer, BindGroup.Look, BindValues.LightStep),
    Cooler(Res.string.reader_action_cooler, BindGroup.Look, BindValues.LightStep),
    Grayscale(Res.string.reader_action_grayscale, BindGroup.Look),
    InvertColors(Res.string.reader_action_invert, BindGroup.Look),
    Sepia(Res.string.reader_action_sepia, BindGroup.Look),
    MoreContrast(Res.string.reader_action_more_contrast, BindGroup.Look, BindValues.ContrastStep),
    LessContrast(Res.string.reader_action_less_contrast, BindGroup.Look, BindValues.ContrastStep),
    NextBackground(Res.string.reader_action_next_background, BindGroup.Look),
    Bedtime(Res.string.reader_action_bedtime, BindGroup.Look),
    ResetLook(Res.string.reader_action_reset_look, BindGroup.Look),
    NextMode(Res.string.reader_action_next_mode, BindGroup.Layout, tap = true),
    ModeRightToLeft(Res.string.reader_action_mode_rtl, BindGroup.Layout),
    ModeLeftToRight(Res.string.reader_action_mode_ltr, BindGroup.Layout),
    ModeVertical(Res.string.reader_action_mode_vertical, BindGroup.Layout),
    ModeContinuous(Res.string.reader_action_mode_continuous, BindGroup.Layout),
    DualPages(Res.string.reader_action_dual, BindGroup.Layout),
    NextScale(Res.string.reader_action_next_scale, BindGroup.Layout),
    NextWidth(Res.string.reader_action_next_width, BindGroup.Layout),
    NextGap(Res.string.reader_action_next_gap, BindGroup.Layout),
    CropBorders(Res.string.reader_action_crop, BindGroup.Layout),
    PanelZoom(Res.string.reader_action_panel_zoom, BindGroup.Layout),
    AnimatePages(Res.string.reader_action_animate, BindGroup.Layout),
    InvertTaps(Res.string.reader_action_invert_taps, BindGroup.Layout),
    TextBigger(Res.string.reader_action_text_bigger, BindGroup.Text, BindValues.TextStep),
    TextSmaller(Res.string.reader_action_text_smaller, BindGroup.Text, BindValues.TextStep),
    MoreLineSpace(Res.string.reader_action_more_line_space, BindGroup.Text, BindValues.LineStep),
    LessLineSpace(Res.string.reader_action_less_line_space, BindGroup.Text, BindValues.LineStep),
    NextFont(Res.string.reader_action_next_font, BindGroup.Text),
    NextAlign(Res.string.reader_action_next_align, BindGroup.Text),
    Fullscreen(Res.string.reader_action_fullscreen, BindGroup.Screen, tap = true),
    KeepScreenOn(Res.string.reader_action_keep_on, BindGroup.Screen),
    SystemBars(Res.string.reader_action_system_bars, BindGroup.Screen),
    PageNumber(Res.string.reader_action_page_number, BindGroup.Screen),
    Incognito(Res.string.reader_action_incognito, BindGroup.Screen),
    NextOrientation(Res.string.reader_action_next_orientation, BindGroup.Screen),
}

// How far the long scroll moves for a key or a tap. The arrow keys move by dp, and the page key and the tap move by a share of the height of the screen.
data class ScrollSteps(val arrowDp: Float = 100f, val pageFraction: Float = 0.85f, val tapFraction: Float = 0.6f) {
    companion object {
        val ArrowRange = 20f..600f
        val FractionRange = 0.1f..1f
    }
}
