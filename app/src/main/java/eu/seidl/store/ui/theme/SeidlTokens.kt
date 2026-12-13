package eu.seidl.store.ui.theme

import androidx.compose.ui.graphics.Color

// The Seidl "Organic" palette, the same values as Seidl Health's SeidlTokens.kt (and Seidl Games'
// design_tokens.dart): warm paper and ink neutrals, sage and plum from the player colors,
// terracotta for errors. Color.kt builds every role from these; nothing else should use them
// directly. Copied from Seidl Health (December 2026); keep the files equal.

/** Paper: the light background (Seidl "Papier"). */
val SeidlPaper = Color(0xFFF5EAD8)

/** Sand: light containers (Seidl "Sand", the board surface). */
val SeidlSand = Color(0xFFEBDDC5)

/** Ink: the dark background and the light theme's text and accent (Seidl "Tinte"). */
val SeidlInk = Color(0xFF201E1D)

/** Dark surfaces above [SeidlInk], lowest to highest. */
val SeidlInkLowest = Color(0xFF1A1817)
val SeidlInkLow = Color(0xFF26231F)
val SeidlInkContainer = Color(0xFF2B2824)
val SeidlInkHigh = Color(0xFF332F2A)
val SeidlInkHighest = Color(0xFF3B3731)

/** Light surfaces between paper and sand, and the step below sand. */
val SeidlPaperLow = Color(0xFFF0E4D0)
val SeidlSandHigh = Color(0xFFE5D6BC)
val SeidlSandHighest = Color(0xFFDFCFB3)
val SeidlSandDim = Color(0xFFE3D5BD)

// Neutral ramp (warm grey).
val SeidlN100 = Color(0xFFF9F4ED)
val SeidlN200 = Color(0xFFEEE7DB)
val SeidlN300 = Color(0xFFDCD3C4)
val SeidlN400 = Color(0xFFC0B6A5)
val SeidlN500 = Color(0xFFA19786)
val SeidlN600 = Color(0xFF82796A)
val SeidlN700 = Color(0xFF645C50)
val SeidlN800 = Color(0xFF474238)
val SeidlN900 = Color(0xFF2E2B25)

// Sage ("Salbei"): done, up to date.
val SeidlSage100 = Color(0xFFF0FAE1)
val SeidlSage200 = Color(0xFFE1EECC)
val SeidlSage300 = Color(0xFFCCDBB2)
val SeidlSage600 = Color(0xFF728157)
val SeidlSage700 = Color(0xFF56633F)
val SeidlSage800 = Color(0xFF3D472B)
val SeidlSage900 = Color(0xFF272E1B)

/** Sage one step lighter for dark grounds (the brand's "on dark" sage). */
val SeidlSageOnDark = Color(0xFF9DAD82)

// Plum ("Pflaume"): special.
val SeidlPlumTint = Color(0xFFEEDCE7)
val SeidlPlumSoft = Color(0xFFDBBFD1)
val SeidlPlum = Color(0xFF96637F)
val SeidlPlumDeep = Color(0xFF653F55)
val SeidlPlumOnDark = Color(0xFFB98BA4)

// Terracotta ("Terrakotta"): only the deep steps, as the error color (no alarm red).
val SeidlTerracottaTint = Color(0xFFFFE1D0)
val SeidlTerracottaDeep = Color(0xFF8C491A)
val SeidlTerracottaDeeper = Color(0xFF643312)
val SeidlTerracottaOnDark = Color(0xFFE39A66)
val SeidlTerracotta = Color(0xFFC67139)
