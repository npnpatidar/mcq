package com.mcqapp.ui.settings.whatsnew

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.theme.AppTheme
import com.mcqapp.util.FontScale
import kotlinx.coroutines.delay
import java.util.Locale

private const val TARGET_APPEARANCE_HEADER = "appearance-header"
private const val TARGET_THEME_DARK = "theme-dark"
private const val TARGET_THEME_PICKER = "theme-picker"
private const val TARGET_THEME_NORD = "theme-nord"
private const val TARGET_LANGUAGE_HINDI = "language-hindi"

/**
 * The visible height of the settings content. The whole Appearance section is
 * longer than the What's-new stage, so the scene shows it through a fixed
 * viewport and scrolls the part being acted on into view — the same reading a
 * learner gets by scrolling the real screen.
 *
 * `Modifier.height` clamps to the bound it is measured with (`SizeNode.measure`
 * constrains the target into the incoming constraints, and the modifier is
 * built with `enforceIncoming = true` in Compose Foundation 1.12.1), so on a
 * stage that leaves less than this, the viewport is that smaller height. The
 * constant is a ceiling, not a promise.
 */
private const val APPEARANCE_VIEWPORT = 420

/**
 * Appearance settings, played as a scene. The real Settings screen opens with
 * its Appearance section already expanded, so the scene starts there: the
 * learner switches to Dark mode, picks a colour theme, and changes the app
 * language to Hindi. The theme preview updates as the choices change, the same
 * way the real settings do, and the language rows follow the chosen language.
 *
 * The scene draws the real section in the real order — theme, language, colour
 * theme, text size, privacy and feedback — with the real controls, so the four
 * text-size options and the preview sentence are the real ones. The stage cannot
 * fit the whole card, so the scene shows the part it acts on through the fixed
 * viewport; Settings itself opens with its sections already open, which the card
 * copy says.
 *
 * The final frame leaves Appearance open with Dark, Nord, and Hindi selected, so
 * a parked stage still shows the result.
 */
@Composable
internal fun AppearanceSettingsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var themeMenuExpanded by remember { mutableStateOf(false) }
    var themeMode by remember { mutableStateOf("system") }
    var language by remember { mutableStateOf("system") }
    var selectedTheme by remember { mutableStateOf(AppTheme.MATERIAL) }
    // Root-space tops, used to scroll the acted-on part into the viewport. The
    // difference between them is independent of the scroll offset itself.
    var viewportTop by remember { mutableFloatStateOf(0f) }
    var menuTop by remember { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    val scrollDp by animateDpAsState(
        targetValue = if (themeMenuExpanded && menuTop > 0f) {
            with(density) { -(menuTop - viewportTop).toDp() + 12.dp }
        } else {
            0.dp
        },
        label = "appearanceDemoScroll"
    )

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: Appearance is open with the chosen values visible.
            themeMenuExpanded = false
            themeMode = "dark"
            selectedTheme = AppTheme.NORD
            language = "hi"
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the real default state.
            themeMenuExpanded = false
            themeMode = "system"
            language = "system"
            selectedTheme = AppTheme.MATERIAL
            finger.hide()
            delay(700)

            // 1. On Settings: the Appearance section is already open.
            finger.show(targets.center(TARGET_APPEARANCE_HEADER) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_APPEARANCE_HEADER))
            delay(700)

            // 2. Switch to Dark mode.
            finger.moveTo(targets.center(TARGET_THEME_DARK))
            finger.tap()
            themeMode = "dark"
            delay(900)

            // 3. Open the colour theme picker; the menu scrolls into view.
            finger.moveTo(targets.center(TARGET_THEME_PICKER))
            finger.tap()
            themeMenuExpanded = true
            delay(900)

            // 4. Pick the Nord colour theme.
            finger.moveTo(targets.center(TARGET_THEME_NORD))
            finger.tap()
            selectedTheme = AppTheme.NORD
            themeMenuExpanded = false
            delay(900)

            // 5. Switch the app language to Hindi.
            finger.moveTo(targets.center(TARGET_LANGUAGE_HINDI))
            finger.tap()
            language = "hi"
            delay(1600)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            // Top app bar, like the real Settings screen.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    modifier = Modifier.padding(12.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.settings),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // The settings list, shown through a fixed viewport.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(APPEARANCE_VIEWPORT.dp)
                    .clipToBounds()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, scrollDp.roundToPx()) }
                        .onGloballyPositioned { viewportTop = it.boundsInRoot().top }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsSectionCard(
                        titleRes = R.string.settings_section_appearance,
                        expanded = true,
                        modifier = Modifier.demoTarget(targets, TARGET_APPEARANCE_HEADER)
                    ) {
                        AppearanceSectionContent(
                            themeMode = themeMode,
                            language = language,
                            selectedTheme = selectedTheme,
                            darkPreview = themeMode == "dark",
                            themeMenuExpanded = themeMenuExpanded,
                            onMenuPositioned = { menuTop = it },
                            targets = targets
                        )
                    }
                }
            }
        }
        finger.Draw()
    }
}

@Composable
private fun SettingsSectionCard(
    @StringRes titleRes: Int,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowDown
                    else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }
}

