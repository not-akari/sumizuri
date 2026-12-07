package com.sumizuri.app.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.sumizuri.app.R
import com.sumizuri.app.data.widget.WidgetArt
import com.sumizuri.app.data.widget.WidgetColors
import com.sumizuri.app.data.widget.WidgetLook
import com.sumizuri.app.data.widget.WidgetTitle
import com.sumizuri.app.ui.theme.spec.ShapeSpec
import com.sumizuri.app.ui.theme.spec.ShapeStyle
import androidx.glance.unit.ColorProvider as OneColor

// The look of the app as a widget draws it: the colors for the light and the dark mode of the system, and the corners of the theme.
internal class WidgetTheme(val look: WidgetLook) {
    private val day = look.colors(look.isDark(false))
    private val night = look.colors(look.isDark(true))

    val text = both { it.text }
    val muted = both { it.muted }
    val accent = both { it.accent }
    val onAccent = both { it.onAccent }
    val card = both { it.card }
    val cover: ShapeSpec = look.spec.shapes.cover

    // The fonts of the theme where the home screen has the same kind, and the font of the device for the rest.
    val font: FontFamily? = familyOf(look.spec.options.typography.bodyFont)
    val heading: FontFamily? = familyOf(look.spec.options.typography.displayFont)

    // The corners of the widget itself, a little larger than those of a card, and never so round that they cut into what it shows.
    val page: ShapeSpec = look.spec.shapes.card.let { card ->
        val large = if (card.style == ShapeStyle.Pill) MostPageCorner else minOf(card.large * 1.25f, MostPageCorner)
        val style = if (card.style == ShapeStyle.Pill) ShapeStyle.Uniform else card.style
        ShapeSpec(style, large, minOf(card.small * 1.25f, large))
    }

    fun colors(dark: Boolean): WidgetColors = if (dark) night else day

    private fun both(pick: (WidgetColors) -> Int) = ColorProvider(day = Color(pick(day)), night = Color(pick(night)))
}

private const val MostPageCorner = 28f

private fun familyOf(name: String): FontFamily? = when (name) {
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    else -> null
}

// Two pictures, one for each mode of the system, which Android 12 and later swap by themselves.
@Composable
internal fun DayNightImage(day: Bitmap, night: Bitmap, modifier: GlanceModifier) {
    val context = LocalContext.current
    val views = RemoteViews(context.packageName, R.layout.widget_image)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        views.setIcon(R.id.widget_image, "setImageIcon", Icon.createWithBitmap(day), Icon.createWithBitmap(night))
    } else {
        views.setImageViewBitmap(R.id.widget_image, if (context.systemDark()) night else day)
    }
    AndroidRemoteViews(views, modifier)
}

private fun Context.systemDark(): Boolean =
    resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

// The page of a widget: the background of the theme standing still, with the content over it.
@Composable
internal fun WidgetPage(
    theme: WidgetTheme,
    modifier: GlanceModifier = GlanceModifier,
    content: @Composable () -> Unit,
) {
    val size = LocalSize.current
    // The picture is soft, so it is drawn small and stays light to send to the home screen.
    val pictures = remember(theme, size) {
        listOf(false, true).map { dark ->
            WidgetArt
                .backdrop(
                    theme.look,
                    theme.look.isDark(dark),
                    size.width.value,
                    size.height.value,
                    BackdropDensity,
                    theme.page,
                ).asAndroidBitmap()
        }
    }
    Box(GlanceModifier.fillMaxSize().appWidgetBackground()) {
        DayNightImage(pictures[0], pictures[1], GlanceModifier.fillMaxSize())
        Box(modifier.fillMaxSize()) { content() }
    }
}

private const val BackdropDensity = 0.75f

// The cover of a title cut to the corners of the theme, or a plain card in its place while it has none. The size is 2 by 3.
@Composable
internal fun WidgetCover(item: WidgetTitle, theme: WidgetTheme, width: Dp, height: Dp) {
    val modifier = GlanceModifier.width(width).height(height)
    val cover = item.cover
    if (cover == null) {
        // One white shape tinted, so a list row holds no picture of its own for each mode.
        val plain = remember(theme, width) {
            val white = Bitmap.createBitmap(PlainWidth, PlainWidth * 3 / 2, Bitmap.Config.ARGB_8888)
            white.eraseColor(android.graphics.Color.WHITE)
            shaped(white, theme.cover, width)
        }
        Image(
            ImageProvider(plain),
            contentDescription = item.name,
            contentScale = ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(theme.card),
            modifier = modifier,
        )
    } else {
        Image(
            ImageProvider(remember(cover, theme, width) { shaped(cover, theme.cover, width) }),
            contentDescription = item.name,
            contentScale = ContentScale.FillBounds,
            modifier = modifier,
        )
    }
}

