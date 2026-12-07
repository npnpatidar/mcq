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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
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
 * demos inside a section. Each demo page is full-screen height so the stage
 * reads like a genuine app screen rather than a small preview strip.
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
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(sections, key = { it.category.name }) { section ->
                    DemoCategorySection(
                        section = section,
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
private fun DemoCategorySection(section: DemoSection, modifier: Modifier = Modifier) {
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
private fun DemoPage(card: DemoCardDef, modifier: Modifier = Modifier) {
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
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .testTag(whatsNewDemoStageTag(card.id))
                .clearAndSetSemantics { contentDescription = demoDescription }
        ) {
            FittedDemo(card)
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}

/**
 * A demo scene fitted inside the stage.
 *
 * The scene is measured at the stage's width with the finite height it
 * reports intrinsically at that width, so it reports the height it actually
 * needs: roots wrap their content instead of expanding to an arbitrary
 * bound, and weighted sections report their natural content height instead
 * of claiming the stage's leftover space. The bound must stay finite — a
 * scrollable scene's own node throws when its parent measures it with an
 * unbounded max height
 * (`CheckScrollableContainerConstraints` in Compose Foundation 1.12.1: "Vertically
 * scrollable component was measured with an infinity maximum height
 * constraints, which is disallowed"), even though the scroll modifier itself
 * measures its content unbounded. An intrinsic height of zero or the
 * unbounded sentinel falls back to the stage height, which is finite for
 * this stage. The intrinsic query is a query and not a second measure:
 * "Asking for intrinsics measurements doesn't measure the children twice.
 * Children are queried for their intrinsic measurements before they're
 * measured, and then based on that information, the parent calculates the
 * constraints to measure their children with."
 * (https://developer.android.com/develop/ui/compose/layouts/intrinsic-measurements)
 *
 * ## The height contract — one rule for all 52 scenes
 *
 * 1. **The stage shows the whole scene, scaled to fit it.** The measure
 *    bound is the scene's own finite intrinsic height, with no cap at the
 *    stage height, and `scale = minOf(1f, widthScale, heightScale)` below
 *    then shrinks the whole scene about the top-start corner until it fits.
 *    Nothing is clipped: a scene whose content is taller than the stage is
 *    drawn smaller, not cut. Capping the bound at the stage height instead
 *    measured the scene at the viewport height while its content stayed
 *    taller, and the stage's own clip then cut the bottom off the scene —
 *    that cap is gone, so the scene is what is scaled, not what is hidden.
 *    A scene that scrolls an inner block hands the intrinsic query its full
 *    scroll height (`Modifier.verticalScroll` forwards its intrinsic
 *    measurements to its content — `ScrollNode.maxIntrinsicHeight` in
 *    Compose Foundation, and no parent bound caps an intrinsic query), so
 *    that scene shrinks with everything else: which is why a scrolling
 *    scene's content is trimmed to read at a reasonable scale (point 2).
 * 2. **A scene's content must fit the stage, so the scale stays near 1.**
 *    Content that reads at the app's own size is content that fits the
 *    stage. A real screen with more rows than the stage holds is drawn as a
 *    height-bounded viewport — the `verticalScroll` sits inside
 *    `Modifier.weight(1f)`, `heightIn` or `height` — so the fit measures
 *    that viewport's content and the script can scroll it;
 *    `WhatsNewDemoParityTest.aSceneThatScrollsDrawsAHeightBoundedViewport`
 *    pins that idiom per scene. A viewport bound is not a cap on the fit:
 *    the intrinsic query still returns the scroll height inside it, so the
 *    scene scales to the stage and the viewport keeps the top of the list
 *    on screen. Where the feature needs no list, the scene cuts its content
 *    until it fits and drops the scroll entirely.
 * 3. **The scale never goes above 1.** `minOf(1f, widthScale, heightScale)`
 *    about the top-start corner still handles a scene that measures wider
 *    than the stage, and the zero-size guards still keep it safe. Fitting
 *    only scales the drawing: the stage keeps its clip and background, and
 *    [DemoTargets] undoes the scale for the finger.
 */
@Composable
private fun FittedDemo(card: DemoCardDef) {
    Layout(
        content = { card.demo(true, Modifier.fillMaxSize()) },
        modifier = Modifier.fillMaxSize()
    ) { measurables, constraints ->
        val stageWidth = constraints.maxWidth
        val stageHeight = constraints.maxHeight
        val placeables = measurables.map { measurable ->
            val intrinsicHeight = measurable.maxIntrinsicHeight(stageWidth)
            // The height contract, point 1: the measure bound is the scene's
            // own finite intrinsic height, so the whole scene is measured and
            // then scaled down to fit the stage. A scene that scrolls hands
            // the intrinsic query its full scroll height here, so it is the
            // scene's content that must be trimmed — see point 2. A zero or
            // unbounded-sentinel intrinsic falls back to the stage height.
            val measuredHeight = when {
                intrinsicHeight > 0 && intrinsicHeight < Int.MAX_VALUE -> intrinsicHeight
                else -> stageHeight
            }
            measurable.measure(
                Constraints(
                    minWidth = 0,
                    maxWidth = stageWidth,
                    minHeight = 0,
                    maxHeight = measuredHeight
                )
            )
        }
        val childWidth = placeables.maxOfOrNull { it.width } ?: 0
        val childHeight = placeables.maxOfOrNull { it.height } ?: 0
        val widthScale = if (constraints.hasBoundedWidth && stageWidth > 0 && childWidth > 0) {
            stageWidth.toFloat() / childWidth
        } else {
            1f
        }
        val heightScale = if (constraints.hasBoundedHeight && stageHeight > 0 && childHeight > 0) {
            stageHeight.toFloat() / childHeight
        } else {
            1f
        }
        // The height ratio can now be below 1: the bound is the scene's own
        // intrinsic height, which a scene taller than the stage exceeds. It is
        // kept inside minOf as the guard, and for a scene that measures narrower
        // or shorter than the stage, where the width ratio still scales — so the
        // layer maths below stays exactly as it was and
        // theFingerTargetsUndoTheStageScale still holds.
        val scale = minOf(1f, widthScale, heightScale)
        layout(
            width = if (constraints.hasBoundedWidth) stageWidth else childWidth,
            height = if (constraints.hasBoundedHeight) stageHeight else childHeight
        ) {
            placeables.forEach { placeable ->
                placeable.placeWithLayer(0, 0) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}
