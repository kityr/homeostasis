package dev.kityr.homeostasis.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.kityr.homeostasis.R

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

val Lora = FontFamily(
    Font(R.font.lora_bold, FontWeight.Bold),
)

private fun mono(size: Int, weight: FontWeight = FontWeight.Normal, lineHeight: Int = size) =
    TextStyle(
        fontFamily = JetBrainsMono,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = 0.sp,
    )

private fun serif(size: Int, lineHeight: Int = size) =
    TextStyle(
        fontFamily = Lora,
        fontWeight = FontWeight.Bold,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = 0.sp,
    )

val HomeostasisTypography = Typography(
    displayLarge = serif(42),
    headlineMedium = serif(30),
    titleLarge = serif(20),
    titleMedium = mono(15),
    bodyLarge = mono(15),
    bodyMedium = mono(13),
    bodySmall = mono(12),
    labelLarge = mono(14),
    labelMedium = mono(12),
    labelSmall = mono(11),
)

val WordmarkStyle = serif(22)
val ClockStyle = mono(12, FontWeight.Normal, lineHeight = 12)
val LabelStyle = mono(12, FontWeight.Normal).copy(letterSpacing = 1.5.sp)
val FastBigStyle = mono(42, FontWeight.Bold)
val MetricBigStyle = serif(30)
val BodyStyle = mono(13)
val DetailStyle = mono(12)
val InputStyle = mono(15)
val ButtonStyle = mono(14)
val FieldLabelStyle = mono(11).copy(letterSpacing = 1.sp)
val ErrorStyle = mono(12)
