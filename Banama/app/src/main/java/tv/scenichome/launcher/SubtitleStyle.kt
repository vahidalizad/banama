package tv.scenichome.launcher

import android.content.SharedPreferences
import android.graphics.Color

internal enum class SubtitleSize(val fraction: Float) { SMALL(.035f), MEDIUM(.045f), LARGE(.058f) }
internal enum class SubtitleColor(val argb: Int) { WHITE(Color.WHITE), YELLOW(0xFFFFE080.toInt()), CYAN(0xFF9CEBFF.toInt()) }
internal enum class SubtitleBackground(val argb: Int) { NONE(Color.TRANSPARENT), DIM(0x99000000.toInt()), BLACK(Color.BLACK) }
internal enum class SubtitleMargin(val shift: Float) { LOW(-.035f), DEFAULT(0f), HIGH(.065f) }

internal data class SubtitleStyle(
    val size: SubtitleSize = SubtitleSize.MEDIUM,
    val color: SubtitleColor = SubtitleColor.WHITE,
    val background: SubtitleBackground = SubtitleBackground.NONE,
    val margin: SubtitleMargin = SubtitleMargin.DEFAULT,
)

private inline fun <reified T : Enum<T>> SharedPreferences.choice(key: String, default: T): T {
    val saved = getString(key, null)
    return enumValues<T>().firstOrNull { it.name == saved } ?: default
}

internal fun SharedPreferences.subtitleStyle() = SubtitleStyle(
    choice("subtitle_size", SubtitleSize.MEDIUM), choice("subtitle_color", SubtitleColor.WHITE),
    choice("subtitle_background", SubtitleBackground.NONE), choice("subtitle_margin", SubtitleMargin.DEFAULT),
)

internal fun SharedPreferences.saveSubtitleStyle(style: SubtitleStyle) {
    edit().putString("subtitle_size", style.size.name).putString("subtitle_color", style.color.name)
        .putString("subtitle_background", style.background.name).putString("subtitle_margin", style.margin.name).apply()
}
