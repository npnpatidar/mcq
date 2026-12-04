package com.mcqapp.ui.settings.whatsnew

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Study header overflow: the scope picker lives in it. */
private const val TARGET_MENU = "study-scope-menu"

/** The menu row that opens the scope picker. */
private const val TARGET_MENU_SCOPE = "study-scope-menu-item"

/** The "By tag" choice in the scope picker. */
private const val TARGET_BY_TAG = "study-scope-by-tag"

/** The Start studying action in the scope picker. */
private const val TARGET_START = "study-scope-start"

private enum class DemoScopeChoice { WHOLE, TAG, MISTAKES, BOOKMARKS }

/**
 * The study-scope feature, played as a scene a script loops through. The scene
 * follows what a learner really does in Study: the overflow menu holds "Study
 * scope", which opens the scope picker; from there the learner can narrow the
 * sitting to wrong answers, a tag, or bookmarked cards, then start studying.
 *
 * This pass shows the by-tag path with a real sample tag: open the menu, open
 * the scope picker, choose "By tag", pick "states-of-matter", and tap "Start
 * studying". The end frame rests on the picker with that selection ready, so
 * the choice is visible without inventing a navigation result.
 *
 * Everything is drawn from the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun StudyScopeDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var menuOpen by remember { mutableStateOf(false) }
    var dialogOpen by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf(DemoScopeChoice.WHOLE) }
    var selectedTag by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            menuOpen = false
            dialogOpen = true
            choice = DemoScopeChoice.TAG
            selectedTag = true
            finger.hide()
        },
        script = {
            menuOpen = false
            dialogOpen = false
            choice = DemoScopeChoice.WHOLE
            selectedTag = false
            finger.hide()
            delay(700)
            // 1. Open the Study overflow menu.
            finger.show(targets.center(TARGET_MENU) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            menuOpen = true
            delay(900)
            // 2. Open the Study scope picker.
            finger.moveTo(targets.center(TARGET_MENU_SCOPE))
            finger.tap()
            menuOpen = false
            dialogOpen = true
            delay(900)
            // 3. Narrow the sitting to a tag.
            finger.moveTo(targets.center(TARGET_BY_TAG))
            finger.tap()
            choice = DemoScopeChoice.TAG
            delay(700)
            // 4. Pick the sample tag, then start studying.
            val tagCenter = targets.center("study-scope-tag")
            if (tagCenter != Offset.Zero) {
                finger.moveTo(tagCenter)
                finger.tap()
                selectedTag = true
                delay(700)
            } else {
                selectedTag = true
                delay(400)
            }
            finger.moveTo(targets.center(TARGET_START))
            finger.tap()
            delay(1200)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.demo_study_scope_paper_name),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .demoTarget(targets, TARGET_MENU),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.suspend_card_actions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        stringResource(R.string.demo_study_scope_card_question),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.demo_study_scope_card_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (menuOpen) {
            Card(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 40.dp, end = 4.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(
                        stringResource(R.string.of_study_scope),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .demoTarget(targets, TARGET_MENU_SCOPE)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                    Text(
                        stringResource(R.string.suspend_action_suspend),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }

        if (dialogOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.extraLarge,
                    tonalElevation = 6.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .padding(14.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            stringResource(R.string.of_study_scope),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ScopeChoiceChip(
                                label = stringResource(R.string.of_scope_whole),
                                selected = choice == DemoScopeChoice.WHOLE,
                                modifier = Modifier.weight(1f)
                            )
                            ScopeChoiceChip(
                                label = stringResource(R.string.of_scope_mistakes),
                                selected = choice == DemoScopeChoice.MISTAKES,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ScopeChoiceChip(
                                label = stringResource(R.string.of_scope_tag_choice),
                                selected = choice == DemoScopeChoice.TAG,
                                modifier = Modifier
                                    .weight(1f)
                                    .demoTarget(targets, TARGET_BY_TAG)
                            )
                            ScopeChoiceChip(
                                label = stringResource(R.string.of_scope_bookmarks),
                                selected = choice == DemoScopeChoice.BOOKMARKS,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (choice == DemoScopeChoice.TAG) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.of_scope_pick_tag),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(Modifier.height(4.dp))
                            FilterChip(
                                selected = selectedTag,
                                onClick = {},
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.name_count_line,
                                            stringResource(R.string.demo_study_scope_tag_name),
                                            1
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.demoTarget(targets, "study-scope-tag")
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = {}) {
                                Text(stringResource(R.string.cancel))
                            }
                            TextButton(
                                onClick = {},
                                modifier = Modifier.demoTarget(targets, TARGET_START)
                            ) {
                                Text(stringResource(R.string.of_scope_start))
                            }
                        }
                    }
                }
            }
        }

        finger.Draw()
    }
}

/** A non-interactive scope choice chip, drawn like the real picker. */
@Composable
private fun ScopeChoiceChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = selected,
        onClick = {},
        label = {
            Text(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        modifier = modifier
    )
}
