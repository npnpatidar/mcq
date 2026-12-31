package com.mcqapp

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import com.mcqapp.ui.settings.whatsnew.DemoTargets
import com.mcqapp.ui.settings.whatsnew.demoTarget
import com.mcqapp.util.Logger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.TreeMap

/**
 * Parity guards for the what's-new demo scene.
 *
 * The scene redraws Study's hidden-cards dialog out of its own composables,
 * and nothing structural pins that redraw to what actually ships. The
 * instrumented test cannot run on this ARM64 host and CI is x86_64-only for
 * it, so these read the source instead and anchor only on stable strings:
 * the resource names the real dialog uses and the icon names it draws with.
 *
 * The shared guards cover the frame the 52 scenes stand on: the registry
 * (completeness, id uniqueness, the card-to-string-file mapping and the
 * section rule), the kit conventions every scene must follow, the cross-screen
 * copy guard below, the stage and title-dialog contract, and the two kit contracts the
 * review found only documented — an unknown finger target name, and the
 * reuse-only `finalFrame`.
 */
class WhatsNewDemoParityTest {

    private val demoDir = File("src/main/java/com/mcqapp/ui/settings/whatsnew")
    private val valuesDir = File("src/main/res/values")
    private val valuesHiDir = File("src/main/res/values-hi")

    private fun source(name: String): String =
        File(demoDir, name).readText()

    /** The 52 scene files: `*Demo.kt`, which excludes the kit, the registry and the page. */
    private fun sceneFiles(): List<File> =
        (demoDir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith("Demo.kt") }
            .sortedBy { it.name }

    /**
     * A scene file's registry id: `StudyBookmarksDemo.kt` -> `study_bookmarks`.
     * The registry's ids are built this way, so a scene that is written and
     * never registered fails this test instead of shipping as an orphan.
     */
    private fun sceneIdOf(fileName: String): String =
        fileName.removeSuffix("Demo.kt")
            .replace(Regex("([A-Z])"), "_$1")
            .lowercase()
            .removePrefix("_")

    private fun countOf(text: String, needle: String): Int = text.split(needle).size - 1

    private fun stringNamesIn(dir: File, fileName: String): Set<String> {
        val file = File(dir, fileName)
        assertTrue("missing string file: $fileName", file.isFile)
        return Regex("<string\\s+name=\"([^\"]+)\"")
            .findAll(file.readText())
            .map { it.groupValues[1] }
            .toSet()
    }

    /** One card as [DemoRegistry.kt] writes it. */
    private data class RegistryCard(
        val id: String,
        val category: String,
        val stringRefs: List<String>,
        val versionLabel: String,
    )

    /**
     * Every `DemoCardDef` block in the registry, in file order. The blocks that
     * carry no id (the class's own declaration and the doc example) drop out.
     */
    private fun registryCards(): List<RegistryCard> =
        source("DemoRegistry.kt").split("DemoCardDef(").drop(1).mapNotNull { block ->
            val id = Regex("id = \"([^\"]+)\"").find(block)?.groupValues?.get(1)
                ?: return@mapNotNull null
            val category = Regex("category = DemoCategory\\.(\\w+)").find(block)?.groupValues?.get(1)
                ?: ""
            RegistryCard(
                id = id,
                category = category,
                stringRefs = Regex("R\\.string\\.(\\w+)")
                    .findAll(block)
                    .map { it.groupValues[1] }
                    .toList(),
                versionLabel = Regex("versionLabel = ([^,\n]+)")
                    .find(block)
                    ?.groupValues
                    ?.get(1)
                    ?.trim()
                    .orEmpty(),
            )
        }

    @Test
    fun theSceneCarriesTheDialogsRowActions() {
        val scene = source("HiddenCardsDemo.kt")
        // Restore and delete: the two actions a hidden row has, named by the
        // same strings the real dialog names them with.
        assertTrue(
            "the restore action must use the dialog's own copy",
            scene.contains("R.string.suspend_dialog_unsuspend")
        )
        assertTrue(
            "the delete action must use the dialog's own copy",
            scene.contains("R.string.suspend_row_delete")
        )
    }

    @Test
    fun theSceneMarksTheTwoHiddenStatesTheDialogMarks() {
        val scene = source("HiddenCardsDemo.kt")
        // Suspended keeps the slashed eye, buried keeps the clock — the same
        // glyphs SuspendedCardsDialog draws for each state.
        assertTrue(
            "the suspended mark must be the dialog's VisibilityOff",
            scene.contains("Icons.Filled.VisibilityOff")
        )
        assertTrue(
            "the buried mark must be the dialog's Schedule",
            scene.contains("Icons.Filled.Schedule")
        )
    }

    @Test
    fun theStageSpeaksTheDemosWrittenDescription() {
        val screen = source("WhatsNewScreen.kt")
        // An animation cannot be read, so the stage clears the scene's
        // semantics and carries the written description instead.
        assertTrue(
            "the page must resolve the card's demo description",
            screen.contains("card.demoDescriptionRes")
        )
        assertTrue(
            "the stage must clear the scene's semantics for the description",
            screen.contains("clearAndSetSemantics { contentDescription = demoDescription")
        )
    }

    @Test
    fun theRegistryWiresTheHiddenCardsDemo() {
        val registry = source("DemoRegistry.kt")
        assertTrue(
            "registry must register the hidden-cards demo id",
            registry.contains("id = \"hidden_cards\"")
        )
        assertTrue(
            "registry must wire the hidden-cards description",
            registry.contains("R.string.demo_hidden_cards_demo_description")
        )
        assertTrue(
            "registry must render the HiddenCardsDemo scene",
            registry.contains("HiddenCardsDemo(active = active, modifier = modifier)")
        )
    }

    @Test
    fun theRegistryGroupsDemosByCategory() {
        val registry = source("DemoRegistry.kt")
        assertTrue("registry must declare DemoCategory", registry.contains("enum class DemoCategory"))
        assertTrue("registry must attach a category to each card", registry.contains("val category: DemoCategory"))
        assertTrue("registry must expose grouped sections", registry.contains("fun demoSections()"))
        assertTrue("registry must include a Study category", registry.contains("DemoCategory.STUDY"))
        assertTrue("registry must include a Browse category", registry.contains("DemoCategory.BROWSE"))
    }

