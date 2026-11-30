package com.mcqapp.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.mcqapp.R
import com.mcqapp.util.Logger
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement
import java.util.Locale
import kotlin.math.roundToInt

/**
 * A palette the learner imported. It carries the same seed colours as the
 * built-in themes and goes through the same [buildScheme] derivation, so an
 * imported theme cannot produce unreadable text either.
 */
internal data class CustomTheme(
    val key: String,
    val name: String,
    val spec: ThemeSpec
) {
    fun scheme(dark: Boolean): ColorScheme = buildScheme(spec, dark)

    fun previewColors(dark: Boolean): List<Color> {
        val scheme = scheme(dark)
        return listOf(
            scheme.background,
            scheme.surfaceVariant,
            scheme.primary,
            scheme.secondary,
            scheme.tertiary
        )
    }
}

/** The selected key resolved to a scheme; unknown or deleted keys fall back. */
internal fun resolveScheme(
    key: String,
    customThemes: List<CustomTheme>,
    dark: Boolean
): ColorScheme =
    customThemes.firstOrNull { it.key == key }?.scheme(dark)
        ?: AppTheme.fromKey(key).scheme(dark)

/**
 * A rejected theme, carrying only a plain resource id and its arguments —
 * never a user-facing sentence. The caller resolves [resId] through its
 * localized `msg()` so the learner sees friendly copy in their own language;
 * the raw reason is logged here, not shown.
 */
internal class InvalidThemeException(
    val resId: Int,
    val args: List<Any> = emptyList()
) : Exception()

/** How many imported themes one install may keep. */
internal const val MAX_CUSTOM_THEMES = 20

/**
 * Ceiling for a theme file. Twelve six-digit colours and a name fit in a
 * couple of kilobytes; anything larger is a bank or a zip picked by mistake.
 */
internal const val MAX_THEME_FILE_BYTES = 64 * 1024

/** A theme read from an import file. */
internal data class ParsedCustomTheme(val name: String, val spec: ThemeSpec)

/**
 * The import format. One object with at least one of `light` and `dark`. Each
 * mode describes the four surface colours and may pin its own accents; the four
 * top-level accents are the shared fallback for a mode that does not pin one.
 * A file with only one mode is valid too — the missing mode is derived from the
 * one that is present (see [deriveDark] / [deriveLight]).
 *
 * Old files, whose accents were only top-level and whose two modes carried just
 * surfaces, keep working: their per-mode accents stay null and [buildScheme]
 * uses the shared seed exactly as before.
 *
 * ```json
 * {
 *   "name": "Midnight",
 *   "primary": "#7aa2f7",
 *   "secondary": "#bb9af7",
 *   "tertiary": "#7dcfff",
 *   "error": "#f7768e",
 *   "light": {
 *     "background": "#e6e7ed", "surface": "#ffffff",
 *     "surfaceVariant": "#c4c8da", "onBackground": "#3760bf",
 *     "primary": "#3d5fbf"
 *   },
 *   "dark": {
 *     "background": "#1a1b26", "surface": "#16161e",
 *     "surfaceVariant": "#292e42", "onBackground": "#c0caf5",
 *     "primary": "#7aa2f7"
 *   }
 * }
 * ```
 */
