package com.mcqapp.ui.settings.whatsnew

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Add block button that opens the block menu. */
private const val TARGET_ADD_BLOCK = "add-block"

/** The Image option inside the block menu. */
private const val TARGET_IMAGE_OPTION = "image-option"

/** The Pick button on the inserted image block (opens the device gallery in the real editor). */
private const val TARGET_PICK = "pick-image"

/**
 * The image-pick flow in the main question editor, played as a scene.
 *
 * It starts on the real editor screen (top bar, category, question, block
 * list) so the learner sees where image insert lives. The finger opens the
 * Add block menu, chooses Image to attach an image block, then taps Pick on
 * that block. The real system gallery picker is device-dependent, so the demo
 * never launches it; instead the chosen image is shown as an attached preview.
 *
 * The block menu is drawn as a popup card under the Add block button, exactly
 * where the editor opens it, so it never pushes the form down and the scene
 * keeps the stage height. The top bar carries only Back, the queue position
 * and Prev/Next: the real editor's top bar has no Save or Delete icons.
 *
 * The editor chrome and the image block use the same strings the real editor
 * uses (question, block label, Add block, Image, Image URL, Pick) drawn with
 * the app's theme tokens, so it reads in light and dark, at every text size
 * and in both languages. The stage clears semantics and carries the written
 * description instead, because an animation cannot be read.
 */
@Composable
internal fun ImagePickDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var menuOpen by remember { mutableStateOf(false) }
    var imageBlockAdded by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(false) }
    // Where the scene root and the Add block button sit in root coordinates, so
    // the menu can be anchored to the button instead of pushed in by a reserve
    // spacer: the button moves with the locale and the text size, and a fixed
    // offset would leave the menu floating away from it.
    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var rootWidth by remember { mutableIntStateOf(0) }
    var addButtonBounds by remember { mutableStateOf(Rect.Zero) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the image block is attached and the picked
            // image preview is visible on the editor screen.
            menuOpen = false
            imageBlockAdded = true
            picked = true
            finger.hide()
        },
        script = {
            menuOpen = false
            imageBlockAdded = false
            picked = false
            finger.hide()
            delay(700)

            // 1. Start on the editor screen, then move to Add block.
            finger.show(targets.center(TARGET_ADD_BLOCK) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_ADD_BLOCK))
            delay(350)

            // 2. Tap Add block to open the block menu.
            finger.tap()
            menuOpen = true
            delay(900)

            // 3. Move to the Image option in the menu.
            finger.moveTo(targets.center(TARGET_IMAGE_OPTION))
            delay(350)

            // 4. Choose Image. The menu closes and an image block is attached.
            finger.tap()
            menuOpen = false
            imageBlockAdded = true
            delay(900)

            // 5. Move to the Pick button on the image block.
            finger.moveTo(targets.center(TARGET_PICK))
            delay(350)

            // 6. Tap Pick. An image is chosen (gallery not shown) and its
            // preview appears below the field.
            finger.tap()
            picked = true
            delay(1700)
            finger.hide()
            delay(600)
        }
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .demoRoot(targets)
            .onGloballyPositioned {
                rootBounds = it.boundsInRoot()
                rootWidth = it.size.width
            }
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                EditorTopBar()
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    // Category field, like the real editor.
                    OutlinedTextField(
                        value = stringResource(R.string.demo_image_pick_category),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.category)) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodySmall
                    )

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.question),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))

                    // Block 1: the question text, with real block controls.
                    BlockRow(
                        label = stringResource(R.string.block_label, 1, stringResource(R.string.text)),
                        showMoveUp = false,
                        showMoveDown = imageBlockAdded
                    ) {
                        OutlinedTextField(
                            value = stringResource(R.string.demo_image_pick_question_text),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.text)) },
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = MaterialTheme.typography.bodySmall,
                            minLines = 2
                        )
                    }

                    if (imageBlockAdded) {
                        Spacer(Modifier.height(8.dp))
                        // Block 2: the attached image block with the real Pick
                        // control and the resulting preview.
                        BlockRow(
                            label = stringResource(R.string.block_label, 2, stringResource(R.string.image)),
                            showMoveUp = true,
                            showMoveDown = false
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    // The real field holds the encoded image as
                                    // a data URI, not a file name.
                                    value = if (picked) {
                                        stringResource(R.string.demo_image_pick_sample_name)
                                    } else {
                                        ""
                                    },
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.image_url)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    textStyle = MaterialTheme.typography.bodySmall
                                )
                                OutlinedButton(
                                    onClick = {},
                                    modifier = Modifier.demoTarget(targets, TARGET_PICK)
                                ) {
                                    Text(stringResource(R.string.pick))
                                }
                            }
                            if (picked) {
                                Spacer(Modifier.height(8.dp))
                                // A bordered frame where the picked image goes:
                                // the real block draws it with QuestionImage.
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            shape = MaterialTheme.shapes.small
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.demo_image_pick_preview_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // The editor's real "Add block" button, last in the form.
                    OutlinedButton(
                        onClick = {},
                        modifier = Modifier
                            .demoTarget(targets, TARGET_ADD_BLOCK)
                            .onGloballyPositioned { addButtonBounds = it.boundsInRoot() }
                    ) {
                        Text(stringResource(R.string.add_block))
                    }
                    // No reserve spacer: a popup covers the content above its
                    // anchor, it does not push the form down. The scene keeps
                    // one natural height with the menu open, so the stage does
                    // not rescale when the menu appears.
                }
            }
        }

        // The block menu as a popup card above the Add block button, anchored
        // to the button by measured bounds (the same arithmetic
        // Modifier.demoRoot uses for the finger): the menu's bottom is the
        // button's top, so the button stays visible and the menu never runs
        // past the bottom of the stage.
        if (menuOpen && addButtonBounds != Rect.Zero) {
            val scale = if (rootWidth > 0 && rootBounds.width > 0f) {
                rootBounds.width / rootWidth
            } else {
                1f
            }
            val aboveButtonPx = (rootBounds.bottom - addButtonBounds.top) / scale
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        bottom = with(LocalDensity.current) { aboveButtonPx.toDp() }
                    )
            ) {
                AddBlockMenuCard(targets = targets)
            }
        }

        finger.Draw()
    }
}

