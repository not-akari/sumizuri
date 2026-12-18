package com.sumizuri.app.feature.reader

import com.sumizuri.app.data.model.controls.ReaderAction
import com.sumizuri.app.data.model.reader.ReaderMode
import com.sumizuri.app.data.model.reader.ReaderSettings
import com.sumizuri.app.feature.reader.controls.DockPanel
import com.sumizuri.app.feature.reader.translate.ReaderTranslator
import kotlin.math.roundToInt

// The slowest and the fastest the auto scroll goes, in dp each second.
private const val AutoMin = 20
private const val AutoMax = 600

// The text sizes, line heights and contrasts the keys stay between, the same as the sliders of the options.
private const val TextMin = 12
private const val TextMax = 40
private val LineRange = 1f..3f
private val ContrastRange = 0.5f..2f

// How much sepia a key turns on.
private const val SepiaOn = 0.5f

// What a key or a tap can reach in the reader beyond turning pages, made again each time the reader is drawn so it sees the page and the settings of now.
internal class ReaderCommands(
    val state: ReaderState,
    val actions: ReaderActions,
    val openSite: (String) -> Unit,
    val show: (DockPanel) -> Unit,
    // Shows or hides the controls, or turns them over when given null.
    val setControls: (Boolean?) -> Unit,
    val toggleAuto: () -> Unit,
    // The page in the whole run, the page in the chapter in view, how many pages that chapter has, and a jump to a page of it.
    val page: Int,
    val shownPage: Int,
    val total: Int,
    val jumpTo: (Int) -> Unit,
    val fullscreen: (() -> Unit)?,
    val translator: ReaderTranslator?,
) {
    private val settings: ReaderSettings get() = state.settings

    // Does an action with the value a key set for it, and says whether it did.
    fun run(action: ReaderAction, value: Float?): Boolean {
        // The value of the key, or the usual one of the action when the key set none.
        val amount = value ?: action.value?.usual ?: 1f
        when (action) {
            ReaderAction.NextPage, ReaderAction.PreviousPage, ReaderAction.PageRight, ReaderAction.PageLeft,
            ReaderAction.ScrollDown, ReaderAction.ScrollUp,
            -> return false

            ReaderAction.FirstPage -> jumpTo(0)

            ReaderAction.LastPage -> jumpTo((total - 1).coerceAtLeast(0))

            ReaderAction.PagesOn -> jumpTo((shownPage + amount.roundToInt()).coerceAtMost(total - 1))

            ReaderAction.PagesBack -> jumpTo((shownPage - amount.roundToInt()).coerceAtLeast(0))

            ReaderAction.ToggleControls -> setControls(null)

            ReaderAction.ShowControls -> setControls(true)

            ReaderAction.HideControls -> setControls(false)

            ReaderAction.NextChapter -> actions.onOpenChapter(state.nextId ?: return false)

            ReaderAction.PreviousChapter -> actions.onOpenChapter(state.previousId ?: return false)

            ReaderAction.ToggleBookmark -> actions.onBookmark()

            ReaderAction.OpenComments -> actions.onComments(state.comments ?: return false)

            ReaderAction.OpenSettings -> show(DockPanel.Settings)

            ReaderAction.OpenChapters -> show(DockPanel.Chapters)

            ReaderAction.OpenInBrowser -> openSite(state.webUrl ?: return false)

            // Words have no picture to save, and a long press on them is for looking a word up.
            ReaderAction.PageMenu -> if (state.isText) return false else show(DockPanel.Page)

            ReaderAction.SetCover -> return setCover()

            ReaderAction.Translate -> translator?.toggle() ?: return false

            ReaderAction.Close -> actions.onBack()

            ReaderAction.ToggleAutoScroll -> toggleAuto()

            ReaderAction.AutoScrollFaster -> autoSpeed(settings.autoSpeed + amount.roundToInt())

            ReaderAction.AutoScrollSlower -> autoSpeed(settings.autoSpeed - amount.roundToInt())

            ReaderAction.SetAutoSpeed -> autoSpeed(amount.roundToInt())

            else -> return look(action, amount) || layout(action) || screen(action)
        }
        return true
    }

    // The light and the colors of the pages.
    private fun look(action: ReaderAction, amount: Float): Boolean {
        val share = amount / 100f
        when (action) {
            ReaderAction.Brighter -> change { copy(dim = (dim - share).coerceIn(0f, 1f)) }

            ReaderAction.Darker -> change { copy(dim = (dim + share).coerceIn(0f, 1f)) }

            ReaderAction.Warmer -> change { copy(warmth = (warmth + share).coerceIn(0f, 1f)) }

            ReaderAction.Cooler -> change { copy(warmth = (warmth - share).coerceIn(0f, 1f)) }

            ReaderAction.Grayscale -> change { copy(grayscale = !grayscale) }

            ReaderAction.InvertColors -> change { copy(invertColors = !invertColors) }

            ReaderAction.Sepia -> change { copy(sepia = if (sepia > 0f) 0f else SepiaOn) }

            ReaderAction.MoreContrast -> change { copy(contrast = (contrast + amount).coerceIn(ContrastRange)) }

            ReaderAction.LessContrast -> change { copy(contrast = (contrast - amount).coerceIn(ContrastRange)) }

            ReaderAction.NextBackground -> change { copy(background = next(background)) }

            ReaderAction.Bedtime -> change { copy(bedtime = !bedtime) }

            ReaderAction.ResetLook -> change {
                copy(dim = 0f, warmth = 0f, grayscale = false, invertColors = false, sepia = 0f, contrast = 1f)
            }

            else -> return text(action, amount)
        }
        return true
    }

    // The size and the spacing of the words of a novel.
    private fun text(action: ReaderAction, amount: Float): Boolean {
        val size = amount.roundToInt()
        when (action) {
            ReaderAction.TextBigger -> change { copy(fontSize = (fontSize + size).coerceIn(TextMin, TextMax)) }
            ReaderAction.TextSmaller -> change { copy(fontSize = (fontSize - size).coerceIn(TextMin, TextMax)) }
            ReaderAction.MoreLineSpace -> change { copy(lineHeight = (lineHeight + amount).coerceIn(LineRange)) }
            ReaderAction.LessLineSpace -> change { copy(lineHeight = (lineHeight - amount).coerceIn(LineRange)) }
            ReaderAction.NextFont -> change { copy(font = next(font)) }
            ReaderAction.NextAlign -> change { copy(textAlign = next(textAlign)) }
            else -> return false
        }
        return true
    }

    // How the pages are laid out and turned.
    private fun layout(action: ReaderAction): Boolean {
        when (action) {
            ReaderAction.NextMode -> actions.onMode(next(state.mode))
            ReaderAction.ModeRightToLeft -> actions.onMode(ReaderMode.RightToLeft)
            ReaderAction.ModeLeftToRight -> actions.onMode(ReaderMode.LeftToRight)
            ReaderAction.ModeVertical -> actions.onMode(ReaderMode.Vertical)
            ReaderAction.ModeContinuous -> actions.onMode(ReaderMode.Continuous)
            ReaderAction.DualPages -> change { copy(dual = next(dual)) }
            ReaderAction.NextScale -> change { copy(scale = next(scale)) }
            ReaderAction.NextWidth -> change { copy(width = next(width)) }
            ReaderAction.NextGap -> change { copy(gap = next(gap)) }
            ReaderAction.CropBorders -> change { copy(cropBorders = !cropBorders) }
            ReaderAction.PanelZoom -> change { copy(panelZoom = !panelZoom) }
            ReaderAction.AnimatePages -> change { copy(animatePages = !animatePages) }
            ReaderAction.InvertTaps -> change { copy(invertTaps = !invertTaps) }
            else -> return false
        }
        return true
    }

    // The window and the screen around the reader.
    private fun screen(action: ReaderAction): Boolean {
        when (action) {
            ReaderAction.Fullscreen -> fullscreen?.invoke() ?: return false
            ReaderAction.KeepScreenOn -> change { copy(keepScreenOn = !keepScreenOn) }
            ReaderAction.SystemBars -> change { copy(hideSystemBars = !hideSystemBars) }
            ReaderAction.PageNumber -> change { copy(pageNumber = !pageNumber) }
            ReaderAction.Incognito -> change { copy(incognito = !incognito) }
            ReaderAction.NextOrientation -> change { copy(orientation = next(orientation)) }
            else -> return false
        }
        return true
    }

    // A picture page that is not shuffled becomes the cover of the title.
    private fun setCover(): Boolean {
        val held = state.pages.getOrNull(page) ?: return false
        val address = held.imageUrl ?: return false
        if (held.descramble != null) return false
        actions.onSetCover(address)
        return true
    }

    private fun autoSpeed(to: Int) = change { copy(autoSpeed = to.coerceIn(AutoMin, AutoMax)) }

    private fun change(edit: ReaderSettings.() -> ReaderSettings) = actions.onSettings(settings.edit())
}

// The choice after this one, going back to the first after the last.
private inline fun <reified T : Enum<T>> next(now: T): T = enumValues<T>().let { it[(now.ordinal + 1) % it.size] }