private const val PlainWidth = 48

// Cuts the corners into the picture itself, so a leaf cut and a square one show on every Android version.
private fun shaped(source: Bitmap, shape: ShapeSpec, shownWidth: Dp): Bitmap {
    val scale = source.width / shownWidth.value
    val most = minOf(source.width, source.height) / 2f
    val large = if (shape.style == ShapeStyle.Pill) most else minOf(shape.large * scale, most)
    val other = if (shape.style == ShapeStyle.Asymmetric) minOf(shape.small * scale, most) else large
    val radii = floatArrayOf(large, large, other, other, large, large, other, other)
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val area = RectF(0f, 0f, source.width.toFloat(), source.height.toFloat())
    canvas.drawPath(Path().apply { addRoundRect(area, radii, Path.Direction.CW) }, paint)
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    canvas.drawBitmap(source, 0f, 0f, paint)
    return out
}

// A quiet line in the middle of a widget, such as when nothing was read yet or the app is locked, which opens the app on a tap.
@Composable
internal fun WidgetNote(text: String, theme: WidgetTheme, modifier: GlanceModifier = GlanceModifier) {
    val context = LocalContext.current
    Box(
        modifier.fillMaxSize().padding(8.dp).clickable(Widgets.openTab(context, "Library")),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = TextStyle(
                color = theme.muted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                fontFamily = theme.font,
            ),
            maxLines = 3,
        )
    }
}

// The most pixels across the poster is drawn at. It goes to the home screen once for each way the phone is held, so it stays light.
private const val PosterMostWidth = 360

// The cover from edge to edge, with a shade drawn into its lower half and the name over it, for a widget with room for one title only.
@Composable
internal fun WidgetPoster(item: WidgetTitle, poster: Bitmap, theme: WidgetTheme, onTap: Action) {
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val picture = remember(poster, size) { shadedPoster(poster, size.width.value, size.height.value, density) }
    Box(
        GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(theme.page.large.dp)
            .clickable(onTap),
        contentAlignment = Alignment.BottomStart,
    ) {
        Image(
            ImageProvider(picture),
            contentDescription = item.name,
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxSize(),
        )
        Column(GlanceModifier.fillMaxWidth().padding(12.dp)) {
            Text(
                item.name,
                style = TextStyle(
                    color = OneColor(Color.White),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = theme.heading,
                ),
                maxLines = 2,
            )
            Text(
                item.line,
                style = TextStyle(
                    color = OneColor(Color.White.copy(alpha = 0.8f)),
                    fontSize = 11.sp,
                    fontFamily = theme.font,
                ),
                maxLines = 1,
            )
        }
    }
}

// Cuts the cover to the shape of the widget, keeping more of its top where a face or a name usually is, and darkens the lower half so white words read on any cover.
private fun shadedPoster(source: Bitmap, width: Float, height: Float, density: Float): Bitmap {
    val outWidth = (width * density).toInt().coerceIn(1, PosterMostWidth)
    val outHeight = (outWidth * height / width).toInt().coerceAtLeast(1)
    val aspect = outWidth.toFloat() / outHeight
    val cut = if (aspect >= source.width.toFloat() / source.height) {
        val cutHeight = (source.width / aspect).toInt().coerceIn(1, source.height)
        val top = ((source.height - cutHeight) * PosterTopShare).toInt()
        Rect(0, top, source.width, top + cutHeight)
    } else {
        val cutWidth = (source.height * aspect).toInt().coerceIn(1, source.width)
        val left = (source.width - cutWidth) / 2
        Rect(left, 0, left + cutWidth, source.height)
    }
    val out = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.RGB_565)
    val canvas = Canvas(out)
    canvas.drawBitmap(source, cut, Rect(0, 0, outWidth, outHeight), Paint(Paint.FILTER_BITMAP_FLAG))
    val shade = Paint().apply {
        shader = LinearGradient(
            0f,
            outHeight * 0.45f,
            0f,
            outHeight.toFloat(),
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.argb(220, 0, 0, 0),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, outHeight * 0.45f, outWidth.toFloat(), outHeight.toFloat(), shade)
    return out
}

// How much of what is cut away from a cover comes off its top.
private const val PosterTopShare = 0.25f
