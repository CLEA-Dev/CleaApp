package com.drcmind.cleaapp.ui.theme

import androidx.compose.ui.graphics.Color

// =============================================================================
// Design system CLEA — palette officielle Teal / Sauge / Corail
// Source : « CLEA - Spécifications écran par écran » (§2, recommandation PO)
//   primary   #006765 (teal)
//   secondary #2A6A46 (sauge)
//   tertiary  #B25D3D (corail)
//   surface   #FAF9F7
//   error     #BA1A1A
// Les tons intermédiaires suivent les échelles Material 3 (L* 10 → 95).
// =============================================================================

// Primary (teal)
val Primary = Color(0xFF006765)
val OnPrimary = Color(0xFFFFFFFF)
val PrimaryContainer = Color(0xFF9CF1EC)
val OnPrimaryContainer = Color(0xFF00201F)
val InversePrimary = Color(0xFF80D5D0)

// Secondary (sage)
val Secondary = Color(0xFF2A6A46)
val OnSecondary = Color(0xFFFFFFFF)
val SecondaryContainer = Color(0xFFA8F3C4)
val OnSecondaryContainer = Color(0xFF002110)

// Tertiary (coral)
val Tertiary = Color(0xFFB25D3D)
val OnTertiary = Color(0xFFFFFFFF)
val TertiaryContainer = Color(0xFFFFDBCF)
val OnTertiaryContainer = Color(0xFF3B0A00)

// Error
val Error = Color(0xFFBA1A1A)
val OnError = Color(0xFFFFFFFF)
val ErrorContainer = Color(0xFFFFDAD6)
val OnErrorContainer = Color(0xFF410002)

// Background & surfaces (neutres légèrement teal)
val Background = Color(0xFFFAF9F7)
val OnBackground = Color(0xFF1A1C1B)
val Surface = Color(0xFFFAF9F7)
val OnSurface = Color(0xFF1A1C1B)
val SurfaceVariant = Color(0xFFDAE5E3)
val OnSurfaceVariant = Color(0xFF3F4948)

// M3 surface tiers
val SurfaceDim = Color(0xFFDADAD8)
val SurfaceBright = Color(0xFFFAF9F7)
val SurfaceContainerLowest = Color(0xFFFFFFFF)
val SurfaceContainerLow = Color(0xFFF4F3F1)
val SurfaceContainer = Color(0xFFEFEEEC)
val SurfaceContainerHigh = Color(0xFFE9E8E6)
val SurfaceContainerHighest = Color(0xFFE3E2E0)

// Outlines & tints
val Outline = Color(0xFF6F7978)
val OutlineVariant = Color(0xFFBEC9C7)
val SurfaceTint = Primary
val InverseSurface = Color(0xFF2F3130)
val InverseOnSurface = Color(0xFFF1F1EF)

// Fixed tones (M3)
val PrimaryFixed = Color(0xFF9CF1EC)
val PrimaryFixedDim = Color(0xFF80D5D0)
val OnPrimaryFixed = Color(0xFF00201F)
val OnPrimaryFixedVariant = Color(0xFF00504E)
val SecondaryFixed = Color(0xFFA8F3C4)
val SecondaryFixedDim = Color(0xFF8DD6A9)
val OnSecondaryFixed = Color(0xFF002110)
val OnSecondaryFixedVariant = Color(0xFF0D522F)
val TertiaryFixed = Color(0xFFFFDBCF)
val TertiaryFixedDim = Color(0xFFFFB59C)
val OnTertiaryFixed = Color(0xFF3B0A00)
val OnTertiaryFixedVariant = Color(0xFF7C2D12)

// ================= MODE SOMBRE =================

val DarkPrimary = Color(0xFF80D5D0)
val DarkOnPrimary = Color(0xFF003735)
val DarkPrimaryContainer = Color(0xFF00504E)
val DarkOnPrimaryContainer = Color(0xFF9CF1EC)

val DarkSecondary = Color(0xFF8DD6A9)
val DarkOnSecondary = Color(0xFF003920)
val DarkSecondaryContainer = Color(0xFF0D522F)
val DarkOnSecondaryContainer = Color(0xFFA8F3C4)

val DarkTertiary = Color(0xFFFFB59C)
val DarkOnTertiary = Color(0xFF5E1600)
val DarkTertiaryContainer = Color(0xFF7C2D12)
val DarkOnTertiaryContainer = Color(0xFFFFDBCF)

val DarkError = Color(0xFFFFB4AB)
val DarkOnError = Color(0xFF690005)
val DarkErrorContainer = Color(0xFF93000A)
val DarkOnErrorContainer = Color(0xFFFFDAD6)

val DarkBackground = Color(0xFF101413)
val DarkOnBackground = Color(0xFFE0E3E1)
val DarkSurface = Color(0xFF101413)
val DarkOnSurface = Color(0xFFE0E3E1)
val DarkSurfaceVariant = Color(0xFF3F4948)
val DarkOnSurfaceVariant = Color(0xFFBEC9C7)

val DarkSurfaceDim = Color(0xFF101413)
val DarkSurfaceBright = Color(0xFF363A39)
val DarkSurfaceContainerLowest = Color(0xFF0B0F0E)
val DarkSurfaceContainerLow = Color(0xFF181C1B)
val DarkSurfaceContainer = Color(0xFF1C201F)
val DarkSurfaceContainerHigh = Color(0xFF262B2A)
val DarkSurfaceContainerHighest = Color(0xFF313635)

val DarkOutline = Color(0xFF899392)
val DarkOutlineVariant = Color(0xFF3F4948)
val DarkSurfaceTint = DarkPrimary
val DarkInverseSurface = Color(0xFFE0E3E1)
val DarkInverseOnSurface = Color(0xFF2F3130)
