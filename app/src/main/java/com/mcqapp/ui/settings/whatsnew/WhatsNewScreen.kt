package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mcqapp.R

internal const val WHATS_NEW_PAGE_TAG = "whats_new_page"
internal const val WHATS_NEW_TITLE_TAG = "whats_new_title"

/**
 * The fixed height of the card body strip below the stage: about two visible
 * body lines; longer copy scrolls in the strip. It is a fixed-height child,
 * never a weighted leftover, so it cannot shrink — and cannot squeeze the
 * stage — on any card.
 */
private val BODY_STRIP_HEIGHT = 48.dp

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
 * card's compact one-row strip (badge pill, version and single-line title
 * side by side), the fixed [BODY_STRIP_HEIGHT] body strip and the two 10 dp
 * gaps DemoPage leaves between its strip, stage and body, clamped to
 * 280–1400 dp, and plumbed to every card, measured exactly with no scaling
 * — so the stage fills the screen and reads like a genuine app screen
 * rather than a small preview strip, and no card can shrink or grow another
 * card's stage. The card body sits in its fixed-height scroll strip below
 * the stage, so longer texts scroll there instead of the stage shrinking:
 * the stage is never squeezed. Fixed-height children cannot squeeze, so
 * below about a 440 dp viewport — where the 280 dp floor binds — the fixed
 * strip, stage and body strip together overflow the pager and clip at its
 * bottom; that cosmetic floor case is accepted rather than reintroducing
 * per-card variance in the stage height.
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
            // card's compact strip — badge pill, version and single-line title
            // side by side in one row — is measured at the page content width
            // (the viewport width minus the section's 16 dp horizontal
            // padding on each side) in the current locale and text styles,
            // and the tallest one-row strip wins. The body text is not
            // measured: only the fixed BODY_STRIP_HEIGHT (48 dp, about two
            // visible body lines below the stage) is reserved for it, and
            // longer texts scroll within that fixed strip. The stage then
            // gets whatever viewport height the section chrome, that tallest
            // compact strip, BODY_STRIP_HEIGHT and DemoPage's two remaining
            // 10 dp gaps (strip–stage, stage–body; 20 dp in the formula)
            // leave, clamped to 280–1400 dp, so the stage fills the screen
            // instead of shrinking per card to whatever that card's texts
            // left over.
            //
            // The 280 dp floor only binds below about a 440 dp viewport.
            // There the unweighted strip and stage still fit, and the body
            // strip stays at its fixed 48 dp: fixed-height children cannot
            // squeeze, so if the pager cannot fit strip, floored stage and
            // body strip together, the overflow clips at the pager bottom —
            // accepted for that tiny-viewport case rather than reintroducing
            // per-card variance in the stage height.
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
            // First-line height of a measured text: the bottom of line 0, so a
            // text that wraps measures as the one line the compact strip
            // shows, not as its full wrapped height. Falls back to the full
            // height when there is no line to take the bottom of.
            fun firstLineHeightDp(result: TextLayoutResult): Dp =
                if (result.lineCount == 0) heightDp(result)
                else with(density) { result.getLineBottom(0).toDp() }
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
            var worstCompactStripHeight = 0.dp
            for (section in sections) {
                for (card in section.demos) {
                    // The version shares the strip row (8 dp gap after the
                    // pill), so it is measured in what is left of the width,
                    // and only its first line counts: the strip is one row.
                    val versionMaxWidthPx = pageContentWidthPx - badgePillWidthPx -
                        with(density) { 8.dp.roundToPx() }
                    val versionResult = measureText(
                        stringResource(R.string.version, card.versionLabel),
                        versionStyle,
                        versionMaxWidthPx
                    )
                    val versionFirstLineHeight = firstLineHeightDp(versionResult)
                    // The title's available width is what the pill, the
                    // version and the strip's two 8 dp gaps leave of the
                    // page content width; only its first line counts, as the
                    // strip title is single-line with ellipsis.
                    val titleMaxWidthPx = pageContentWidthPx - badgePillWidthPx -
                        versionResult.size.width - with(density) { 16.dp.roundToPx() }
                    val titleResult = measureText(
                        stringResource(card.titleRes),
                        cardTitleStyle,
                        titleMaxWidthPx
                    )
                    val titleFirstLineHeight = firstLineHeightDp(titleResult)
                    // One-row strip height, plus the 10 dp gap DemoPage
                    // leaves between the strip and the stage below it.
                    val compactStripHeight =
                        maxOf(badgePillHeight, versionFirstLineHeight, titleFirstLineHeight) + 10.dp
                    if (compactStripHeight > worstCompactStripHeight) {
                        worstCompactStripHeight = compactStripHeight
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
            // Section chrome from DemoCategorySection's own constants: 16 dp
            // of vertical padding (8 dp top and bottom), the one 8 dp
            // spacedBy gap between the header row and the pager (the page
            // count and dots now sit inside that header row, so there is no
            // second gap and no row below the pager), plus the measured
            // header row.
            val sectionChromeHeight = 16.dp + 8.dp + worstHeaderHeight
            // The trailing 20 dp is DemoPage's two remaining spacedBy(10.dp)
            // gaps (strip–stage, stage–body).
            val demoStageHeight = (maxHeight - sectionChromeHeight - worstCompactStripHeight - BODY_STRIP_HEIGHT - 20.dp).coerceIn(280.dp, 1400.dp)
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
                demoStageHeight = demoStageHeight,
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
            // The card title shares the strip row, single-line with ellipsis
            // in the width the pill and version leave, so the strip costs
            // one row instead of a badge row plus a title row.
            Text(
                text = stringResource(card.titleRes),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        // The stage is unweighted, so it is measured at its full fixed height
        // first and can never be squeezed by the body below it. The formula
        // in WhatsNewScreen reserves the compact strip height above and
        // BODY_STRIP_HEIGHT for the body, so the pager height suffices for
        // all of them in normal conditions. Fixed-height children cannot
        // squeeze: below about a 440 dp viewport, where the 280 dp floor
        // binds, strip, stage and body strip together overflow the pager
        // and clip at its bottom — never the stage being squeezed.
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
        // The body sits in a fixed-height scroll strip below the stage:
        // this is screen chrome below the stage, not a demo scene, so the
        // kit's DemoScroll (pinned to the *Demo.kt scene files) does not
        // apply. Longer texts scroll within the strip, whose visible slice
        // is BODY_STRIP_HEIGHT on every card.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BODY_STRIP_HEIGHT)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                stringResource(card.bodyRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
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
 *    viewport height minus the section chrome, the tallest card's compact
 *    one-row strip (badge pill, version and single-line title), the fixed
 *    `BODY_STRIP_HEIGHT` body strip and DemoPage's two remaining 10 dp
 *    gaps, clamped to 280–1400 dp — and plumbed through the section to
 *    every page, so the stage fills the screen; the width is the pager
 *    page's `fillMaxWidth`. No scene contributes to either, and in
 *    `DemoPage` the stage is unweighted with the card body in a
 *    fixed-height scroll strip below it, so no card's texts can squeeze
 *    it either: the body below the stage scrolls in its strip. Fixed-height
 *    children cannot squeeze, so below about a 440 dp viewport — where the
 *    280 dp floor binds — strip, stage and body strip together overflow
 *    the pager and clip at its bottom; the stage is never squeezed.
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
