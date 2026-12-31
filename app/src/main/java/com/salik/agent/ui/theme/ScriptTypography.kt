package com.salik.agent.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

enum class DetectedScript {
    URDU,
    HINDI,
    LATIN
}

/**
 * Script-aware typography helper so mixed Urdu, Hindi, and English chat bubbles
 * render with authentic fonts and generous line heights that never clip ligatures or matras.
 */
object ScriptTypography {
    const val URDU_LINE_HEIGHT_MULTIPLIER = 1.85f
    const val URDU_SIZE_BUMP_SP = 2f
    const val HINDI_LINE_HEIGHT_MULTIPLIER = 1.45f

    fun detectScript(text: String): DetectedScript {
        var urduCount = 0
        var hindiCount = 0
        var latinCount = 0
        for (ch in text) {
            val code = ch.code
            when {
                code in 0x0600..0x06FF || code in 0x0750..0x077F || code in 0xFB50..0xFDFF || code in 0xFE70..0xFEFF -> {
                    urduCount++
                }
                code in 0x0900..0x097F -> {
                    hindiCount++
                }
                ch.isLetter() && code < 0x0250 -> {
                    latinCount++
                }
            }
        }
        return when {
            urduCount > 0 && urduCount >= hindiCount -> DetectedScript.URDU
            hindiCount > 0 -> DetectedScript.HINDI
            else -> DetectedScript.LATIN
        }
    }

    fun layoutDirectionFor(text: String): LayoutDirection {
        return if (detectScript(text) == DetectedScript.URDU) {
            LayoutDirection.Rtl
        } else {
            LayoutDirection.Ltr
        }
    }

    fun styleFor(text: String, base: TextStyle): TextStyle {
        val baseSize = if (base.fontSize.value.isFinite() && base.fontSize.value > 0f) {
            base.fontSize.value
        } else {
            14f
        }
        return when (detectScript(text)) {
            DetectedScript.URDU -> {
                val bumped = baseSize + URDU_SIZE_BUMP_SP
                base.copy(
                    fontFamily = JameelNooriNastaleeqFontFamily,
                    fontSize = bumped.sp,
                    lineHeight = (bumped * URDU_LINE_HEIGHT_MULTIPLIER).sp
                )
            }
            DetectedScript.HINDI -> {
                base.copy(
                    fontFamily = NotoSansDevanagariFontFamily,
                    fontSize = baseSize.sp,
                    lineHeight = (baseSize * HINDI_LINE_HEIGHT_MULTIPLIER).sp
                )
            }
            DetectedScript.LATIN -> base
        }
    }
}
