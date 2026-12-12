package snd.komelia.settings.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class EpubTextAlign {
    @SerialName("start")
    START,

    @SerialName("justify")
    JUSTIFY,
}

@Serializable
enum class ChineseConversionMode {
    @SerialName("none")
    NONE,

    @SerialName("to_simplified")
    TO_SIMPLIFIED,

    @SerialName("to_traditional")
    TO_TRADITIONAL,
}

/** Native reader viewport and shared typography settings, separate from each web reader's settings. */
@Serializable
data class EpubDisplaySettings(
    val immersiveMode: Boolean = false,
    val extraTopSpacingDp: Int = 0,
    val volumeKeysNavigation: Boolean = false,
    val pageTurnAnimation: Boolean = true,
    val paragraphSpacingEm: Float = 0.6f,
    val firstLineIndent: Boolean = false,
    val letterSpacingEm: Float = 0.0f,
    val textAlign: EpubTextAlign = EpubTextAlign.START,
    val chineseConversion: ChineseConversionMode = ChineseConversionMode.NONE,
) {
    val topSpacingDp: Int get() = extraTopSpacingDp.coerceIn(0, 48)
    val clampedParagraphSpacingEm: Float get() = paragraphSpacingEm.coerceIn(0f, 2f)
    val clampedLetterSpacingEm: Float get() = letterSpacingEm.coerceIn(0f, 0.25f)
}