@Serializable
internal data class CustomThemeFile(
    val name: String,
    val primary: String? = null,
    val secondary: String? = null,
    val tertiary: String? = null,
    val error: String? = null,
    val light: CustomThemeModeFile? = null,
    val dark: CustomThemeModeFile? = null
) {
    fun toSpec(): ThemeSpec {
        val lightMode = light
        val darkMode = dark
        if (lightMode == null && darkMode == null) {
            Logger.w("THEME", "Theme file has neither a light nor a dark palette")
            throw InvalidThemeException(R.string.final_theme_invalid)
        }

        // A shared accent can live at the top level or in either mode, so a
        // file that puts its accents inside a single mode is still valid.
        fun shared(field: String, top: String?, fromMode: (CustomThemeModeFile) -> String?): String {
            top?.let { return it }
            lightMode?.let { fromMode(it) }?.let { return it }
            darkMode?.let { fromMode(it) }?.let { return it }
            Logger.w("THEME", "Theme file has no colour for '$field'")
            throw InvalidThemeException(R.string.final_theme_invalid)
        }

        val primarySeed = parseColor(shared("primary", primary) { it.primary }, "primary")
        val secondarySeed = parseColor(shared("secondary", secondary) { it.secondary }, "secondary")
        val tertiarySeed = parseColor(shared("tertiary", tertiary) { it.tertiary }, "tertiary")
        val errorSeed = parseColor(shared("error", error) { it.error }, "error")

        // A per-mode accent is recorded only when the file states it. Null
        // means "fall back to the shared seed", which is what old files and
        // the derived half of a single-palette file both need.
        fun accent(field: String, mode: CustomThemeModeFile?, own: String?): Color? =
            if (mode == null || own == null) null else parseColor(own, field)

        val lightSurfaces = lightMode?.let {
            ModeSurfaces(
                background = parseRequiredColor(it.background, "light.background"),
                surface = parseRequiredColor(it.surface, "light.surface"),
                surfaceVariant = parseRequiredColor(it.surfaceVariant, "light.surfaceVariant"),
                onBackground = parseRequiredColor(it.onBackground, "light.onBackground")
            )
        }
        val darkSurfaces = darkMode?.let {
            ModeSurfaces(
                background = parseRequiredColor(it.background, "dark.background"),
                surface = parseRequiredColor(it.surface, "dark.surface"),
                surfaceVariant = parseRequiredColor(it.surfaceVariant, "dark.surfaceVariant"),
                onBackground = parseRequiredColor(it.onBackground, "dark.onBackground")
            )
        }
        val (light, dark) = when {
            lightSurfaces != null && darkSurfaces != null -> lightSurfaces to darkSurfaces
            lightSurfaces != null -> lightSurfaces to deriveDark(lightSurfaces)
            darkSurfaces != null -> deriveLight(darkSurfaces) to darkSurfaces
            else -> throw InvalidThemeException(R.string.final_theme_invalid)
        }

        return ThemeSpec(
            primary = primarySeed,
            secondary = secondarySeed,
            tertiary = tertiarySeed,
            error = errorSeed,
            lightBackground = light.background,
            lightSurface = light.surface,
            lightSurfaceVariant = light.surfaceVariant,
            lightOnBackground = light.onBackground,
            darkBackground = dark.background,
            darkSurface = dark.surface,
            darkSurfaceVariant = dark.surfaceVariant,
            darkOnBackground = dark.onBackground,
            lightPrimary = accent("light.primary", lightMode, lightMode?.primary),
            lightSecondary = accent("light.secondary", lightMode, lightMode?.secondary),
            lightTertiary = accent("light.tertiary", lightMode, lightMode?.tertiary),
            lightError = accent("light.error", lightMode, lightMode?.error),
            darkPrimary = accent("dark.primary", darkMode, darkMode?.primary),
            darkSecondary = accent("dark.secondary", darkMode, darkMode?.secondary),
            darkTertiary = accent("dark.tertiary", darkMode, darkMode?.tertiary),
            darkError = accent("dark.error", darkMode, darkMode?.error)
        )
    }
}

@Serializable
internal data class CustomThemeModeFile(
    val background: String? = null,
    val surface: String? = null,
    val surfaceVariant: String? = null,
    val onBackground: String? = null,
    val primary: String? = null,
    val secondary: String? = null,
    val tertiary: String? = null,
    val error: String? = null
)

/** The four surfaces a mode must supply; accents are resolved separately. */
private data class ModeSurfaces(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onBackground: Color
)

/**
 * A single supplied palette becomes a complete two-mode theme. These are fixed
 * sRGB mixes rather than a colour-space conversion: the input is six-digit hex,
 * the output is stored and compared as such, and the app's own [buildScheme]
 * still enforces AA contrast on every text role.
 *
 * Light -> dark pushes the two large surfaces almost all the way to black,
 * leaves the variant panels a little lighter, and turns the foreground into
 * light text. Dark -> light mirrors it, with the variant kept slightly darker
 * than the main surfaces so panels remain distinguishable.
 */
private fun deriveDark(light: ModeSurfaces) = ModeSurfaces(
    background = lerpColor(light.background, Color.Black, 0.89f),
    surface = lerpColor(light.surface, Color.Black, 0.89f),
    surfaceVariant = lerpColor(light.surfaceVariant, Color.Black, 0.75f),
    onBackground = lerpColor(light.onBackground, Color.White, 0.85f)
)

private fun deriveLight(dark: ModeSurfaces) = ModeSurfaces(
    background = lerpColor(dark.background, Color.White, 0.94f),
    surface = lerpColor(dark.surface, Color.White, 0.94f),
    surfaceVariant = lerpColor(dark.surfaceVariant, Color.White, 0.80f),
    onBackground = lerpColor(dark.onBackground, Color.Black, 0.85f)
)

/**
 * Deterministic linear interpolation in sRGB, rounded to the same 8-bit
 * channels the file format uses. Rounding here means a derived palette is
 * byte-stable: writing it into a backup and reading it back changes nothing.
 */
private fun lerpColor(a: Color, b: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    fun channel(from: Float, to: Float): Long =
        ((from + (to - from) * f) * 255f).roundToInt().coerceIn(0, 255).toLong()
    // Pack the same way parseColor does, so a derived colour is indistinguishable
    // from one read back out of a hex string.
    return Color(
        0xFF000000L or
            (channel(a.red, b.red) shl 16) or
            (channel(a.green, b.green) shl 8) or
            channel(a.blue, b.blue)
    )
}

@Serializable
private data class StoredCustomTheme(val key: String, val file: CustomThemeFile)

/**
 * Reads and writes imported themes. Decoding is forgiving per entry: one bad
 * theme restored from an old backup is skipped instead of emptying the list.
 * Importing is strict: every colour must be a six-digit hex value and the
 * name must be present, because the error can still be shown to the user.
 */
internal object CustomThemeCodec {