    @Test
    fun theStageFitsTheWholeDemoInsideItsBounds() {
        val screen = source("WhatsNewScreen.kt")
        // The stage fills the pager page: it is the weighted child of the
        // pager page, after the section header and the one-row strip, at the
        // page's full width, so the stage height is the pager height minus
        // that header and strip. No stage height is measured or plumbed any
        // more -- the old per-screen TextMeasurer worst-case loop, its clamp
        // and the fixed body strip below the stage are all gone -- and the
        // card body is not on the page at all: it is rendered only inside
        // the dialog that tapping the demo title opens. The title is a
        // button with a spoken label and a 48 dp minimum touch target; the
        // badge and version stay plain text.
        assertFalse(
            "no stage height may be computed or plumbed any more",
            screen.contains("demoStageHeight") || screen.contains("BODY_STRIP_HEIGHT") ||
                screen.contains("sectionChromeHeight") ||
                screen.contains("worstCompactStripHeight") ||
                screen.contains("worstHeaderHeight")
        )
        assertFalse(
            "the stage height must not be measured with a TextMeasurer any more",
            screen.contains("rememberTextMeasurer()")
        )
        assertFalse(
            "the old clamps must be gone",
            screen.contains(".coerceIn(280.dp, 1400.dp)") ||
                screen.contains(".coerceIn(180.dp, 480.dp)") ||
                screen.contains(".coerceIn(240.dp, 960.dp)")
        )
        val page = screen
            .substringAfter("private fun DemoPage(")
            .substringBefore("private fun FixedSizeDemo(")
        // The stage box: weighted, full width, with its rounded clip, tag and
        // spoken description unchanged -- the TalkBack seam is untouched.
        val stageTagIndex = page.indexOf(".testTag(whatsNewDemoStageTag(card.id))")
        assertTrue("the stage must be in DemoPage", stageTagIndex >= 0)
        val stageBoxStart = page.lastIndexOf("Box(", stageTagIndex)
        assertTrue("the stage must be a box in DemoPage", stageBoxStart >= 0)
        val stageModifier = page.substring(stageBoxStart, stageTagIndex)
        assertTrue(
            "the stage must be the weighted child that takes all remaining pager height",
            stageModifier.contains(".weight(1f)")
        )
        assertTrue(
            "the stage must fill the pager page width",
            stageModifier.contains(".fillMaxWidth()")
        )
        assertTrue(
            "the stage must keep its rounded clip",
            stageModifier.contains(".clip(RoundedCornerShape(16.dp))")
        )
        assertTrue(
            "the stage must delegate to the one fixed-size wrapper",
            screen.contains("FixedSizeDemo(card)")
        )
        assertTrue(
            "the wrapper must still hand the demo the stage size",
            screen.contains("card.demo(true, Modifier.fillMaxSize())")
        )
        assertTrue(
            "the stage must keep clearing its semantics for the written description",
            page.contains("clearAndSetSemantics { contentDescription = demoDescription")
        )
        // The strip title: single-line with ellipsis, clickable as a button
        // with a spoken label, on a 48 dp minimum touch target, and the only
        // clickable element on the page card -- badge and version are text.
        val titleIndex = page.indexOf("stringResource(card.titleRes)")
        assertTrue("the strip must show the card title", titleIndex >= 0 && titleIndex < stageTagIndex)
        val titleToStage = page.substring(titleIndex, stageTagIndex)
        assertTrue(
            "the strip title must be single-line with ellipsis in the strip row",
            titleToStage.contains("maxLines = 1") &&
                titleToStage.contains("overflow = TextOverflow.Ellipsis")
        )
        assertTrue(
            "the version must keep its tag in the strip row",
            page.contains("Modifier.testTag(whatsNewVersionTag(card.id))") &&
                page.indexOf("Modifier.testTag(whatsNewVersionTag(card.id))") < stageTagIndex
        )
        assertTrue(
            "the title must carry a 48 dp minimum touch target",
            titleToStage.contains(".heightIn(min = 48.dp)")
        )
        assertTrue(
            "the title must be a button with the show-description spoken label",
            titleToStage.contains(".clickable(") &&
                titleToStage.contains("onClickLabel = showDescriptionLabel") &&
                titleToStage.contains("role = Role.Button") &&
                page.contains("stringResource(R.string.whats_new_show_description)")
        )
        assertTrue(
            "the title must carry its own test tag",
            titleToStage.contains(".testTag(whatsNewDemoTitleTag(card.id))")
        )
        assertEquals(
            "only the title may be clickable on a demo page card",
            1,
            countOf(page, ".clickable(")
        )
        assertFalse(
            "there must be no spacer taking height on the demo page",
            page.contains("Spacer(")
        )
        // The description dialog: saveable state keyed by the card, composed
        // only for the showing page, titled with the card title, carrying the
        // body text in a bounded scroll area, and closed with the app's one
        // Close copy. The body is rendered nowhere else on the page.
        assertTrue(
            "the dialog state must be saveable and keyed by the card id",
            page.contains("rememberSaveable(card.id)") &&
                page.contains("mutableStateOf(false)")
        )
        val dialogIndex = page.indexOf("AlertDialog(")
        assertTrue(
            "the description dialog must be composed in DemoPage after the stage",
            dialogIndex > stageTagIndex
        )
        val dialog = page.substring(dialogIndex)
        assertTrue(
            "the dialog must be shown only from the title-tap state",
            page.contains("if (showDescription)") &&
                page.contains("{ showDescription = true }")
        )
        assertTrue(
            "the dialog title must be the card title",
            dialog.indexOf("stringResource(card.titleRes)") >= 0
        )
        assertEquals(
            "the body text must be rendered only inside the dialog",
            1,
            countOf(page, "stringResource(card.bodyRes)")
        )
        assertTrue(
            "the body text must sit inside the dialog",
            page.indexOf("stringResource(card.bodyRes)") > dialogIndex
        )
        assertTrue(
            "a long description must scroll inside a bounded dialog area",
            dialog.contains(".heightIn(max = 320.dp)") &&
                dialog.contains(".verticalScroll(rememberScrollState())")
        )
        assertTrue(
            "the dialog must close with the existing Close string",
            dialog.contains("stringResource(R.string.close)")
        )
        assertTrue(
            "the dialog must dismiss back to no dialog on request and on Close",
            dialog.contains("onDismissRequest = { showDescription = false }") &&
                dialog.contains("onClick = { showDescription = false }")
        )
        // The spoken label for the title exists in both locales.
        assertTrue(
            "whats_new_show_description must be declared in English",
            File(valuesDir, "strings_whats_new.xml").readText()
                .contains("name=\"whats_new_show_description\"")
        )
        assertTrue(
            "whats_new_show_description must be declared in Hindi",
            File(valuesHiDir, "strings_hi_whats_new.xml").readText()
                .contains("name=\"whats_new_show_description\"")
        )
        val section = screen
            .substringAfter("private fun DemoCategorySection(")
            .substringBefore("private fun PagerDots(")
        val dotsIndex = section.indexOf("PagerDots(")
        val pagerIndex = section.indexOf("HorizontalPager(")
        assertTrue(
            "the pager dots must sit in the header row above the pager",
            dotsIndex >= 0 && pagerIndex > dotsIndex
        )
        assertFalse(
            "there must be no standalone dots row below the pager",
            section.substringAfter("HorizontalPager(").contains("PagerDots(")
        )
        assertTrue(
            "the pager must fill the section's remaining height",
            section.substring(pagerIndex).contains(".weight(1f)")
        )
        // Exact measurement: the scene is measured with the stage's own size
        // as both the minimum and the maximum on each axis and placed at the
        // origin. No intrinsic query (a scrolling scene's full scroll height
        // must never size the stage), no graphics layer, no scaling on
        // either axis -- so a demo's drawn width cannot change between steps
        // and its text always reads at the app's own size. The exact height
        // is finite (the weighted stage inside the bounded pager height),
        // which a scrollable measured as a child requires.
        val fit = screen.substringAfter("private fun FixedSizeDemo(")
        assertTrue(
            "the scene must be measured with exact stage constraints",
            fit.contains("Constraints(stageWidth, stageWidth, stageHeight, stageHeight)")
        )
        assertTrue(
            "the scene must be placed at the stage origin",
            fit.contains("placeable.place(0, 0)")
        )
        assertFalse(
            "the fit must not ask the scene for an intrinsic height",
            screen.contains("maxIntrinsicHeight")
        )
        assertFalse(
            "the fit must not place the scene with a graphics layer",
            screen.contains("placeWithLayer")
        )
        assertFalse(
            "the fit must not scale the scene on either axis",
            screen.contains("scaleX") || screen.contains("scaleY")
        )
        assertFalse(
            "the fit must not scale the scene down to fit the stage",
            screen.contains("minOf(1f, widthScale, heightScale)")
        )
        assertFalse(
            "the fit must never measure with an unbounded height",
            screen.contains("Constraints.Infinity")
        )
    }

