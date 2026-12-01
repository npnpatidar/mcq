package com.mcqapp.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.mcqapp.domain.MatchField

/**
 * Container and matching `on*Container` pair for one match-kind pill, resolved
 * the same way [verdictPaletteFor] and [gradePaletteFor] resolve theirs: every
 * colour comes from the ACTIVE scheme's own tonal container roles, so a custom
 * theme, the dark theme and the light theme all keep their palette and their
 * contrast instead of being overpainted by hard-coded hexes.
 *
 * Six kinds, six distinct roles, so no two kinds share a tint and colour is
 * never the only signal — the pill also carries the kind's name as text
 * (WCAG 1.4.1). Each pill is a *tinted surface* with its matching on-colour
 * text, not a saturated fill, so it stays legible on both light and dark.
 */
internal data class MatchPillPalette(val container: Color, val onContainer: Color)

/** Pure kind-to-role-pair resolver, shared by both search surfaces. */
internal fun matchPillPaletteFor(kind: MatchField, scheme: ColorScheme): MatchPillPalette =
    when (kind) {
        MatchField.QUESTION_TEXT -> MatchPillPalette(
            scheme.primaryContainer, scheme.onPrimaryContainer
        )
        MatchField.OPTIONS -> MatchPillPalette(
            scheme.secondaryContainer, scheme.onSecondaryContainer
        )
        MatchField.CORRECT_OPTION -> MatchPillPalette(
            scheme.tertiaryContainer, scheme.onTertiaryContainer
        )
        MatchField.BACK -> MatchPillPalette(
            scheme.errorContainer, scheme.onErrorContainer
        )
        // A tag is metadata about the row, not the row: it takes the scheme's
        // neutral container, the same pair a muted secondary label uses.
        MatchField.TAGS -> MatchPillPalette(
            scheme.surfaceVariant, scheme.onSurfaceVariant
        )
        // The passage is borrowed context. `inverseSurface` with its matching
        // `inversePrimary` is Material's own accent-on-dark pair (the one a
        // Snackbar action uses), so it reads as "from somewhere else" without
        // needing a seventh hue the scheme does not have.
        MatchField.PASSAGE -> MatchPillPalette(
            scheme.inverseSurface, scheme.inversePrimary
        )
    }

@Composable
@ReadOnlyComposable
internal fun matchPillPalette(kind: MatchField): MatchPillPalette =
    matchPillPaletteFor(kind, MaterialTheme.colorScheme)