    // Null optionals are omitted rather than written as `null`: an accent that
    // is absent on purpose stays absent in the backup, so a derived accent is
    // never mistaken for a pinned one when the entry is read back.
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun parse(source: String): ParsedCustomTheme {
        // JSON theme files begin with an object. Anything else is offered to
        // the Base16/Base24 YAML parser; a stored backup is never passed here.
        val parsed = if (isJsonObject(source)) parseJsonTheme(source) else parseBase16Theme(source)
        return ParsedCustomTheme(
            name = validatedThemeName(parsed.name),
            spec = parsed.spec
        )
    }

    // Routing and decoding share one normalisation so a BOM cannot make a
    // file look like JSON and then fail to decode.
    private fun withoutBom(source: String): String =
        source.trimStart().removePrefix("\uFEFF").trimStart()

    private fun isJsonObject(source: String): Boolean =
        withoutBom(source).startsWith("{")

    private fun parseJsonTheme(source: String): ParsedCustomTheme {
        val file = try {
            json.decodeFromString<CustomThemeFile>(withoutBom(source))
        } catch (e: Exception) {
            Logger.w("THEME", "Theme file could not be parsed", e)
            throw InvalidThemeException(R.string.final_theme_invalid)
        }
        return ParsedCustomTheme(file.name, file.toSpec())
    }

    fun decodeAll(raw: String?): List<CustomTheme> {
        if (raw.isNullOrBlank()) return emptyList()
        // Parse the array first, then each entry on its own: one theme
        // restored from an old backup with a missing field must not hide its
        // good neighbours.
        val array = try {
            json.parseToJsonElement(raw) as? JsonArray
        } catch (_: Exception) {
            null
        } ?: return emptyList()
        return array.mapNotNull { element ->
            try {
                val entry = json.decodeFromJsonElement<StoredCustomTheme>(element)
                val name = entry.file.name.trim()
                if (name.isEmpty()) null
                else CustomTheme(entry.key, name, entry.file.toSpec())
            } catch (_: Exception) {
                null
            }
        }
    }

    fun encodeAll(themes: List<CustomTheme>): String =
        json.encodeToString(
            themes.map { theme ->
                StoredCustomTheme(theme.key, theme.spec.toFile(theme.name))
            }
        )

}

private val hexColor = Regex("^#?([0-9a-fA-F]{6})$")

/** The one name rule for every import format: trimmed, bounded, printable. */
internal fun validatedThemeName(raw: String): String {
    val name = raw.trim()
    if (name.isEmpty() || name.length > 40) {
        Logger.w("THEME", "Theme name length rejected: ${name.length}")
        throw InvalidThemeException(R.string.final_theme_invalid)
    }
    if (name.any { it.isISOControl() }) {
        Logger.w("THEME", "Theme name contains control characters")
        throw InvalidThemeException(R.string.final_theme_invalid)
    }
    return name
}

/** A surface a present mode must supply; absence is a rejected file. */
private fun parseRequiredColor(value: String?, field: String): Color {
    if (value == null) {
        Logger.w("THEME", "Theme field '$field' is missing")
        throw InvalidThemeException(R.string.final_theme_invalid)
    }
    return parseColor(value, field)
}

private fun parseColor(value: String, field: String): Color {
    val match = hexColor.matchEntire(value.trim())
    if (match == null) {
        // The field name is diagnostic detail for the log only; the learner
        // gets one friendly, localized "not a theme file" message.
        Logger.w("THEME", "Invalid colour for theme field '$field'")
        throw InvalidThemeException(R.string.final_theme_invalid)
    }
    return Color(0xFF000000L or match.groupValues[1].toLong(16))
}

private fun ThemeSpec.toFile(name: String) = CustomThemeFile(
    name = name,
    primary = primary.toHex(),
    secondary = secondary.toHex(),
    tertiary = tertiary.toHex(),
    error = error.toHex(),
    light = CustomThemeModeFile(
        background = lightBackground.toHex(),
        surface = lightSurface.toHex(),
        surfaceVariant = lightSurfaceVariant.toHex(),
        onBackground = lightOnBackground.toHex(),
        primary = lightPrimary?.toHex(),
        secondary = lightSecondary?.toHex(),
        tertiary = lightTertiary?.toHex(),
        error = lightError?.toHex()
    ),
    dark = CustomThemeModeFile(
        background = darkBackground.toHex(),
        surface = darkSurface.toHex(),
        surfaceVariant = darkSurfaceVariant.toHex(),
        onBackground = darkOnBackground.toHex(),
        primary = darkPrimary?.toHex(),
        secondary = darkSecondary?.toHex(),
        tertiary = darkTertiary?.toHex(),
        error = darkError?.toHex()
    )
)

/**
 * `Color` -> `#RRGGBB` without `android.graphics.toArgb`, so the codec also
 * runs in the pure-JVM unit tests.
 */
private fun Color.toHex(): String {
    fun channel(value: Float): Int = (value * 255f).roundToInt().coerceIn(0, 255)
    return String.format(
        Locale.ROOT,
        "#%02X%02X%02X",
        channel(red),
        channel(green),
        channel(blue)
    )
}