    /**
     * There is no stage scale left to undo. The fixed stage measures every
     * scene at its exact size with no graphics layer, so [DemoTargets.center]
     * returns the stored centre directly; the scroll half of the kit is
     * [DemoScroll], whose viewport scrolls with scene-owned state and whose
     * `scrollToTarget` is driven before a script re-reads a below-fold
     * target's centre.
     */
    @Test
    fun theFingerTargetsReturnTheStoredCentreWithoutUndoingAnyScale() {
        val kit = source("DemoKit.kt")
        // The public signatures every scene calls stay unchanged, so all 52
        // scenes compile untouched.
        assertTrue(
            "demoRoot must keep its signature",
            kit.contains("internal fun Modifier.demoRoot(targets: DemoTargets): Modifier")
        )
        assertTrue(
            "demoTarget must keep its signature",
            kit.contains("internal fun Modifier.demoTarget(targets: DemoTargets, name: String): Modifier")
        )
        // No scale is captured, stored or divided by anywhere in the kit.
        assertFalse(
            "the kit must not capture a root scale",
            kit.contains("rootScale")
        )
        assertTrue(
            "center must return the stored centre directly",
            kit.contains("if (centre != null) return centre")
        )
        assertFalse(
            "center must not divide the stored centre by any scale",
            kit.contains("centre.x /") || kit.contains("centre.y /")
        )
        assertTrue(
            "rootAt must record only the root's top-left",
            kit.contains("internal fun rootAt(topLeft: Offset)")
        )
        assertTrue(
            "demoRoot must hand the root's top-left to the targets",
            kit.contains("targets.rootAt(coordinates.boundsInRoot().topLeft)")
        )
        // The opt-in scroll half of the kit: a scene owns one DemoScroll, its
        // viewport modifier scrolls with that state and tracks the viewport
        // in root coordinates, and scrollToTarget drives the state to a
        // target's root bounds, coerced into the scrollable range.
        assertTrue(
            "the kit must offer the scene-owned DemoScroll",
            kit.contains("internal class DemoScroll")
        )
        assertTrue(
            "DemoScroll must own its scroll state",
            kit.contains("val state = ScrollState(0)")
        )
        assertTrue(
            "DemoScroll must track its viewport in root coordinates",
            kit.contains("internal var viewportBoundsInRoot by mutableStateOf(Rect.Zero)")
        )
        assertTrue(
            "targets must expose a part's bounds in root coordinates for scrolling",
            kit.contains("fun boundsInRoot(name: String): Rect?")
        )
        assertTrue(
            "the kit must offer the viewport modifier",
            kit.contains("internal fun Modifier.viewport(scroll: DemoScroll): Modifier")
        )
        assertTrue(
            "the viewport must track its bounds in root coordinates",
            kit.contains("scroll.viewportBoundsInRoot = it.boundsInRoot()")
        )
        assertTrue(
            "the viewport must scroll with the scene-owned state",
            kit.contains(".verticalScroll(scroll.state)")
        )
        assertTrue(
            "DemoScroll must scroll to a named target",
            kit.contains("suspend fun scrollToTarget(targets: DemoTargets, name: String)")
        )
        assertTrue(
            "scrollToTarget must read the target in root coordinates",
            kit.contains("targets.boundsInRoot(name)")
        )
        assertTrue(
            "scrollToTarget must coerce its destination into the scrollable range",
            kit.contains(".coerceIn(0, state.maxValue)")
        )
        assertTrue(
            "scrollToTarget must animate the scroll state to its destination",
            kit.contains("state.animateScrollTo(destination)")
        )
    }

    @Test
    fun theScreenUsesVerticalSectionsAndHorizontalDemos() {
        val screen = source("WhatsNewScreen.kt")
        // Sections are vertical pager pages, one section per page, snapped:
        // a vertical swipe settles on a whole section and never rests half
        // on two of them. The old continuous vertical list — and the
        // measured section height it needed — must be gone.
        assertTrue("screen must page sections vertically", screen.contains("VerticalPager("))
        assertFalse("screen must not scroll sections continuously", screen.contains("LazyColumn"))
        assertFalse(
            "screen must not measure section height for a scrolling list",
            screen.contains("sectionHeight") || screen.contains("BoxWithConstraints")
        )
        assertTrue(
            "the vertical pager state must count sections",
            screen.contains("rememberPagerState(pageCount = { sections.size })")
        )
        val verticalPagerAt = screen.indexOf("VerticalPager(")
        val sectionCallAt = screen.indexOf("DemoCategorySection(", verticalPagerAt)
        assertTrue(
            "the vertical pager must render a section per page",
            verticalPagerAt >= 0 && sectionCallAt > verticalPagerAt
        )
        val horizontalPagerAt = screen.indexOf("HorizontalPager(", sectionCallAt)
        val verticalPagerBlock = screen.substring(
            verticalPagerAt,
            if (horizontalPagerAt >= 0) horizontalPagerAt else screen.length
        )
        assertTrue(
            "each vertical pager page must be the section for that page",
            verticalPagerBlock.contains("sections[page]")
        )
        assertTrue(
            "each section must fill its vertical pager page",
            // After the section call, not merely anywhere in the block: the
            // pager's own Modifier.fillMaxSize() must not satisfy this.
            verticalPagerBlock.substringAfter("DemoCategorySection(")
                .contains("Modifier.fillMaxSize()")
        )
        assertTrue("screen must page demos horizontally within a section", screen.contains("HorizontalPager("))
        assertTrue("screen must group by demoSections()", screen.contains("demoSections()"))
        // The stage is the weighted child of the pager page (pager height
        // minus the section header and the title strip); no fixed stage
        // height and no body strip remain on the page, and the description
        // lives only in the title-tap dialog.
        assertTrue(
            "pager and stage and title must share weight layout",
            countOf(screen, ".weight(1f)") >= 3
        )
        assertFalse(
            "there must be no computed stage height or body strip on the page",
            screen.contains("demoStageHeight") || screen.contains("BODY_STRIP_HEIGHT")
        )
        assertTrue(
            "the description must open from the title in an AlertDialog",
            screen.contains("AlertDialog(") &&
                screen.contains("R.string.whats_new_show_description") &&
                screen.contains("role = Role.Button")
        )
        assertTrue(
            "the dialog must close with the existing Close string",
            screen.contains("stringResource(R.string.close)")
        )
    }

    // ---- Registry integrity -------------------------------------------------

    /**
     * The registry is the list of what ships: a scene file that nobody
     * registers never reaches the page, a registered id with no scene file
     * does not compile, and an id declared twice makes the stage tag and the
     * string-file mapping ambiguous. All three were unguarded.
     */
    @Test
    fun everySceneFileIsRegisteredExactlyOnceWithAUniqueId() {
        val registry = source("DemoRegistry.kt")
        val scenes = sceneFiles()
        val cards = registryCards()
        val ids = cards.map { it.id }
        assertEquals("every scene file must be registered", scenes.size, cards.size)
        assertEquals("registry ids must be unique", ids.size, ids.toSet().size)
        ids.forEach { id ->
            assertEquals(
                "the id $id must be declared exactly once",
                1,
                countOf(registry, "id = \"$id\"")
            )
        }
        scenes.forEach { file ->
            val id = sceneIdOf(file.name)
            assertTrue("${file.name} is not registered", ids.contains(id))
            val scene = id.split("_")
                .joinToString("") { part -> part.replaceFirstChar { it.uppercaseChar() } } + "Demo"
            assertTrue(
                "the registry must render the $scene scene",
                registry.contains("$scene(active = active, modifier = modifier)")
            )
        }
    }

    /**
     * Each card's three string references must exist in its own
     * `strings_demo_<id>.xml` — in English and in Hindi. A card that points at
     * another demo's file, or at a name nobody declared, fails here.
     */
    @Test
    fun everyCardPointsAtItsOwnStringsFileInBothLocales() {
        val cards = registryCards()
        assertTrue("the registry must carry cards", cards.isNotEmpty())
        cards.forEach { card ->
            val own = "strings_demo_${card.id}"
            val english = stringNamesIn(valuesDir, "$own.xml")
            val hindi = stringNamesIn(valuesHiDir, "${own}_hi.xml")
            assertEquals(
                "the card must reference its own three demo strings",
                listOf(
                    "demo_${card.id}_title",
                    "demo_${card.id}_body",
                    "demo_${card.id}_demo_description",
                ),
                card.stringRefs
            )
            card.stringRefs.forEach { name ->
                assertTrue("$name must be declared in $own.xml", english.contains(name))
                assertTrue("$name must be declared in ${own}_hi.xml", hindi.contains(name))
            }
        }
    }

