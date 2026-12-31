package com.sonodial.player

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Background = Color(0xFF121212)
val Muted = Color(0xFFA9A9AE)
val Soft = Color(0xFFCFCFD2)
val LikeGreen = Color(0xFF1ED760)
val Outline = Color(0x24FFFFFF)
val Corner = RoundedCornerShape(8.dp)
val ThumbCorner = RoundedCornerShape(5.dp)

val Figtree = FontFamily(
    Font(R.font.figtree_400, FontWeight.Normal),
    Font(R.font.figtree_500, FontWeight.Medium),
    Font(R.font.figtree_600, FontWeight.SemiBold)
)

/** Every text in the app goes through here: Figtree, and an ellipsis whenever something does not fit. */
@Composable
fun Label(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 16.sp,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.White,
    lines: Int = 1,
    align: TextAlign = TextAlign.Start,
    numbers: Boolean = false
) {
    BasicText(
        text, modifier,
        TextStyle(
            color = color, fontSize = size, fontWeight = weight, fontFamily = Figtree, textAlign = align,
            lineHeight = size * 1.3f, fontFeatureSettings = if (numbers) "tnum" else null
        ),
        overflow = TextOverflow.Ellipsis, maxLines = lines
    )
}

val EASE = CubicBezierEasing(.22f, .8f, .28f, 1f)
