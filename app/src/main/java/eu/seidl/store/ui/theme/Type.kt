package eu.seidl.store.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import eu.seidl.store.R

/** Figtree, the Seidl UI face (the same files as the other Seidl apps, OFL in assets/licenses). */
val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

private val Defaults = Typography()

private fun TextStyle.figtree(weight: FontWeight? = null): TextStyle =
    copy(fontFamily = Figtree, fontWeight = weight ?: fontWeight)

/** The Material 3 type scale (sizes and line heights unchanged) set in [Figtree]; titles SemiBold. */
val SeidlStoreTypography = Typography(
    displayLarge = Defaults.displayLarge.figtree(FontWeight.SemiBold),
    displayMedium = Defaults.displayMedium.figtree(FontWeight.SemiBold),
    displaySmall = Defaults.displaySmall.figtree(FontWeight.SemiBold),
    headlineLarge = Defaults.headlineLarge.figtree(FontWeight.SemiBold),
    headlineMedium = Defaults.headlineMedium.figtree(FontWeight.SemiBold),
    headlineSmall = Defaults.headlineSmall.figtree(FontWeight.SemiBold),
    titleLarge = Defaults.titleLarge.figtree(FontWeight.SemiBold),
    titleMedium = Defaults.titleMedium.figtree(FontWeight.SemiBold),
    titleSmall = Defaults.titleSmall.figtree(FontWeight.SemiBold),
    bodyLarge = Defaults.bodyLarge.figtree(),
    bodyMedium = Defaults.bodyMedium.figtree(),
    bodySmall = Defaults.bodySmall.figtree(),
    labelLarge = Defaults.labelLarge.figtree(FontWeight.SemiBold),
    labelMedium = Defaults.labelMedium.figtree(FontWeight.SemiBold),
    labelSmall = Defaults.labelSmall.figtree(FontWeight.Medium),
)