    /**
     * The version label is a contract, not decoration: every card labels
     * itself with the current build's version, so the label always matches
     * the running app. The owner opened the first demo of 0.0.87 and found
     * 0.0.82 on `hidden_cards` — the one card that carried a literal shipped
     * version — so no card may carry a quoted literal again, and
     * `hidden_cards` is pinned with the rest.
     */
    @Test
    fun everyCardLabelsItselfWithTheCurrentBuildVersion() {
        val cards = registryCards()
        assertEquals(
            "no card carries a literal version label",
            emptyList<String>(),
            cards.filter { it.versionLabel.startsWith("\"") }.map { it.id }
        )
        assertEquals(
            "every card labels itself with the current build",
            cards.size,
            cards.count { it.versionLabel == "BuildConfig.VERSION_NAME" }
        )
        assertEquals(
            "hidden_cards labels itself with the current build like every other card",
            "BuildConfig.VERSION_NAME",
            cards.first { it.id == "hidden_cards" }.versionLabel
        )
    }

    /**
     * The stage tag is derived from the card's id, and the ids are unique, so
     * every one of the 52 demos has its own tag: a scene a guard wants to
     * name can always be named.
     */
    @Test
    fun everyDemoHasItsOwnStageTagBuiltFromItsUniqueId() {
        val screen = source("WhatsNewScreen.kt")
        assertTrue(
            "the stage tag helper must build the tag from the card id",
            screen.contains(
                "internal fun whatsNewDemoStageTag(cardId: String): String = " +
                    "\"whats_new_demo_stage_\$cardId\""
            )
        )
        assertTrue(
            "the stage must carry the tag built from the card id",
            screen.contains(".testTag(whatsNewDemoStageTag(card.id))")
        )
        assertEquals(
            "the stage tag must be one of a kind for every card",
            registryCards().size,
            registryCards().map { "whats_new_demo_stage_${it.id}" }.toSet().size
        )
    }

    /**
     * The plurals the scenes show are the real app's, and a Hindi learner gets
     * the same shapes: every `R.plurals.*` a scene references carries `one`
     * and `other` in both locales.
     */
    @Test
    fun everyPluralASceneShowsCarriesOneAndOtherInBothLocales() {
        val referenced = mutableSetOf<String>()
        sceneFiles().forEach { file ->
            referenced.addAll(
                Regex("R\\.plurals\\.(\\w+)").findAll(file.readText()).map { it.groupValues[1] }
            )
        }
        assertTrue("the scenes must count with the real app's plurals", referenced.isNotEmpty())
        val english = pluralBodies(valuesDir)
        val hindi = pluralBodies(valuesHiDir)
        referenced.forEach { name ->
            val en = english[name]
            assertTrue("$name must be declared under values/", en != null)
            val hi = hindi[name]
            assertTrue("$name must be declared under values-hi/", hi != null)
            listOf("one", "other").forEach { quantity ->
                assertTrue(
                    "$name must carry quantity=$quantity in values/",
                    en!!.contains("quantity=\"$quantity\"")
                )
                assertTrue(
                    "$name must carry quantity=$quantity in values-hi/",
                    hi!!.contains("quantity=\"$quantity\"")
                )
            }
        }
    }

    /** Every plural under [dir], by resource name, with its full body. */
    private fun pluralBodies(dir: File): Map<String, String> {
        val bodies = HashMap<String, String>()
        (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.extension == "xml" }
            .sortedBy { it.name }
            .forEach { file ->
                Regex("<plurals\\s+name=\"([^\"]+)\"(.*?)</plurals>", RegexOption.DOT_MATCHES_ALL)
                    .findAll(file.readText())
                    .forEach { bodies[it.groupValues[1]] = it.groupValues[2] }
            }
        return bodies
    }

    /**
     * One demo, one string pair: no `demo_*` name is declared in two demos'
     * files, so a scene that reads another demo's string cannot hide. The
     * same assertion runs over the Hindi files, so a duplicate Hindi
     * declaration cannot hide either.
     */
    @Test
    fun noDemoStringNameIsDeclaredInAnotherDemosFile() {
        val files = (valuesDir.listFiles() ?: emptyArray())
            .filter { it.name.startsWith("strings_demo_") && it.name.endsWith(".xml") }
            .sortedBy { it.name }
        assertEquals("one English demo string file per card", registryCards().size, files.size)
        val owner = HashMap<String, String>()
        files.forEach { file ->
            stringNamesIn(valuesDir, file.name).forEach { name ->
                val declaredIn = owner[name]
                assertTrue(
                    "$name is declared in both $declaredIn and ${file.name}",
                    declaredIn == null
                )
                owner[name] = file.name
            }
        }
        val hindiFiles = (valuesHiDir.listFiles() ?: emptyArray())
            .filter { it.name.startsWith("strings_demo_") && it.name.endsWith(".xml") }
            .sortedBy { it.name }
        assertEquals("one Hindi demo string file per card", registryCards().size, hindiFiles.size)
        val hindiOwner = HashMap<String, String>()
        hindiFiles.forEach { file ->
            stringNamesIn(valuesHiDir, file.name).forEach { name ->
                val declaredIn = hindiOwner[name]
                assertTrue(
                    "$name is declared in both $declaredIn and ${file.name}",
                    declaredIn == null
                )
                hindiOwner[name] = file.name
            }
        }
    }

    /**
     * One demo, one string pair, read side: every `demo_*` name a scene reads
     * must be declared in that demo's own two files. A scene that reaches into
     * another demo's file fails here — as `RichTableCellDemo` once read
     * `demo_rich_blocks_category` and `WhyThisCardDemo` read the study-bookmark
     * option strings before this guard existed. The declaration side of the
     * same rule is pinned by
     * [noDemoStringNameIsDeclaredInAnotherDemosFile], so a cross-file read
     * cannot hide in either direction.
     */
    @Test
    fun everySceneReadsOnlyItsOwnDemoStrings() {
        val scenes = sceneFiles()
        assertEquals("52 scene files are expected", 52, scenes.size)
        scenes.forEach { file ->
            val id = sceneIdOf(file.name)
            val own = "strings_demo_$id"
            val english = stringNamesIn(valuesDir, "$own.xml")
            val hindi = stringNamesIn(valuesHiDir, "${own}_hi.xml")
            val read = Regex("R\\.string\\.(demo_\\w+)")
                .findAll(file.readText())
                .map { it.groupValues[1] }
                .toSet()
            read.forEach { name ->
                assertTrue(
                    "${file.name} reads $name, which $own.xml does not declare",
                    english.contains(name)
                )
                assertTrue(
                    "${file.name} reads $name, which ${own}_hi.xml does not declare",
                    hindi.contains(name)
                )
            }
        }
    }

    /**
     * The section rule, as the owner ruled it on 2026-12-06: a section names
     * the learner's task, not the screen that carries it. The three cards
     * whose feature the app opens somewhere else stay where they are, and the
     * registry records the ruling in its own doc comment.
     */
    @Test
    fun theThreeCardsWhoseScreenLivesElsewhereKeepTheirTaskSection() {
        val registry = source("DemoRegistry.kt")
        assertTrue(
            "the registry must document the section rule",
            registry.contains("A section names the learner's task, not the screen that carries it")
        )
        val cards = registryCards().associateBy { it.id }
        listOf(
            "study_bookmarks" to "STUDY",
            "passages_manager" to "BROWSE",
            "backup_restore" to "LIBRARY",
        ).forEach { (id, section) ->
            assertEquals(
                "$id stays in $section by owner decision",
                section,
                cards.getValue(id).category
            )
        }
    }

