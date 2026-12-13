package eu.seidl.store.ui.theme

import androidx.compose.ui.graphics.Color

// Hand-picked Material 3 color roles from the Seidl palette (SeidlTokens.kt; dynamic color is
// off). Paper and ink carry the app; the accent (primary) is ink on paper and paper on ink, sage
// is the secondary role, plum the tertiary, errors are deep terracotta. The same values as Seidl
// Health's Color.kt. LightBackground / DarkBackground must match res/values(-night)/colors.xml
// window_background.

// ---- Light ----
val LightPrimary = SeidlInk
val LightOnPrimary = SeidlPaper
val LightPrimaryContainer = SeidlSand
val LightOnPrimaryContainer = SeidlInk
val LightSecondary = SeidlSage700
val LightOnSecondary = SeidlN100
val LightSecondaryContainer = SeidlSage200
val LightOnSecondaryContainer = SeidlSage900
val LightTertiary = SeidlPlumDeep
val LightOnTertiary = SeidlN100
val LightTertiaryContainer = SeidlPlumTint
val LightOnTertiaryContainer = SeidlPlumDeep
val LightError = SeidlTerracottaDeep
val LightOnError = SeidlN100
val LightErrorContainer = SeidlTerracottaTint
val LightOnErrorContainer = SeidlTerracottaDeeper
val LightBackground = SeidlPaper
val LightOnBackground = SeidlInk
val LightSurface = LightBackground
val LightOnSurface = SeidlInk
val LightSurfaceVariant = SeidlSand
val LightOnSurfaceVariant = SeidlN700
val LightOutline = SeidlN600
val LightOutlineVariant = SeidlN300
val LightInverseSurface = SeidlN900
val LightInverseOnSurface = SeidlPaper
val LightInversePrimary = SeidlN200
val LightSurfaceDim = SeidlSandDim
val LightSurfaceBright = LightBackground
val LightSurfaceContainerLowest = SeidlN100
val LightSurfaceContainerLow = SeidlPaperLow
val LightSurfaceContainer = SeidlSand
val LightSurfaceContainerHigh = SeidlSandHigh
val LightSurfaceContainerHighest = SeidlSandHighest

// ---- Dark ----
val DarkPrimary = SeidlN200
val DarkOnPrimary = SeidlInk
val DarkPrimaryContainer = SeidlInkHighest
val DarkOnPrimaryContainer = SeidlN200
val DarkSecondary = SeidlSage300
val DarkOnSecondary = SeidlSage900
val DarkSecondaryContainer = SeidlSage800
val DarkOnSecondaryContainer = SeidlSage200
val DarkTertiary = SeidlPlumSoft
val DarkOnTertiary = SeidlPlumDeep
val DarkTertiaryContainer = SeidlPlumDeep
val DarkOnTertiaryContainer = SeidlPlumTint
val DarkError = SeidlTerracottaOnDark
val DarkOnError = SeidlInk
val DarkErrorContainer = SeidlTerracottaDeeper
val DarkOnErrorContainer = SeidlTerracottaTint
val DarkBackground = SeidlInk
val DarkOnBackground = SeidlN200
val DarkSurface = DarkBackground
val DarkOnSurface = SeidlN200
val DarkSurfaceVariant = SeidlInkHighest
val DarkOnSurfaceVariant = SeidlN400
val DarkOutline = SeidlN500
val DarkOutlineVariant = SeidlN800
val DarkInverseSurface = SeidlN200
val DarkInverseOnSurface = SeidlInk
val DarkInversePrimary = SeidlInk
val DarkSurfaceDim = DarkBackground
val DarkSurfaceBright = SeidlInkHighest
val DarkSurfaceContainerLowest = SeidlInkLowest
val DarkSurfaceContainerLow = SeidlInkLow
val DarkSurfaceContainer = SeidlInkContainer
val DarkSurfaceContainerHigh = SeidlInkHigh
val DarkSurfaceContainerHighest = SeidlInkHighest
