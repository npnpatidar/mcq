package com.mcqapp.ui.settings.whatsnew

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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.theme.AppTheme
import kotlinx.coroutines.delay

private const val TARGET_APPEARANCE_HEADER = "appearance-header"
private const val TARGET_THEME_DARK = "theme-dark"
private const val TARGET_THEME_PICKER = "theme-picker"
private const val TARGET_THEME_NORD = "theme-nord"
private const val TARGET_LANGUAGE_HINDI = "language-hindi"

/**
 * Appearance settings, played as a scene. The learner sees the main Settings
 * screen, opens the Appearance section, switches to Dark mode, picks a colour
 * theme, and changes the app language to Hindi. The theme preview updates as the
 * choices change, the same way the real settings do.
 *
 * The scene is a faithful, full-screen stand-in of the real Settings screen:
 * the top app bar and the section cards in order, with the Appearance section
 * showing the real controls (theme mode, language, colour theme, text size,
 * privacy, and feedback). The stage clears semantics and carries the written
 * description instead, because an animation cannot be read.
 *
 * The final frame leaves Appearance open with Dark, Nord, and Hindi selected, so
 * a parked stage still shows the result.
 */
@Composable
internal fun AppearanceSettingsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var appearanceExpanded by remember { mutableStateOf(false) }
    var themeMenuExpanded by remember { mutableStateOf(false) }
    var themeMode by remember { mutableStateOf("system") }
    var language by remember { mutableStateOf("system") }
    var selectedTheme by remember { mutableStateOf(AppTheme.MATERIAL) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: Appearance is open with the chosen values visible.
            appearanceExpanded = true
            themeMenuExpanded = false
            themeMode = "dark"
            selectedTheme = AppTheme.NORD
            language = "hi"
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main Settings screen.
            appearanceExpanded = false
            themeMenuExpanded = false
            themeMode = "system"
            language = "system"
            selectedTheme = AppTheme.MATERIAL
            finger.hide()
            delay(700)

            // 1. On Settings: open the Appearance section.
            finger.show(targets.center(TARGET_APPEARANCE_HEADER) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_APPEARANCE_HEADER))
            finger.tap()
            appearanceExpanded = true
            delay(900)

            // 2. Switch to Dark mode.
            finger.moveTo(targets.center(TARGET_THEME_DARK))
            finger.tap()
            themeMode = "dark"
            delay(900)

            // 3. Open the colour theme picker.
            finger.moveTo(targets.center(TARGET_THEME_PICKER))
            finger.tap()
            themeMenuExpanded = true
            delay(800)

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

    // Scroll the content so the part being acted on stays in view.
    val scrollDp by animateDpAsState(
        targetValue = when {
            themeMenuExpanded -> (-320).dp
            language == "hi" -> (-360).dp
            selectedTheme == AppTheme.NORD -> (-260).dp
            themeMode == "dark" -> (-120).dp
            appearanceExpanded -> (-40).dp
            else -> 0.dp
        },
        label = "appearanceDemoScroll"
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
                    contentDescription = null,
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

            Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(0.dp))) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, scrollDp.roundToPx()) }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsSectionCard(
                        titleRes = R.string.settings_section_appearance,
                        expanded = appearanceExpanded,
                        modifier = Modifier.demoTarget(targets, TARGET_APPEARANCE_HEADER)
                    ) {
                        AppearanceSectionContent(
                            themeMode = themeMode,
                            language = language,
                            selectedTheme = selectedTheme,
                            darkPreview = themeMode == "dark",
                            themeMenuExpanded = themeMenuExpanded,
                            targets = targets
                        )
                    }

                    CollapsedSectionCard(titleRes = R.string.settings_section_tests)
                    CollapsedSectionCard(titleRes = R.string.settings_section_study)
                    CollapsedSectionCard(titleRes = R.string.settings_section_backup_data)
                    CollapsedSectionCard(titleRes = R.string.ai_schema_settings_title)
                    CollapsedSectionCard(titleRes = R.string.whats_new_settings_label)
                    CollapsedSectionCard(titleRes = R.string.settings_section_about)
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

@Composable
private fun CollapsedSectionCard(@StringRes titleRes: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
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
    }
}

@Composable
private fun AppearanceSectionContent(
    themeMode: String,
    language: String,
    selectedTheme: AppTheme,
    darkPreview: Boolean,
    themeMenuExpanded: Boolean,
    targets: DemoTargets
) {
    val selectedColors = selectedTheme.previewColors(darkPreview)

    Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(6.dp))
    RadioRow(label = stringResource(R.string.theme_system_default), selected = themeMode == "system")
    RadioRow(label = stringResource(R.string.theme_light), selected = themeMode == "light")
    RadioRow(
        label = stringResource(R.string.theme_dark),
        selected = themeMode == "dark",
        modifier = Modifier.demoTarget(targets, TARGET_THEME_DARK)
    )

    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.language), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(6.dp))
    RadioRow(label = stringResource(R.string.language_system), selected = language == "system")
    RadioRow(label = stringResource(R.string.language_english), selected = language == "en")
    RadioRow(
        label = stringResource(R.string.language_hindi),
        selected = language == "hi",
        modifier = Modifier.demoTarget(targets, TARGET_LANGUAGE_HINDI)
    )
    Text(
        text = stringResource(R.string.language_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(Modifier.height(10.dp))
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
    Spacer(Modifier.height(2.dp))
    Text(
        text = stringResource(R.string.theme_import_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.text_size), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(6.dp))
    RadioRow(label = "100% (Default)", selected = true)

    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.privacy), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(6.dp))
    SwitchRow(
        label = stringResource(R.string.load_remote_images),
        help = stringResource(R.string.when_off_pictures_from_the_web_stay_hidden_so_whoever_aut),
        checked = true
    )

    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.feedback), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(6.dp))
    SwitchRow(
        label = stringResource(R.string.haptic_feedback),
        help = stringResource(R.string.haptic_feedback_help),
        checked = false
    )
}

@Composable
private fun RadioRow(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ThemePickerField(
    name: String,
    colors: List<Color>,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(4.dp)
            )
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ThemeSwatches(colors = colors)
        Spacer(Modifier.width(10.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ThemeMenu(
    selectedTheme: AppTheme,
    darkPreview: Boolean,
    targets: DemoTargets
) {
    val options = listOf(AppTheme.MATERIAL, AppTheme.DRACULA, AppTheme.NORD, AppTheme.CATPPUCCIN)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(4.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            options.forEach { theme ->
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
                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
        colors.take(5).forEach { color ->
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