    // ---- Scene conventions --------------------------------------------------

    /**
     * One idiom for all 52 scenes: one root with `demoRoot`, one `DemoLoop`,
     * one `finger.Draw()`, and a `finalFrame` that hides the finger. Every name
     * the script asks for must exist in the scene's own source — as a target
     * name, a constant or a data value — because a name that exists nowhere is
     * a typo, which the kit now reports instead of silently hiding the finger.
     */
    @Test
    fun everySceneFollowsTheKitConventionAndResolvesItsTargetNames() {
        val scenes = sceneFiles()
        assertEquals("52 scene files are expected", 52, scenes.size)
        val screen = source("WhatsNewScreen.kt")
        // One fit path: every registered scene is measured through FixedSizeDemo,
        // so the fixed-stage contract applies to each of the 52.
        assertTrue("the stage must fit each demo through one wrapper", screen.contains("FixedSizeDemo(card)"))
        scenes.forEach { file ->
            val text = file.readText()
            assertEquals(
                "${file.name} must have exactly one demoRoot",
                1,
                countOf(text, ".demoRoot(targets)")
            )
            assertEquals(
                "${file.name} must have exactly one DemoLoop",
                1,
                countOf(text, "DemoLoop(")
            )
            assertEquals(
                "${file.name} must draw the finger exactly once",
                1,
                countOf(text, "finger.Draw()")
            )
            assertTrue(
                "${file.name} must hide the finger in its final frame",
                countOf(text, "finger.hide()") >= 1 && text.contains("finalFrame")
            )
            val registrations = targetRegistrations(text)
            Regex("targets\\.center\\(([^()]*)\\)").findAll(text).forEach { match ->
                val argument = match.groupValues[1].trim()
                val name = if (argument.startsWith("\"")) {
                    argument.removeSurrounding("\"")
                } else {
                    Regex("val\\s+$argument\\s*(?::\\s*String\\s*)?=\\s*\\\"([^\"]*)\\\"")
                        .find(text)?.groupValues?.get(1)
                }
                assertTrue(
                    "${file.name} centres on $argument, which is not a name this scene declares",
                    name != null
                )
                // The name must be registered at a demoTarget call site, not
                // merely declared somewhere in the file: dropping a name from
                // its call fails here instead of passing on the declaration.
                // A scene whose call argument a binding cannot resolve (a data
                // property the scene fills positionally, or a local a
                // when-expression fills) keeps the file-level token, because a
                // source proxy cannot follow a positional constructor
                // argument — see [targetRegistrations].
                assertTrue(
                    "${file.name} centres on \"$name\", which no demoTarget in the scene registers",
                    registrations.names.contains(name) ||
                        (registrations.unresolved && text.contains("\"$name\""))
                )
            }
        }
    }

    /**
     * The target names a scene registers, read from its `demoTarget(` call
     * sites: the argument is a string literal, a constant or a local that holds
     * one, or a data property that a named argument binds to one. A name that
     * only sits in a declaration registers nothing here, so dropping it from
     * its `demoTarget(` call fails
     * [everySceneFollowsTheKitConventionAndResolvesItsTargetNames] instead of
     * passing on the declaration alone.
     *
     * [unresolved] is true when some call's argument is a token no binding in
     * the file resolves. Those are the scenes that pass a target through a
     * data property they fill positionally (`option.target`), or through a
     * local a when-expression fills: a source-level proxy cannot follow a
     * positional constructor argument, so those scenes keep the file-level
     * token check. Every scene the bindings can resolve is checked strictly.
     */
    private class Registrations(val names: Set<String>, val unresolved: Boolean)

    private fun targetRegistrations(text: String): Registrations {
        val bindings = HashMap<String, MutableSet<String>>()
        fun bind(name: String, value: String) {
            bindings.getOrPut(name) { mutableSetOf() }.add(value)
        }
        // `val NAME = VALUE` and `const val NAME = VALUE`, where VALUE is a
        // string literal or another token.
        Regex("\\bval\\s+(\\w+)\\s*(?::\\s*String\\s*)?=\\s*(\\w+|\"[^\"]*\")")
            .findAll(text)
            .forEach { bind(it.groupValues[1], it.groupValues[2]) }
        // A named argument binds a property with no declaration of its own:
        // `fieldTarget = TARGET_OPTION_A`.
        Regex("(?<![.\\w])(\\w+)\\s*=\\s*(TARGET_\\w+)")
            .findAll(text)
            .forEach { bind(it.groupValues[1], it.groupValues[2]) }
        val names = mutableSetOf<String>()
        var unresolved = false
        Regex("demoTarget\\(([^()]*)\\)").findAll(text).forEach { match ->
            val argument = match.groupValues[1].split(",").last().trim().substringAfterLast(".")
            val resolved = resolveTargets(argument, bindings, 0)
            if (resolved.isEmpty()) unresolved = true else names.addAll(resolved)
        }
        return Registrations(names, unresolved)
    }

    /** A token resolved to the literals it can hold, following the bindings. */
    private fun resolveTargets(
        token: String,
        bindings: Map<String, MutableSet<String>>,
        depth: Int
    ): Set<String> {
        if (depth > 4) return emptySet()
        if (token.startsWith("\"")) return setOf(token.removeSurrounding("\""))
        val bound = bindings[token] ?: return emptySet()
        return bound.flatMap { resolveTargets(it, bindings, depth + 1) }.toSet()
    }

    /**
     * The fixed-stage contract, scaffold side only.
     *
     * The stage wrapper measures the scene with exact constraints and places
     * it at the origin: no intrinsic query, no measured-height fallback, no
     * graphics layer and no scale on either axis, so a scrolling scene can
     * no longer shrink the stage or itself — inside a finite exact height a
     * scroll node is legal and measures its own content unbounded, as usual.
     * The kit half is [DemoScroll]: its viewport modifier scrolls with the
     * scene-owned state and tracks the viewport's bounds in root coordinates
     * for `scrollToTarget`.
     *
     * The per-scene half — that every `verticalScroll(` site in a scene goes
     * through `DemoScroll` — is pinned by
     * [everySceneScrollsOnlyThroughTheKitViewport] below; this shared guard
     * pins only the scaffold claims above, and the per-demo parity tests
     * still own each scene's scroll-before-tapping. The
     * check is a source-level proxy — no Compose measurement is possible
     * here (the unit-test classpath has no `androidx.compose.ui.test`, and
     * Robolectric cannot run on this ARM64 host), so a rendered height stays
     * a CI/device question.
     */
    @Test
    fun aSceneThatScrollsDrawsAHeightBoundedViewport() {
        val screen = source("WhatsNewScreen.kt")
        val kit = source("DemoKit.kt")
        // The wrapper's own body: exact constraints, placed at the origin,
        // and none of the old fit machinery anywhere in the file.
        val fit = screen.substringAfter("private fun FixedSizeDemo(")
        assertTrue(
            "the scene must be measured with exact stage constraints",
            fit.contains("Constraints(stageWidth, stageWidth, stageHeight, stageHeight)")
        )
        assertTrue(
            "the scene must be placed at the stage origin without a layer",
            fit.contains("placeable.place(0, 0)")
        )
        assertFalse(
            "the fit must not ask the scene for an intrinsic height",
            fit.contains("maxIntrinsicHeight")
        )
        assertFalse(
            "the fit must not measure a fallback height for the scene",
            fit.contains("measuredHeight")
        )
        assertFalse(
            "the fit must not place the scene with a graphics layer",
            fit.contains("placeWithLayer")
        )
        assertFalse(
            "the fit must not scale the scene on either axis",
            fit.contains("scaleX") || fit.contains("scaleY")
        )
        assertFalse(
            "the fit must not scale the scene down to fit the stage",
            fit.contains("minOf(1f, widthScale, heightScale)")
        )
        assertFalse(
            "the fit must never measure with an unbounded height",
            fit.contains("Constraints.Infinity")
        )
        // The kit side: the viewport scrolls with the scene-owned state and
        // tracks where that viewport sits in root coordinates.
        assertTrue(
            "DemoScroll must own its scroll state",
            kit.contains("val state = ScrollState(0)")
        )
        assertTrue(
            "the viewport must be offered as a modifier over a DemoScroll",
            kit.contains("internal fun Modifier.viewport(scroll: DemoScroll): Modifier")
        )
        assertTrue(
            "the viewport must track its bounds in root coordinates",
            kit.contains("scroll.viewportBoundsInRoot = it.boundsInRoot()")
        )
        assertTrue(
            "the viewport must scroll with the scene-owned state",
            kit.contains(".verticalScroll(scroll.state)")
        )
        assertTrue(
            "DemoScroll must scroll to a named target before the finger re-reads it",
            kit.contains("suspend fun scrollToTarget(targets: DemoTargets, name: String)")
        )
    }

