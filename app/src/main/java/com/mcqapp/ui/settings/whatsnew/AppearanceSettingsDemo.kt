package com.mcqapp.ui.settings.whatsnew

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.theme.AppTheme
import kotlinx.coroutines.delay

private const val TARGET_THEME_DARK = "theme-dark"
private const val TARGET_THEME_PICKER = "theme-picker"
private const val TARGET_LANGUAGE_HINDI = "language-hindi"

/**
 * Appearance settings, played as a scene. The learner can switch the app theme
 * mode, pick a colour theme, and choose the app language. In the real app
 * changing the language recreates the activity; this demo only shows the
 * selection changing.
 *
 * The script moves through Dark mode, a colour theme choice, and Hindi, then the
 * final frame holds those selections so a parked stage still shows the result.
 */
@Composable
internal fun AppearanceSettingsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var themeMode by remember { mutableStateOf("system") }
    var language by remember { mutableStateOf("system") }
    var selectedTheme by remember { mutableStateOf(AppTheme.MATERIAL) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: Dark, a chosen colour theme, and Hindi selected.
            themeMode = "dark"
            selectedTheme = AppTheme.NORD
            language = "hi"
            finger.hide()
        },
        script = {
            // Reset so every pass starts at the defaults.
            themeMode = "system"
            language = "system"
            selectedTheme = AppTheme.MATERIAL
            finger.hide()
            delay(700)
            // 1. Switch to Dark mode.
            finger.show(targets.center(TARGET_THEME_DARK) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_THEME_DARK))
            finger.tap()
            themeMode = "dark"
            delay(900)
            // 2. Pick a colour theme.
            finger.moveTo(targets.center(TARGET_THEME_PICKER))
            finger.tap()
            selectedTheme = AppTheme.NORD
            delay(900)
            // 3. Switch the language to Hindi.
            finger.moveTo(targets.center(TARGET_LANGUAGE_HINDI))
            finger.tap()
            language = "hi"
            delay(1800)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Card(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.theme),
                    style = MaterialTheme.typography.titleSmall
                )
                ThemeModeRow(
                    label = stringResource(R.string.theme_system_default),
                    selected = themeMode == "system"
                )
                ThemeModeRow(
                    label = stringResource(R.string.theme_light),
                    selected = themeMode == "light"
                )
                ThemeModeRow(
                    label = stringResource(R.string.theme_dark),
                    selected = themeMode == "dark",
                    modifier = Modifier.demoTarget(targets, TARGET_THEME_DARK)
                )

                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.color_theme),
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(4.dp))
                ThemePickerRow(
                    selectedTheme = selectedTheme,
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_THEME_PICKER)
                )

                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.language),
                    style = MaterialTheme.typography.titleSmall
                )
                LanguageRow(
                    label = stringResource(R.string.language_system),
                    selected = language == "system"
                )
                LanguageRow(
                    label = stringResource(R.string.language_english),
                    selected = language == "en"
                )
                LanguageRow(
                    label = stringResource(R.string.language_hindi),
                    selected = language == "hi",
                    modifier = Modifier.demoTarget(targets, TARGET_LANGUAGE_HINDI)
                )
            }
        }
        finger.Draw()
    }
}

@Composable
private fun ThemeModeRow(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = {})
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LanguageRow(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = {})
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A compact colour-theme picker row showing the selected theme name and swatches. */
@Composable
private fun ThemePickerRow(selectedTheme: AppTheme, modifier: Modifier = Modifier) {
    val colors = selectedTheme.previewColors(dark = false)
    Row(
        modifier = modifier
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = MaterialTheme.shapes.small
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            colors.take(4).forEach { color ->
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(selectedTheme.labelRes),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
