package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavController
import com.mcqapp.R

internal const val WHATS_NEW_PAGE_TAG = "whats_new_page"
internal const val WHATS_NEW_TITLE_TAG = "whats_new_title"

/** Stable test tag for a demo card's stage. */
internal fun whatsNewDemoStageTag(cardId: String): String = "whats_new_demo_stage_$cardId"

/** Stable test tag for a demo card's version label. */
internal fun whatsNewVersionTag(cardId: String): String = "whats_new_version_$cardId"

/** Stable test tag for a demo card's tappable title. */
internal fun whatsNewDemoTitleTag(cardId: String): String = "whats_new_demo_title_$cardId"

/** Stable test tag for the title of a demo card's description dialog. */
internal fun whatsNewDescriptionTitleTag(cardId: String): String = "whats_new_description_title_$cardId"

/** Stable test tag for the Close button of a demo card's description dialog. */
internal fun whatsNewDescriptionCloseTag(cardId: String): String = "whats_new_description_close_$cardId"

/**
 * The What's new page: release features grouped by area, each said in plain
 * language with a live demo playing underneath.
 *
 * Cards come from [demoSections] so new demos can be added in parallel (one demo
 * file + one per-demo string pair + one registry entry) without editing this
 * screen or other demos.
 *
 * Layout: vertical snap paging between feature sections, horizontal paging
 * between demos inside a section. One section is one vertical pager page and
 * fills that page, so a vertical swipe settles on a whole section — the page
 * never rests half on one section and half on the next. Inside a section the
 * demo stage takes all the height left in the horizontal pager page after the
 * section header and the card's one-row strip (badge pill, version and
 * single-line title side by side): the stage is the weighted child of the
 * horizontal pager page, at the page's full width, measured exactly with no
 * scaling — so the stage fills the whole screen below the title and reads
 * like a genuine app screen rather than a small preview strip.
 *
 * The card's written description ([DemoCardDef.bodyRes]) is not on the page:
 * tapping the demo title opens it in a popup dialog. The title is a button
 * whose spoken action names that, and the badge and version stay plain text.
 *
 * The page holds nothing to load, and each demo is a scene the composable
 * plays itself — so it takes only the way back, like the other small helper
 * screens under Settings.
 *
 * Each stage carries the written description instead of its scene's semantics:
 * the animation cannot be read, so TalkBack gets the words. Leaving the page
 * disposes the scenes and their scripts with it, which stops the loops.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhatsNewScreen(navController: NavController, modifier: Modifier = Modifier) {
    val sections = demoSections()
    val sectionPagerState = rememberPagerState(pageCount = { sections.size })
    Scaffold(
        modifier = modifier.testTag(WHATS_NEW_PAGE_TAG),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.whats_new_title),
                        // Tagged, not searched for by text: the Settings row that
                        // opens this page carries the same words, and both screens
                        // are composed while this one is on top.
                        modifier = Modifier.testTag(WHATS_NEW_TITLE_TAG)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = dropUnlessResumed { navController.popBackStack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        // One feature section per vertical pager page: the pager fills the
        // area below the top bar (the Scaffold padding, applied once), each
        // page fills the pager, and the snap fling settles on a whole page,
        // so the page never rests half on two sections. Inside a section the
        // horizontal pager page gives its remaining height to the weighted
        // stage (see DemoPage), so no stage height is measured or plumbed
        // here either: pager height minus the section header and the title
        // strip is the stage, at the pager page's full width.
        VerticalPager(
            state = sectionPagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) { page ->
            DemoCategorySection(
                section = sections[page],
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun DemoCategorySection(
    section: DemoSection,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(pageCount = { section.demos.size })
    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(section.category.titleRes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            // The page count and the dots share the header row's right side,
            // so the section column is only this row and the pager — one
            // 8 dp gap, no row below the pager.
            if (section.demos.size > 1) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1}/${section.demos.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PagerDots(
                        count = section.demos.size,
                        selectedIndex = pagerState.currentPage
                    )
                }
            }
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            pageSpacing = 12.dp
        ) { page ->
            DemoPage(
                card = section.demos[page],
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun PagerDots(count: Int, selectedIndex: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(if (selected) 8.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    )
            )
        }
    }
}

@Composable
private fun DemoPage(card: DemoCardDef, modifier: Modifier = Modifier) {
    // Read here, outside the stage: the stage's own semantics are cleared, and
    // a description has to come from somewhere a screen reader can see.
    val demoDescription = stringResource(card.demoDescriptionRes)
    val showDescriptionLabel = stringResource(R.string.whats_new_show_description)
    // The description dialog's state is saveable and keyed by the card, so a
    // rotation keeps it and a pager page reused for another card does not
    // resurrect it under the wrong demo. Only this page's dialog is composed.
    var showDescription by rememberSaveable(card.id) { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // The "new" pill, in the app's own pill shape and the theme's
            // tokens, so it follows the palette the learner picked.
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    stringResource(R.string.whats_new_badge),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            // The version label for the feature: every card carries the current
            // build's version, so it always matches the running app.
            Text(
                stringResource(R.string.version, card.versionLabel),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(whatsNewVersionTag(card.id))
            )
            // The card title shares the strip row, single-line with ellipsis
            // in the width the pill and version leave, so the strip costs
            // one row instead of a badge row plus a title row. Tapping it
            // opens the popup with this demo's description: the title is a
            // button with a spoken action label and a 48 dp minimum touch
            // target, so the only way to the description is announced.
            Text(
                text = stringResource(card.titleRes),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable(
                        onClickLabel = showDescriptionLabel,
                        role = Role.Button
                    ) { showDescription = true }
                    .padding(vertical = 6.dp)
                    .testTag(whatsNewDemoTitleTag(card.id))
            )
        }
        // The stage is the weighted child: it takes all the pager page's
        // height the strip above leaves, at the page's full width, measured
        // exactly through FixedSizeDemo. The pager height is bounded (the
        // section is one vertical pager page tall and gives the horizontal
        // pager the remaining height by weight), so the stage's height is
        // finite on every card.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .testTag(whatsNewDemoStageTag(card.id))
                .clearAndSetSemantics { contentDescription = demoDescription }
        ) {
            FixedSizeDemo(card)
        }
    }
    if (showDescription) {
        AlertDialog(
            onDismissRequest = { showDescription = false },
            title = {
                Text(
                    stringResource(card.titleRes),
                    modifier = Modifier.testTag(whatsNewDescriptionTitleTag(card.id))
                )
            },
            text = {
                // The description lives only here, never on the page: a long
                // body scrolls inside this bounded area instead of taking
                // height from the stage.
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        stringResource(card.bodyRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showDescription = false },
                    modifier = Modifier.testTag(whatsNewDescriptionCloseTag(card.id))
                ) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
}

/**
 * A demo scene measured exactly at the stage size.
 *
 * The stage box is bounded by construction (`fillMaxWidth` plus the weighted
 * height in `DemoPage`, inside the pager's bounded height), so this wrapper
 * measures the scene with exact constraints at the stage's own size and
 * places it at the origin. There is no intrinsic query and no graphics
 * layer: the scene is drawn at the size the stage reports, at the app's own
 * text size, so no animation step, phase or locale can change a demo's
 * drawn width or shrink its text. A scrollable scene measured with this
 * finite exact height is legal — the scroll node itself measures its
 * content unbounded inside, as usual.
 *
 * ## The stage contract — one rule for all 52 scenes
 *
 * 1. **The stage fills the pager page.** The height is the horizontal pager
 *    height minus the section header and the card's one-row strip (badge
 *    pill, version and single-line title): in `DemoPage` the stage is the
 *    weighted child, so it gets exactly that remainder, and the width is the
 *    pager page's `fillMaxWidth`. No scene contributes to either, and no
 *    stage height is measured or plumbed through the page: the description
 *    text is not on the page at all — it is in the dialog that tapping the
 *    title opens — so no card's body can take height from the stage. The
 *    weighted height is always bounded because the pager height is: the
 *    section is one vertical pager page tall (one section per page, snapped,
 *    never resting half on the next section) and the horizontal pager is its
 *    weighted child.
 * 2. **Content taller than the stage scrolls inside the scene, opt-in per
 *    region.** A scene wraps exactly the region that scrolls on the real
 *    screen in the kit's scroll viewport (`Modifier.viewport(scroll)` in
 *    `DemoKit.kt`, driven by `scrollToTarget` before the finger re-reads its
 *    target), and keeps chrome outside that region — top bars, buttons,
 *    dialogs — fixed, as on the real screen. A real dialog's own list cap
 *    stays a legitimate sub-viewport bound inside the stage. Content
 *    that does not fit must scroll in its real region or be trimmed with
 *    the trim documented in the scene; undocumented overflow clips
 *    visibly (audit-forcing).
 */
@Composable
private fun FixedSizeDemo(card: DemoCardDef) {
    Layout(
        content = { card.demo(true, Modifier.fillMaxSize()) },
        modifier = Modifier.fillMaxSize()
    ) { measurables, constraints ->
        val stageWidth = constraints.maxWidth
        val stageHeight = constraints.maxHeight
        val placeables = measurables.map { measurable ->
            measurable.measure(Constraints(stageWidth, stageWidth, stageHeight, stageHeight))
        }
        layout(stageWidth, stageHeight) {
            placeables.forEach { placeable ->
                placeable.place(0, 0)
            }
        }
    }
}