    @Test
    fun everySceneScrollsOnlyThroughTheKitViewport() {
        // DemoKit is the one legitimate verticalScroll site (inside
        // Modifier.viewport); sceneFiles() excludes it, so any bare
        // .verticalScroll( in a scene is a scroll the script cannot drive.
        // Horizontal chip/prose rows are exempt: they are not the region
        // that scrolls on the real screen.
        sceneFiles().forEach { file ->
            assertFalse(
                "${file.name} must scroll through DemoScroll.viewport, not a bare verticalScroll",
                file.readText().contains(".verticalScroll(")
            )
        }
        assertEquals(
            "the kit viewport must be the one verticalScroll site",
            1,
            countOf(source("DemoKit.kt"), ".verticalScroll(scroll.state)")
        )
    }

    // ---- Cross-screen copy ---------------------------------------------------

    /**
     * The real screen (or screens) each scene shows, by demo id.
     *
     * A demo card stands in for one real screen, and every `R.string` name its
     * scene draws must be a name that screen draws. The map below records where
     * that screen's own copy lives: the screen file, plus the files that
     * screen's copy is actually declared in — a section file for a Settings
     * row, a shared composable the real screen renders, a dialog or a sheet it
     * opens, and (for two editor cards) the domain enum that supplies the
     * editor's difficulty labels.
     *
     * Three kinds of entry name more than one file:
     *
     * - The multi-screen flows, which name both screens the real route opens:
     *   `passages_manager` (Library drawer, then Passages), `import_preview`
     *   (Library, then the Import preview), `quick_capture` (Library, then the
     *   capture dialog), `global_search` (Search, then the Browse row it
     *   opens), `bookmark_browse` (Browse, then Bookmarks), `new_mcq` and
     *   `card_type_switch` (Browse, then the editor) and `daily_goal`
     *   (Statistics, then Settings).
     * - The disclosed stand-in, which shows a second screen's copy on purpose
     *   and says so in its own KDoc: `test_nav_flag`, whose parked frame
     *   stands in for the Results screen. `practice_reveal` carried such an
     *   entry while its top bar was a slice of the Study screen; the real Test
     *   bar replaced that bar, so that scene is held to the Test screen only.
     * - The screen's own copy, resolved in a file the scene does not draw:
     *   `study_scope` names StudyViewModel, because that is where the Study
     *   header's scope label is resolved (`ScopeLabel.Text(R.string.of_scope_tag,
     *   tag)`), exactly as the real screen does it. The label is still that
     *   screen's copy and is still printed by it, so this widens nothing.
     *
     * An exception that is not disclosed here is a defect: extend this map
     * only when the scene really shows that screen, and never to make a
     * cross-screen read pass.
     */
    private val sceneScreens: Map<String, List<String>> = mapOf(
        "ai_schema" to listOf(
            "ui/settings/AiSchemaScreen.kt",
            "ui/settings/SettingsScreen.kt",
            "ui/settings/AppearanceSection.kt",
            "ui/settings/BackupDataSection.kt",
            // The Tests/Study section headers the scene draws are those
            // sections' own titles (settings_section_tests/study).
            "ui/settings/TestsSection.kt",
            "ui/settings/StudySchedulerSection.kt"
        ),
        "appearance_settings" to listOf(
            "ui/settings/AppearanceSection.kt",
            "ui/settings/SettingsScreen.kt"
        ),
        "backup_restore" to listOf(
            "ui/settings/BackupDataSection.kt",
            "ui/settings/SettingsScreen.kt",
            "ui/settings/AppearanceSection.kt",
            "ui/settings/SnapshotBackupDialogs.kt"
        ),
        "bookmark_browse" to listOf(
            "ui/browse/BrowseScreen.kt",
            "ui/history/BookmarksScreen.kt",
            // The scene passes through the Library home and its drawer:
            // the drawer header (menu) is LibraryDrawer's, and the Library
            // top bar (mcq_app/open_menu) is LibraryScreen's.
            "ui/library/LibraryDrawer.kt",
            "ui/library/LibraryScreen.kt"
        ),
        "break_reminder" to listOf("ui/study/StudyScreen.kt"),
        "browse_search" to listOf("ui/browse/BrowseScreen.kt"),
        "bulk_move_copy" to listOf("ui/browse/BrowseScreen.kt"),
        "card_type_switch" to listOf(
            "ui/editor/QuestionEditorScreen.kt",
            "ui/browse/BrowseScreen.kt",
            "domain/Models.kt",
            // The editor embeds the block list, and its save-blocked hint
            // is resolved by EditorViewModel and printed by that screen.
            "ui/editor/BlockListEditor.kt",
            "ui/editor/EditorViewModel.kt"
        ),
        "category_scope" to listOf("ui/browse/BrowseScreen.kt"),
        "create_paper" to listOf(
            "ui/library/LibraryScreen.kt",
            "ui/library/LibraryDialogs.kt",
            "ui/library/LibraryPaperCard.kt"
        ),
        "daily_goal" to listOf(
            "ui/stats/StatsScreen.kt",
            "ui/stats/sections/OverviewSection.kt",
            "ui/settings/SettingsScreen.kt",
            "ui/settings/StudySchedulerSection.kt",
            "ui/settings/TestsSection.kt",
            "ui/settings/AppearanceSection.kt"
        ),
        "delete_undo" to listOf("ui/browse/BrowseScreen.kt"),
        "duplicate_merge" to listOf("ui/browse/BrowseScreen.kt"),
        "dwell_pause" to listOf("ui/study/StudyScreen.kt"),
        "editor_queue" to listOf(
            "ui/editor/QuestionEditorScreen.kt",
            // The editor embeds the block list, and its blocked-move line
            // is resolved by EditorViewModel and printed by that screen.
            "ui/editor/BlockListEditor.kt",
            "ui/editor/EditorViewModel.kt"
        ),
        "export_paper" to listOf(
            "ui/library/LibraryScreen.kt",
            "ui/library/LibraryPaperCard.kt"
        ),
        "export_share" to listOf("ui/browse/BrowseScreen.kt"),
        "flashcard_reveal" to listOf("ui/study/StudyScreen.kt"),
        "fsrs_reset_guard" to listOf(
            "ui/settings/SettingsScreen.kt",
            "ui/settings/StudySchedulerSection.kt",
            "ui/settings/AppearanceSection.kt",
            "ui/settings/BackupDataSection.kt",
            "ui/settings/TestsSection.kt"
        ),
        "global_search" to listOf(
            "ui/search/SearchScreen.kt",
            "ui/common/ScopeSheet.kt",
            "ui/browse/BrowseScreen.kt"
        ),
        "grade_intervals" to listOf("ui/study/StudyScreen.kt"),
        "guessing" to listOf("ui/study/StudyScreen.kt"),
        "hidden_cards" to listOf(
            "ui/study/StudyScreen.kt",
            "ui/study/SuspendedCardsDialog.kt"
        ),
        "history_trends" to listOf(
            "ui/history/HistoryScreen.kt",
            "ui/common/AttemptLabels.kt"
        ),
        "image_pick" to listOf(
            "ui/editor/QuestionEditorScreen.kt",
            "ui/editor/BlockListEditor.kt"
        ),
        "import_preview" to listOf(
            "ui/library/LibraryScreen.kt",
            "ui/library/LibraryDrawer.kt",
            "ui/library/LibraryPaperCard.kt",
            "ui/importscreen/ImportScreen.kt"
        ),
        "library_home" to listOf(
            "ui/library/LibraryScreen.kt",
            "ui/library/LibraryDrawer.kt",
            "ui/library/LibraryPaperCard.kt",
            // The screens the scene's taps open: Study, Browse, the New paper
            // dialog and the import screen (round 9: every tap plays its real
            // effect).
            "ui/study/StudyScreen.kt",
            "ui/browse/BrowseScreen.kt",
            "ui/library/LibraryDialogs.kt",
            "ui/importscreen/ImportScreen.kt"
        ),
        "match_in_fields" to listOf(
            "ui/search/SearchScreen.kt",
            "ui/common/ScopeSheet.kt",
            "ui/common/MatchInControls.kt"
        ),
        "move_position" to listOf("ui/browse/BrowseScreen.kt"),
        "new_mcq" to listOf(
            "ui/editor/QuestionEditorScreen.kt",
            "ui/browse/BrowseScreen.kt",
            "ui/editor/BlockListEditor.kt"
        ),
        "passages_manager" to listOf(
            "ui/library/LibraryScreen.kt",
            "ui/library/LibraryDrawer.kt",
            "ui/library/LibraryPaperCard.kt",
            "ui/editor/PassagesScreen.kt",
            // The new-passage form is the editor's block list, and its
            // save-blocked hint is resolved by EditorViewModel.
            "ui/editor/BlockListEditor.kt",
            "ui/editor/EditorViewModel.kt"
        ),
        // Practice is a Test mode, and this scene is the Test practice screen
        // and nothing else, so it is held to TestSessionScreen.kt alone. Its
        // option row reuses Study's own `OptionMark` and option-state helper,
        // which are code and not string names, so the guard does not read
        // them; every literal `R.string` the scene draws is the Test
        // screen's own.
        "practice_reveal" to listOf("ui/test/TestSessionScreen.kt"),
        "quick_capture" to listOf(
            "ui/library/LibraryScreen.kt",
            "ui/library/QuickCaptureDialog.kt",
            "ui/library/LibraryPaperCard.kt",
            "ui/navigation/McqNavHost.kt"
        ),
        "result_review" to listOf("ui/results/ResultsScreen.kt"),
        "rich_blocks" to listOf(
            "ui/editor/QuestionEditorScreen.kt",
            "ui/editor/BlockListEditor.kt"
        ),
        "rich_table_cell" to listOf(
            "ui/editor/QuestionEditorScreen.kt",
            "ui/editor/BlockListEditor.kt"
        ),
        "selection_bulk" to listOf("ui/browse/BrowseScreen.kt"),
        "session_summary" to listOf("ui/study/StudyScreen.kt"),
        "stats_drilldown" to listOf(
            "ui/stats/StatsScreen.kt",
            "ui/stats/CardInfoSheet.kt",
            "ui/stats/sections/ProgressSection.kt",
            "ui/stats/sections/RetentionSection.kt",
            "ui/stats/sections/OverviewSection.kt"
        ),
        "strict_jump_grid" to listOf("ui/test/TestSessionScreen.kt"),
        "study_bookmark" to listOf("ui/study/StudyScreen.kt"),
        "study_bookmarks" to listOf(
            "ui/history/BookmarksScreen.kt",
            "ui/study/StudyScreen.kt",
            "ui/study/StudyScopeDialog.kt"
        ),
        // The scene's header is the Study screen's, and the scope label it
        // prints is the label the Study scope dialog names (`of_scope_whole`).
        "study_check" to listOf(
            "ui/study/StudyScreen.kt",
            "ui/study/StudyScopeDialog.kt"
        ),
        // The scene's header is the Study screen's and the picker is the scope
        // dialog's, and the fresh sitting's "By tag: <name>" label is the
        // Study header's own copy: StudyViewModel resolves that label from the
        // scope the sitting was opened with (StudyViewModel.kt), and
        // StudyScreen prints it. The label belongs to this screen, so the
        // ViewModel that resolves it is named here rather than the scene
        // borrowing another screen's copy.
        "study_scope" to listOf(
            "ui/study/StudyScreen.kt",
            "ui/study/StudyScopeDialog.kt",
            "ui/study/StudyViewModel.kt"
        ),
        "tags_difficulty" to listOf(
            "ui/editor/QuestionEditorScreen.kt",
            "domain/Models.kt"
        ),
        // Disclosed stand-in: the parked frame stands in for the Results
        // screen, so its score and answered lines are Results copy.
        "test_nav_flag" to listOf(
            "ui/test/TestSessionScreen.kt",
            "ui/results/ResultsScreen.kt"
        ),
        // The Start action begins the run on the test screen, so the scene
        // draws that screen's own frame (round 9).
        "test_setup" to listOf("ui/library/TestSetupSheet.kt", "ui/test/TestSessionScreen.kt"),
        "timed_warning" to listOf("ui/test/TestSessionScreen.kt"),
        "tricky_drill" to listOf("ui/study/StudyScreen.kt"),
        "unsaved_guard" to listOf(
            "ui/editor/QuestionEditorScreen.kt",
            // The editor embeds the block list, and its save-blocked hint
            // is resolved by EditorViewModel and printed by that screen.
            "ui/editor/BlockListEditor.kt",
            "ui/editor/EditorViewModel.kt"
        ),
        "welcome_chooser" to listOf(
            "ui/library/LibraryScreen.kt",
            "ui/library/LibraryPaperCard.kt",
            // The sample tap ends on the study screen (round 9).
            "ui/study/StudyScreen.kt"
        ),
        "why_this_card" to listOf("ui/study/StudyScreen.kt")
    )

