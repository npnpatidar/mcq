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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mcqapp.R

internal const val WHATS_NEW_PAGE_TAG = "whats_new_page"
internal const val WHATS_NEW_TITLE_TAG = "whats_new_title"

/**
 * The visible slice reserved for the card body below the stage when the one
 * stage height is computed: about two visible body lines. Longer body texts
 * scroll within their bounded area below the stage instead of shrinking the
 * stage — the accepted tradeoff for giving the stage nearly the whole screen.
 */
private val BODY_RESERVE = 56.dp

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
 * it every demo plays in the one fixed stage — a single height computed once
 * per screen as the viewport height minus the section chrome, the tallest
 * card's badge/title texts and [BODY_RESERVE], clamped to 280–1200 dp, and
 * plumbed to every card, measured exactly with no scaling — so the stage
 * fills the screen and reads like a genuine app screen rather than a small
 * preview strip, and no card can shrink or grow another card's stage. The
 * card body sits in a bounded scroll area below the stage, so longer texts
 * scroll there instead of the stage shrinking: the stage is never squeezed.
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
            // before any card is composed, from the measured worst case: every
            // card's badge row and title are measured at the page content
            // width (the viewport width minus the section's 16 dp horizontal
            // padding on each side) in the current locale and text styles, and
            // the tallest total wins. The body text is not measured: only
            // BODY_RESERVE (56 dp, about two visible body lines below the
            // stage) is reserved for it, and longer texts scroll within their
            // bounded area there. The stage then gets whatever viewport height
            // the section chrome, those tallest badge/title texts and
            // BODY_RESERVE leave, clamped to 280–1200 dp, so the stage fills
            // the screen instead of shrinking per card to whatever that card's
            // texts left over.
            //
            // The 280 dp floor only binds on tiny viewports, where badge/title
            // plus the floored stage still fit the pager and the weighted body
            // area below the stage absorbs the shortfall first (shrinking and
            // scrolling, see DemoPage) rather than this height being squeezed;
            // the same holds if the pager somehow cannot fit stage,
            // badge/title and the body reserve together in normal conditions.
            val density = LocalDensity.current
            val textMeasurer = rememberTextMeasurer()
            fun measureText(text: String, style: TextStyle, maxWidthPx: Int) =
                textMeasurer.measure(
                    AnnotatedString(text),
                    style,
                    constraints = Constraints(0, maxWidthPx.coerceAtLeast(0), 0, Int.MAX_VALUE)
                )
            fun heightDp(result: TextLayoutResult): Dp =
                with(density) { result.size.height.toDp() }
            val pageContentWidthPx =
                with(density) { (maxWidth - 32.dp).roundToPx() }.coerceAtLeast(0)
            val badgeStyle = MaterialTheme.typography.labelSmall
            val versionStyle = MaterialTheme.typography.labelMedium
            val cardTitleStyle =
                MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
            val headerStyle =
                MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            val badgeText = stringResource(R.string.whats_new_badge)
            val badgeResult = measureText(badgeText, badgeStyle, pageContentWidthPx)
            // The pill adds its 8 dp horizontal and 2 dp vertical padding.
            val badgePillHeight = heightDp(badgeResult) + 4.dp
            val badgePillWidthPx =
                badgeResult.size.width + with(density) { 16.dp.roundToPx() }
            var worstBadgeTitleHeight = 0.dp
            for (section in sections) {
                for (card in section.demos) {
                    // The version shares the badge row (8 dp gap after the
                    // pill), so it is measured in what is left of the width.
                    val versionMaxWidthPx = pageContentWidthPx - badgePillWidthPx -
                        with(density) { 8.dp.roundToPx() }
                    val versionHeight = heightDp(
                        measureText(
                            stringResource(R.string.version, card.versionLabel),
                            versionStyle,
                            versionMaxWidthPx
                        )
                    )
                    val badgeRowHeight = maxOf(badgePillHeight, versionHeight)
                    val titleHeight = heightDp(
                        measureText(stringResource(card.titleRes), cardTitleStyle, pageContentWidthPx)
                    )
                    // 40 dp is DemoPage's four 10 dp gaps (badge–title,
                    // title–stage, stage–body, body–spacer); 2 dp its spacer.
                    val badgeTitleHeight = badgeRowHeight + titleHeight + 40.dp + 2.dp
                    if (badgeTitleHeight > worstBadgeTitleHeight) {
                        worstBadgeTitleHeight = badgeTitleHeight
                    }
                }
            }
            var worstHeaderHeight = 0.dp
            for (section in sections) {
                val headerHeight = heightDp(
                    measureText(
                        stringResource(section.category.titleRes),
                        headerStyle,
                        pageContentWidthPx
                    )
                )
                if (headerHeight > worstHeaderHeight) worstHeaderHeight = headerHeight
            }
            // Section chrome from DemoCategorySection's own constants: 8 dp
            // vertical padding top and bottom, two 8 dp spacedBy gaps
            // (header–pager and pager–dots; the worst case, with dots) and
            // the dots row itself (2 dp top padding + the 8 dp largest dot),
            // plus the measured header row.
            val sectionChromeHeight = 16.dp + 16.dp + worstHeaderHeight + 10.dp
            val demoStageHeight = (maxHeight - sectionChromeHeight - worstBadgeTitleHeight - BODY_RESERVE).coerceIn(280.dp, 1200.dp)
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
        // The stage is unweighted, so it is measured at its full fixed height
        // first and can never be squeezed by the body below it. The formula
        // in WhatsNewScreen reserves the badge/title height above and
        // BODY_RESERVE for the body, so the pager height suffices for all of
        // them in normal conditions; if it somehow does not, the weighted
        // body area below absorbs the shortfall (shrinking and scrolling),
        // never the stage.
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
        // The body gets whatever height the fixed items above it leave (the
        // weight), inside a plain scroll box below the stage: this is screen
        // chrome below the stage, not a demo scene, so the kit's DemoScroll
        // (pinned to the *Demo.kt scene files) does not apply. Longer texts
        // scroll within this bounded area, whose visible slice in normal
        // conditions is BODY_RESERVE.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                stringResource(card.bodyRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
 *    `demoStageHeight` computed once per screen in `WhatsNewScreen` — the
 *    viewport height minus the section chrome, the tallest card's
 *    badge/title texts and `BODY_RESERVE`, clamped to 280–1200 dp — and
 *    plumbed through the section to every page, so the stage fills the
 *    screen; the width is the pager page's `fillMaxWidth`. No scene
 *    contributes to either, and in `DemoPage` the stage is unweighted with
 *    the card body in a bounded scroll area below it, so no card's texts
 *    can squeeze it either: the body below the stage scrolls in its
 *    bounded area and absorbs any shortfall, and the stage is never
 *    squeezed.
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
