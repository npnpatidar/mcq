package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The menu button in the Library top bar. */
private const val TARGET_MENU = "menu"
/** The Import action at the bottom of the drawer. */
private const val TARGET_IMPORT_DRAWER = "importDrawer"
/** The Import button at the bottom of the preview screen. */
private const val TARGET_IMPORT = "import"

/**
 * The import flow, played as a scene a script loops through.
 *
 * From the main Library screen, the learner opens the menu, taps Import, picks a
 * file, and lands on the import preview screen. The preview shows the paper
 * details, a large-bank notice, and the rows that will be imported with their
 * counts and badges, so they know what will happen before anything is added.
 * Tapping Import adds the new questions and shows the completion report. Backup
 * ZIP files are not imported from this screen. No real file picker runs in this
 * demo.
 *
 * The scene uses the same strings the real screens use for their labels, notice,
 * badges, and report lines, drawn with the app's theme tokens so it reads in
 * light and dark, at every text size and in both languages. The stage it sits in
 * clears the semantics and carries the written description instead, because an
 * animation cannot be read.
 */
@Composable
internal fun ImportPreviewDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var drawerOpen by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var reportOpen by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the import finished and the report is shown.
            drawerOpen = false
            showPreview = true
            importing = false
            reportOpen = true
            finger.hide()
        },
        script = {
            drawerOpen = false
            showPreview = false
            importing = false
            reportOpen = false
            finger.hide()
            delay(700)
            // 1. The main Library screen is visible.
            finger.show(targets.center(TARGET_MENU) + Offset(0f, 140f))
            delay(500)
            // 2. Open the menu.
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            drawerOpen = true
            delay(800)
            // 3. Tap Import in the drawer.
            finger.moveTo(targets.center(TARGET_IMPORT_DRAWER))
            finger.tap()
            drawerOpen = false
            delay(350)
            // 4. A file is picked and the preview screen opens.
            showPreview = true
            delay(900)
            // 5. Review the preview, then tap Import.
            finger.moveTo(targets.center(TARGET_IMPORT))
            delay(350)
            finger.tap()
            importing = true
            delay(700)
            // 6. The import completes and the report opens.
            importing = false
            reportOpen = true
            delay(2200)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (!showPreview) {
            LibraryFakeScreen(targets = targets)
            if (drawerOpen) {
                DrawerFakeOverlay(targets = targets)
            }
        } else {
            ImportPreviewFakeScreen(
                targets = targets,
                importing = importing
            )
            if (reportOpen) {
                ReportOverlay()
            }
        }
        finger.Draw()
    }
}

/** A compact stand-in for the main Library screen. */
@Composable
private fun LibraryFakeScreen(targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top bar, like the real Library screen.
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.demoTarget(targets, TARGET_MENU).size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.List,
                        contentDescription = stringResource(R.string.open_menu)
                    )
                }
                Text(
                    text = stringResource(R.string.mcq_app),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.library_more_actions)
                    )
                }
            }
        }
        HorizontalDivider()

        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            // A paper card, so the screen reads as the real library.
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.demo_import_preview_library_paper_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.demo_import_preview_library_paper_meta),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.study),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.start_test),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.demo_import_preview_library_paper_name_two),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.demo_import_preview_library_paper_meta_two),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** The drawer overlay, showing the Import entry point like the real app. */
@Composable
private fun DrawerFakeOverlay(targets: DemoTargets) {
    Row(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.78f),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            shadowElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Text(
                    text = stringResource(R.string.menu),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(16.dp)
                )
                HorizontalDivider()
                DrawerRow(icon = { Icon(Icons.Default.History, contentDescription = null) }, label = stringResource(R.string.history))
                DrawerRow(icon = { Icon(Icons.Default.QueryStats, contentDescription = null) }, label = stringResource(R.string.stats))
                DrawerRow(icon = { Icon(Icons.Default.Settings, contentDescription = null) }, label = stringResource(R.string.settings))
                Spacer(Modifier.weight(1f))
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Button(
                        onClick = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_IMPORT_DRAWER)
                    ) {
                        Icon(
                            Icons.Default.FileUpload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.import_questions))
                    }
                }
            }
        }
        // Scrim over the rest of the library.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
        )
    }
}

@Composable
private fun DrawerRow(icon: @Composable () -> Unit, label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** The import preview screen, laid out like the real Import screen. */
@Composable
private fun ImportPreviewFakeScreen(targets: DemoTargets, importing: Boolean) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top bar, like the real Import screen.
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = stringResource(R.string.import_questions),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        HorizontalDivider()

        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = stringResource(R.string.paper_details),
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = stringResource(R.string.demo_import_preview_paper_name),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.paper_title)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = stringResource(R.string.demo_import_preview_description),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.description_optional)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = "30",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.duration_min)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = "0.25",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.negative_marking)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = stringResource(R.string.demo_import_preview_category_name),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.category_name_for_all_questions)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = stringResource(R.string.import_large_bank_notice, 20, 240),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = pluralStringResource(R.plurals.import_preview_new_count, 1, 1),
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(4.dp))
            PreviewRow(
                label = stringResource(R.string.demo_import_preview_question_new),
                value = stringResource(R.string.demo_import_preview_option_new),
                badges = emptyList(),
                dimmed = false
            )

            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.import_preview_duplicate_count, 1),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(R.string.matched_by_question_text_options),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            PreviewRow(
                label = stringResource(R.string.demo_import_preview_question_duplicate),
                value = null,
                badges = listOf(
                    R.string.r2_import_badge_flashcard,
                    R.string.r2_import_badge_duplicate
                ),
                dimmed = true
            )

            Spacer(Modifier.weight(1f))
            Button(
                onClick = {},
                enabled = !importing,
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_IMPORT)
            ) {
                Text(
                    text = if (importing) {
                        stringResource(R.string.demo_import_preview_button_importing)
                    } else {
                        stringResource(R.string.demo_import_preview_button_label)
                    }
                )
            }
        }
    }
}

/** The completion report shown after the import finishes. */
@Composable
private fun ReportOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
    )
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.import_complete),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = pluralStringResource(R.plurals.followup_import_new_questions, 1, 1),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = pluralStringResource(R.plurals.followup_import_duplicate_questions, 1, 1),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {}) {
                        Text(stringResource(R.string.ok))
                    }
                }
            }
        }
    }
}

/** One question row in the preview, with its badges. */
@Composable
private fun PreviewRow(
    label: String,
    value: String?,
    badges: List<Int>,
    dimmed: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth().alpha(if (dimmed) 0.55f else 1f),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (badges.isNotEmpty()) {
                    badges.forEach { badge ->
                        Text(
                            text = stringResource(badge),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.remove_question),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp).size(18.dp)
                )
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = stringResource(R.string.edit_question),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp).size(18.dp)
                )
            }
            if (value != null) {
                Spacer(Modifier.height(4.dp))
                Row {
                    Text(
                        text = "✓",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(18.dp),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