    /**
     * Chrome that no real screen owns: action labels a dialog, a snackbar and
     * a top bar all draw. Every entry is proven shared below by counting the
     * real screens that draw it, so an entry that stops being shared fails
     * instead of quietly allowing cross-screen copy.
     *
     * The What's-new page strings need no entry: no scene draws them. The card
     * copy (title, body, spoken description) is the registry's, and
     * [everyCardPointsAtItsOwnStringsFileInBothLocales] pins that.
     */
    private val sharedChrome = setOf(
        "back",
        "bookmark_question",
        "cancel",
        "close",
        "done",
        "next",
        "ok",
        "save",
        "undo"
    )

    /**
     * The `R.string` names a source file draws, with comments and string
     * literals removed: a comment that names a resource draws nothing, and a
     * string literal can hold a slash-star token (the editor launches an
     * "image" MIME pick), which a plain comment regex would use to swallow the
     * rest of the file.
     */
    private fun stringRefsIn(text: String): Set<String> {
        val code = StringBuilder()
        var index = 0
        var blockDepth = 0
        var inString = false
        var inRawString = false
        var escaped = false
        while (index < text.length) {
            val c = text[index]
            val n = if (index + 1 < text.length) text[index + 1] else '\u0000'
            when {
                blockDepth > 0 -> {
                    if (c == '/' && n == '*') {
                        blockDepth++
                        index += 2
                    } else if (c == '*' && n == '/') {
                        blockDepth--
                        index += 2
                    } else {
                        index++
                    }
                }
                inString -> {
                    if (escaped) escaped = false
                    else if (c == '\\') escaped = true
                    else if (c == '"') inString = false
                    index++
                }
                inRawString -> {
                    if (c == '"' && n == '"' && index + 2 < text.length && text[index + 2] == '"') {
                        inRawString = false
                        index += 3
                    } else {
                        index++
                    }
                }
                c == '"' && n == '"' && index + 2 < text.length && text[index + 2] == '"' -> {
                    inRawString = true
                    index += 3
                }
                c == '"' -> {
                    inString = true
                    index++
                }
                c == '/' && n == '/' -> {
                    while (index < text.length && text[index] != '\n') index++
                }
                c == '/' && n == '*' -> {
                    blockDepth = 1
                    index += 2
                }
                c == '\'' -> {
                    // A character literal can hold a quote or a slash; skip it whole.
                    var end = index + 1
                    if (end < text.length && text[end] == '\\') end++
                    if (end < text.length) end++
                    if (end < text.length && text[end] == '\'') {
                        index = end + 1
                    } else {
                        code.append(c)
                        index++
                    }
                }
                else -> {
                    code.append(c)
                    index++
                }
            }
        }
        return Regex("R\\.string\\.(\\w+)").findAll(code).map { it.groupValues[1] }.toSet()
    }