/** A compact top app bar that mirrors the real question editor chrome. */
@Composable
private fun EditorTopBar() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.back),
            modifier = Modifier.padding(10.dp).size(22.dp),
            tint = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.edit_question_title),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.editor_queue_position, 1, 3),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.prev),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Text(
            text = stringResource(R.string.next),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        // Save and Delete are not top-bar actions in the real editor.
    }
}

/**
 * One editor block row with the real control layout: a label on the left and
 * move up / move down / delete icons on the right, followed by the block body.
 */
@Composable
private fun BlockRow(
    label: String,
    showMoveUp: Boolean,
    showMoveDown: Boolean,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = null,
                modifier = Modifier.padding(6.dp).size(18.dp),
                tint = if (showMoveUp) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            )
            Icon(
                imageVector = Icons.Default.ArrowDownward,
                contentDescription = null,
                modifier = Modifier.padding(6.dp).size(18.dp),
                tint = if (showMoveDown) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            )
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                modifier = Modifier.padding(6.dp).size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        content()
    }
}

/**
 * The block menu, mirroring the editor's Add block menu. It lists the real
 * options; Image is the one the script selects.
 */
@Composable
private fun AddBlockMenuCard(targets: DemoTargets) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            MenuOptionRow(label = stringResource(R.string.text))
            MenuOptionRow(
                label = stringResource(R.string.image),
                modifier = Modifier.demoTarget(targets, TARGET_IMAGE_OPTION)
            )
            MenuOptionRow(label = stringResource(R.string.table))
            MenuOptionRow(label = stringResource(R.string.formula))
            MenuOptionRow(label = stringResource(R.string.chem_editor_block_label))
        }
    }
}

/** A single row in the block menu. */
@Composable
private fun MenuOptionRow(label: String, modifier: Modifier = Modifier) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}