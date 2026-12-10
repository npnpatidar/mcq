package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mcqapp.R

internal const val WHATS_NEW_PAGE_TAG = "whats_new_page"
internal const val WHATS_NEW_TITLE_TAG = "whats_new_title"

/** Stable test tag for a demo card's stage. */
internal fun whatsNewDemoStageTag(cardId: String): String = "whats_new_demo_stage_$cardId"

/** Stable test tag for a demo card's version label. */
internal fun whatsNewVersionTag(cardId: String): String = "whats_new_version_$cardId"

/**
 * The What's new page: release features grouped by area, each said in plain
 * language with a live demo playing underneath.
 *
 * Cards come from [demoSections] so new demos can be added in parallel (one demo
 * file + one per-demo string pair + one registry entry) without editing this
 * screen or other demos.
 *
 * Layout: vertical scroll between feature sections, horizontal paging between
 * demos inside a section. Each section fills the viewport height, and inside
 * it every demo plays in the one fixed stage — a single height (52% of the
 * viewport, clamped to 260–480 dp) computed once per screen and plumbed to
 * every card, measured exactly with no scaling — so the stage reads like a
 * genuine app screen rather than a small preview strip and no card can
 * shrink or grow another card's stage.
 *
 * The page is stateless — there is nothing to load, and each demo is a scene
 * the composable plays itself — so it takes only the way back, like the other
 * small helper screens under Settings.
 *
 * Each stage carries the written description instead of its scene's semantics:
 * the animation cannot be read, so TalkBack gets the words. Leaving the page
 * disposes the scenes and their scripts with it, which stops the loops.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhatsNewScreen(navController: NavController, modifier: Modifier = Modifier) {
    val sections = demoSections()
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
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val sectionHeight = maxHeight
            // The one stage height for every demo, computed once per screen
            // before any card is composed: 52% of the viewport height, clamped
            // to a readable range. The other ~48% is the reserve this layout
            // needs around the stage — section chrome (header row, pager dots,
            // padding, roughly 74 dp) plus the badge row, title and body of the
            // longest card (roughly 270 dp on a typical handset: a nine-line
            // body at 20 dp a line) — so stage plus texts fit inside the pager
            // instead of the stage shrinking per card to whatever the texts
            // left over. A larger fraction (the review sketched 62%) would
            // push the longest cards' stages past the pager bottom.
            val demoStageHeight = (maxHeight * 0.52f).coerceIn(260.dp, 480.dp)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(sections, key = { it.category.name }) { section ->
                    DemoCategorySection(
                        section = section,
                        demoStageHeight = demoStageHeight,
                        modifier = Modifier
                            .fillParentMaxWidth()
                            .height(sectionHeight)
                    )
                }
            }
        }
    }
}

@Composable
private fun DemoCategorySection(
    section: DemoSection,
    demoStageHeight: Dp,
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
            if (section.demos.size > 1) {
                Text(
                    text = "${pagerState.currentPage + 1}/${section.demos.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                demoStageHeight = demoStageHeight,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (section.demos.size > 1) {
            PagerDots(
                count = section.demos.size,
                selectedIndex = pagerState.currentPage,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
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
private fun DemoPage(card: DemoCardDef, demoStageHeight: Dp, modifier: Modifier = Modifier) {
    // Read here, outside the stage: the stage's own semantics are cleared, and
    // a description has to come from somewhere a screen reader can see.
    val demoDescription = stringResource(card.demoDescriptionRes)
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
            // The version label for the feature: a literal shipped version for
            // released features, or the current build for unreleased demos.
            Text(
                stringResource(R.string.version, card.versionLabel),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(whatsNewVersionTag(card.id))
            )
        }
        Text(
            stringResource(card.titleRes),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            stringResource(card.bodyRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(demoStageHeight)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .testTag(whatsNewDemoStageTag(card.id))
                .clearAndSetSemantics { contentDescription = demoDescription }
        ) {
            FixedSizeDemo(card)
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}

/**
 * A demo scene measured exactly at the fixed stage size.
 *
 * The stage box is bounded by construction (`fillMaxWidth` plus the one
 * `demoStageHeight` computed in `WhatsNewScreen`), so this wrapper measures
 * the scene with exact constraints at the stage's own size and places it at
 * the origin. There is no intrinsic query and no graphics layer: the scene
 * is drawn at the size the stage reports, at the app's own text size, so no
 * animation step, phase or locale can change a demo's drawn width or shrink
 * its text. A scrollable scene measured with this finite exact height is
 * legal — the scroll node itself measures its content unbounded inside, as
 * usual.
 *
 * ## The fixed-stage contract — one rule for all 52 scenes
 *
 * 1. **One stage size for every demo.** The height is the single
 *    `demoStageHeight` computed once per screen in `WhatsNewScreen` and
 *    plumbed through the section to every page; the width is the pager
 *    page's `fillMaxWidth`. No scene or card contributes to either.
 * 2. **Content taller than the stage scrolls inside the scene, opt-in per
 *    region.** A scene wraps exactly the region that scrolls on the real
 *    screen in the kit's scroll viewport (`Modifier.viewport(scroll)` in
 *    `DemoKit.kt`, driven by `scrollToTarget` before the finger re-reads its
 *    target), and keeps chrome outside that region — top bars, buttons,
 *    dialogs — fixed, as on the real screen. A real dialog's own list cap
 *    stays a legitimate sub-viewport bound inside the fixed stage. Content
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