/** The Appearance body, in the real section's order and with its real controls. */
@Composable
private fun AppearanceSectionContent(
    themeMode: String,
    language: String,
    selectedTheme: AppTheme,
    darkPreview: Boolean,
    themeMenuExpanded: Boolean,
    onMenuPositioned: (Float) -> Unit,
    targets: DemoTargets
) {
    val selectedColors = selectedTheme.previewColors(darkPreview)

    Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    RadioRow(label = stringResource(R.string.theme_system_default), selected = themeMode == "system")
    RadioRow(label = stringResource(R.string.theme_light), selected = themeMode == "light")
    RadioRow(
        label = stringResource(R.string.theme_dark),
        selected = themeMode == "dark",
        modifier = Modifier.demoTarget(targets, TARGET_THEME_DARK)
    )

    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.language), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    // Once the app language is Hindi, the rows read in Hindi, exactly as the
    // real section does: the labels come from that locale's own resources.
    val hindiResources = rememberHindiResources()
    val hindi = language == "hi"
    RadioRow(
        label = if (hindi) hindiResources.getString(R.string.language_system)
        else stringResource(R.string.language_system),
        selected = language == "system"
    )
    RadioRow(
        label = if (hindi) hindiResources.getString(R.string.language_english)
        else stringResource(R.string.language_english),
        selected = language == "en"
    )
    RadioRow(
        label = if (hindi) hindiResources.getString(R.string.language_hindi)
        else stringResource(R.string.language_hindi),
        selected = language == "hi",
        modifier = Modifier.demoTarget(targets, TARGET_LANGUAGE_HINDI)
    )
    Text(
        text = stringResource(R.string.language_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.color_theme), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    ThemePickerField(
        name = stringResource(selectedTheme.labelRes),
        colors = selectedColors,
        modifier = Modifier
            .fillMaxWidth()
            .demoTarget(targets, TARGET_THEME_PICKER)
    )
    if (themeMenuExpanded) {
        Spacer(Modifier.height(4.dp))
        ThemeMenu(
            selectedTheme = selectedTheme,
            darkPreview = darkPreview,
            onMenuPositioned = onMenuPositioned,
            targets = targets
        )
    }
    Spacer(Modifier.height(4.dp))
    Text(
        text = stringResource(selectedTheme.summaryRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(4.dp))
    ImportThemeRow()
    Spacer(Modifier.height(2.dp))
    Text(
        text = stringResource(R.string.theme_import_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.text_size), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    // The real options, each previewed at its own size the way the real rows
    // do. The size goes via dp so the ambient font scale cancels out first,
    // exactly as the real rows do.
    val baseSize = with(LocalDensity.current) {
        MaterialTheme.typography.bodyLarge.fontSize.value.dp.toSp()
    }
    FontScale.OPTIONS.forEach { (scale, label) ->
        RadioRow(
            label = label,
            selected = scale == FontScale.DEFAULT,
            fontSize = baseSize * (scale / FontScale.DEFAULT)
        )
    }
    Spacer(Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.preview_the_quick_brown_fox_jumps_over_13_lazy_dogs),
        style = MaterialTheme.typography.bodySmall
    )

    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.privacy), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    SwitchRow(
        label = stringResource(R.string.load_remote_images),
        help = stringResource(R.string.when_off_pictures_from_the_web_stay_hidden_so_whoever_aut),
        checked = true
    )

    Spacer(Modifier.height(12.dp))
    Text(stringResource(R.string.feedback), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    SwitchRow(
        label = stringResource(R.string.haptic_feedback),
        help = stringResource(R.string.haptic_feedback_help),
        checked = false
    )
}

/** The import-theme action, drawn like the real row (icon + label). */
@Composable
private fun ImportThemeRow() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.import_theme),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** One switch row, drawn like the real settings row. */
@Composable
private fun SwitchRow(
    label: String,
    help: String,
    checked: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = help,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** The resources of another locale, so a language change is visible in the scene. */
@Composable
private fun rememberHindiResources(): android.content.res.Resources {
    val context = LocalContext.current
    // The Compose configuration and not the context's own: it is the one the
    // recomposition scope observes, so a locale or font-scale change refreshes
    // the derived resources instead of leaving stale ones behind.
    val configuration = LocalConfiguration.current
    return remember(configuration) {
        val config = Configuration(configuration)
        config.setLocale(Locale.forLanguageTag("hi"))
        context.createConfigurationContext(config).resources
    }
}

@Composable
private fun RadioRow(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit? = null
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = fontSize ?: TextUnit.Unspecified,
            modifier = Modifier.padding(start = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The colour theme picker, drawn with the real field: a labelled, read-only text
 * field with the theme swatches in front and the dropdown arrow behind. The real
 * section wraps this field in an exposed dropdown menu box; the scene keeps the
 * list as an inline card below it, and the card copy names that stand-in.
 */
@Composable
private fun ThemePickerField(
    name: String,
    colors: List<Color>,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = name,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        label = { Text(stringResource(R.string.color_theme)) },
        leadingIcon = { ThemeSwatches(colors = colors) },
        trailingIcon = {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        modifier = modifier
    )
}

/**
 * The colour theme menu. The real section opens the app's own exposed dropdown
 * over `AppTheme.entries`, so the scene lists every entry rather than a
 * hand-picked four.
 */
@Composable
private fun ThemeMenu(
    selectedTheme: AppTheme,
    darkPreview: Boolean,
    onMenuPositioned: (Float) -> Unit,
    targets: DemoTargets
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { onMenuPositioned(it.boundsInRoot().top) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(4.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            AppTheme.entries.forEach { theme ->
                val isSelected = theme == selectedTheme
                val rowModifier = if (theme == AppTheme.NORD) {
                    Modifier.demoTarget(targets, TARGET_THEME_NORD)
                } else {
                    Modifier
                }
                Row(
                    modifier = rowModifier
                        .fillMaxWidth()
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                            else Color.Transparent
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThemeSwatches(colors = theme.previewColors(darkPreview))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(theme.labelRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(theme.summaryRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatches(colors: List<Color>) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        colors.forEach { color ->
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
        }
    }
}