    /**
     * Every real source file the app ships, outside the What's-new demo
     * directory, by its path relative to `com/mcqapp`, each with the
     * `R.string` names it draws. Read once, in sorted file order, so the guard
     * is deterministic.
     */
    private fun realScreenSources(): Map<String, Set<String>> {
        val root = File("src/main/java/com/mcqapp")
        val sources = TreeMap<String, Set<String>>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .forEach { file ->
                val relative = file.relativeTo(root).path.replace(File.separatorChar, '/')
                if (relative.startsWith("ui/settings/whatsnew/")) return@forEach
                sources[relative] = stringRefsIn(file.readText())
            }
        return sources
    }

    /**
     * The cross-screen copy guard, the permanent half of the r14 sweep.
     *
     * The sweep found a scene drawing Browse's category chip inside a Study
     * header, Test copy on a Results frame and Library button copy on a Study
     * cue, and each was fixed by hand. This pins the rule instead: a scene may
     * draw a string only if one of the screens it shows draws that string.
     *
     * A name no mapped screen draws is a failure that names the scene and the
     * string, so a new drift cannot ship quietly. The allowlist is proved
     * shared by counting, and the scene's own `demo_<id>_*` strings are its
     * own copy, pinned separately by
     * [everySceneReadsOnlyItsOwnDemoStrings].
     */
    @Test
    fun noSceneDrawsAStringThatNoScreenItShowsDraws() {
        val scenes = sceneFiles()
        assertEquals("52 scene files are expected", 52, scenes.size)
        val sources = realScreenSources()
        // Sanity: the universe really was read. A mangled read would lose
        // these names and make every scene fail, loudly and safely.
        assertTrue(
            "the real-screen universe must carry the shared chrome",
            sharedChrome.all { sources.values.any { names -> it in names } }
        )
        assertTrue(
            "the real-screen universe must be a real corpus",
            sources.values.flatten().toSet().size > 300
        )
        // One map entry per demo, in both directions: a scene nobody mapped
        // would check nothing, and a map entry with no scene is dead weight.
        val ids = scenes.map { sceneIdOf(it.name) }.sorted()
        assertEquals("every demo id has one map entry", ids, sceneScreens.keys.sorted())
        // Every mapped path must exist, or the scene would silently check none
        // of its copy.
        sceneScreens.values.asSequence().flatten().distinct().sorted().forEach { relative ->
            assertTrue(
                "the mapped real source must exist: $relative",
                File("src/main/java/com/mcqapp/$relative").isFile
            )
        }
        // The allowlist is proved shared: two or more real screens draw each
        // entry, so no single screen owns it. An entry that stops being shared
        // fails here.
        sharedChrome.sorted().forEach { name ->
            val drawers = sources.values.count { name in it }
            assertTrue(
                "$name is in the shared-chrome allowlist but only $drawers real screen(s) draw it",
                drawers >= 2
            )
        }
        // The check itself.
        val failures = mutableListOf<String>()
        scenes.forEach { file ->
            val id = sceneIdOf(file.name)
            val owned = sceneScreens.getValue(id)
                .flatMap { sources[it] ?: emptySet() }
                .toSet()
            stringRefsIn(file.readText())
                .filter { it !in sharedChrome && !it.startsWith("demo_${id}_") }
                .sorted()
                .forEach { name ->
                    if (name !in owned) {
                        failures +=
                            "${file.name} draws R.string.$name, which no screen it shows draws"
                    }
                }
        }
        assertEquals(
            "no demo may draw another real screen's copy:\n" + failures.joinToString("\n"),
            emptyList<String>(),
            failures
        )
    }

    // ---- Kit contracts ------------------------------------------------------

    /**
     * `finalFrame` is reuse-only on this page. The page always runs the
     * script (`card.demo(true, ...)`), so the parked frame never plays here;
     * the kit keeps it for a caller that composes a demo off-screen, where
     * that one honest frame still deserves to be seen.
     *
     * PINNED CONTRACT, deliberately by comment and not by production
     * behaviour: no production code is added to make the frame reachable, and
     * the page keeps passing `active = true` so the scene's own script is what
     * plays. A future change that would make the frame play on the page — or
     * that would delete it as dead — must come back to this test first.
     */
    @Test
    fun theReuseFrameStaysInTheKitAndThePageAlwaysRunsTheScript() {
        val screen = source("WhatsNewScreen.kt")
        val kit = source("DemoKit.kt")
        assertTrue(
            "the page must still run the scene's own script",
            screen.contains("card.demo(true, Modifier.fillMaxSize())")
        )
        assertTrue(
            "the kit must keep the reuse-only explanatory frame",
            kit.contains("finalFrame: suspend () -> Unit")
        )
        assertTrue(
            "the kit must run the frame when the caller is not active",
            kit.contains("if (!active)") && kit.contains("finalFrame()")
        )
    }

    /**
     * A name no scene declares is a typo in the script, so [DemoTargets.center]
     * reports it. It still returns [Offset.Zero], which keeps the finger
     * hidden-safe, and one line is written per name — not per frame.
     */
    @Test
    fun anUnknownTargetNameIsReportedInsteadOfSilentlyHidingTheFinger() {
        Logger.clearRecentErrors()
        val targets = DemoTargets()
        assertEquals(
            "an unknown name must still hand the finger a hidden offset",
            Offset.Zero,
            targets.center("a_target_no_scene_declares")
        )
        assertTrue(
            "an unknown target name must be logged, not swallowed: ${Logger.recentErrors()}",
            Logger.recentErrors().any { it.contains("a_target_no_scene_declares") }
        )
    }

    /**
     * The other half of the same finding: a part the scene declares but has
     * not laid out yet — a later step of the script, or a part outside the
     * visible frame — is normal. The finger stays hidden and nothing is
     * reported.
     */
    @Test
    fun aTargetThatIsNotLaidOutYetKeepsTheFingerHiddenAndSilent() {
        Logger.clearRecentErrors()
        val targets = DemoTargets()
        // Building the modifier chain is how a scene declares a part; the part
        // has no size yet, so no bounds are recorded for it. The declaration
        // element rides the chain beside the observer, so the bounds are still
        // recorded once the part is laid out.
        val chain = Modifier.demoTarget(targets, "declared_but_not_laid_out")
        assertEquals(
            "the declaration and the observer both ride the chain",
            2,
            chain.foldIn(0) { count, _ -> count + 1 }
        )
        assertTrue("a declared part must still build a modifier chain", chain != Modifier)
        assertEquals(Offset.Zero, targets.center("declared_but_not_laid_out"))
        assertEquals(
            "a part that is not laid out is not an error",
            emptyList<String>(),
            Logger.recentErrors()
        )
    }
}
