package com.mcqapp.ui.theme

import androidx.compose.ui.graphics.Color
import com.mcqapp.R
import com.mcqapp.util.Logger
import java.util.Locale

/**
 * A dependency-free reader for the documented Base16 / Base24 scheme YAML
 * subset published by tinted-theming. The format is deliberately small:
 *
 * - builder.md#schemes: `system`, `name`, `slug?`, `author`, `description?`,
 *   `variant: light|dark`, and an indented `palette:` of `base00`..`base0F`.
 * - the legacy shape keeps `scheme:` and puts those same `base00`.. keys at the
 *   top level. Base24's extra `base10`..`base17` are ignored: the app maps only
 *   the sixteen shared slots.
 *
 * Scheme files quote their colour values (for example `base00: "#101820"`),
 * and a quoted value may carry a trailing YAML comment. Bare six-digit hex
 * without a leading `#` also parses; a bare leading `#` is a YAML comment and
 * is not supported. No YAML library is pulled in for this subset.
 *
 * References:
 * https://github.com/tinted-theming/home/blob/main/builder.md#schemes
 * https://github.com/tinted-theming/home/blob/main/styling.md
 * https://github.com/tinted-theming/schemes (MIT)
 */

/** The sixteen palette slots this app understands, in canonical order. */
private val BASE_IDS = (0..15).map { "base%02X".format(Locale.ROOT, it) }
private val BASE_KEY = Regex("^base0[0-9a-fA-F]$")
private val HEX_COLOR = Regex("^#?([0-9a-fA-F]{6})$")

/** Maps a scheme's palette onto the app's seed colours. */
internal fun parseBase16Theme(source: String): ParsedCustomTheme {
    var name: String? = null
    var variant: String? = null
    val colors = mutableMapOf<String, String>()
    var inPalette = false

    source.lineSequence().forEach { rawLine ->
        val line = rawLine.trimEnd('\r')
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#") ||
            trimmed == "---" || trimmed == "..."
        ) {
            return@forEach
        }
        val colon = trimmed.indexOf(':')
        if (colon < 0) return@forEach
        val key = trimmed.substring(0, colon).trim()
        val value = yamlScalar(trimmed.substring(colon + 1))
        val indent = line.takeWhile { it == ' ' || it == '\t' }.length
        val lowerKey = key.lowercase(Locale.ROOT)

        if (indent == 0) {
            // A new top-level key closes the palette block.
            inPalette = lowerKey == "palette"
            when (lowerKey) {
                "name", "scheme" -> if (name == null) name = value
                "variant" -> if (variant == null) variant = value
            }
        }
        val baseId = normalizeBaseKey(key)
        if (baseId != null && (indent == 0 || inPalette)) {
            colors[baseId] = value
        }
    }

    val normalized = LinkedHashMap<String, String>(BASE_IDS.size)
    for (id in BASE_IDS) {
        val hex = normalizeHex(colors[id])
        if (hex == null) {
            Logger.w("THEME", "Base16 scheme is missing a valid '$id' colour")
            throw InvalidThemeException(R.string.final_theme_invalid)
        }
        normalized[id] = hex
    }

    // Only light and dark select a mode explicitly. The tinted spec allows a
    // variant to be anything else, and legacy files have none: infer from the
    // supplied background so a light scheme is not forced through dark derivation.
    val dark = when (variant?.trim()?.lowercase(Locale.ROOT)) {
        "dark" -> true
        "light" -> false
        else -> luminance(colorOf(normalized.getValue("base00"))) < 0.5
    }

    val themeName = validatedThemeName(name ?: run {
        Logger.w("THEME", "Base16 scheme has no name")
        throw InvalidThemeException(R.string.final_theme_invalid)
    })

    // One variant per file: put its palette in the matching mode and let the
    // single-palette path in CustomThemeFile.toSpec() derive the other one.
    // Accents are shared here, because a Base16 scheme defines one set.
    val mode = CustomThemeModeFile(
        background = normalized.getValue("base00"),
        surface = normalized.getValue("base01"),
        surfaceVariant = normalized.getValue("base02"),
        onBackground = normalized.getValue("base05")
    )
    val file = CustomThemeFile(
        name = themeName,
        primary = normalized.getValue("base0D"),
        secondary = normalized.getValue("base0E"),
        tertiary = normalized.getValue("base0B"),
        error = normalized.getValue("base08"),
        light = if (dark) null else mode,
        dark = if (dark) mode else null
    )
    return ParsedCustomTheme(themeName, file.toSpec())
}

/** Unquotes a YAML scalar and drops a trailing `# comment`. */
private fun yamlScalar(raw: String): String {
    val value = raw.trim()
    if (value.isEmpty()) return ""
    val quote = value[0]
    if (quote == '"' || quote == '\'') {
        val end = value.indexOf(quote, 1)
        val body = if (end > 0) value.substring(1, end) else value.substring(1)
        return if (quote == '\'') body.replace("''", "'") else body
    }
    val comment = value.indexOf('#')
    return (if (comment >= 0) value.substring(0, comment) else value).trim()
}

private fun normalizeBaseKey(key: String): String? {
    val lower = key.lowercase(Locale.ROOT)
    return if (BASE_KEY.matches(lower)) lower.take(5) + lower[5].uppercaseChar() else null
}

/** Accepts `#RRGGBB` and bare `RRGGBB`, normalising both to `#RRGGBB`. */
private fun normalizeHex(value: String?): String? {
    if (value == null) return null
    val match = HEX_COLOR.matchEntire(value.trim()) ?: return null
    return "#" + match.groupValues[1].uppercase(Locale.ROOT)
}

private fun colorOf(hex: String): Color =
    Color(0xFF000000L or hex.removePrefix("#").toLong(16))
