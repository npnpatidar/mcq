package com.mcqapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new demo scene.
 *
 * The scene redraws Study's hidden-cards dialog out of its own composables,
 * and nothing structural pins that redraw to what actually ships. The
 * instrumented test cannot run on this ARM64 host and CI is x86_64-only for
 * it, so these read the source instead and anchor only on stable strings:
 * the resource names the real dialog uses and the icon names it draws with.
 */
class WhatsNewDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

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
        // The stage delegates to the fit-to-stage wrapper; the stage itself
        // keeps the clip, background, tag and spoken description it had.
        assertTrue("the stage must fit the demo inside its bounds", screen.contains("FittedDemo(card)"))
        assertTrue(
            "the stage must keep its rounded clip",
            screen.contains(".clip(RoundedCornerShape(16.dp))")
        )
        assertTrue(
            "the stage must keep its demo tag",
            screen.contains(".testTag(whatsNewDemoStageTag(card.id))")
        )
        // The demo is passed the stage's size as before, measured at the
        // stage's width with the finite height it reports intrinsically at
        // that width, so fillMaxSize roots and weighted sections report
        // their natural height. The bound must stay finite: a scrollable
        // scene's own node throws when measured with an unbounded max
        // height (the device crash this replaces), even though the scroll
        // modifier itself measures its content unbounded. A zero or
        // unbounded-sentinel intrinsic falls back to the stage height.
        assertTrue(
            "the fit must still hand the demo the stage size",
            screen.contains("card.demo(true, Modifier.fillMaxSize())")
        )
        assertTrue(
            "the fit must measure width bounded by the stage",
            screen.contains("maxWidth = stageWidth")
        )
        assertTrue(
            "the fit must ask the scene for its intrinsic height at the stage width",
            screen.contains("measurable.maxIntrinsicHeight(stageWidth)")
        )
        assertTrue(
            "the fit must reject a zero or unbounded-sentinel intrinsic height",
            screen.contains("intrinsicHeight > 0 && intrinsicHeight < Int.MAX_VALUE -> intrinsicHeight")
        )
        assertTrue(
            "the fit must fall back to the stage height",
            screen.contains("else -> stageHeight")
        )
        assertTrue(
            "the fit must measure with the finite intrinsic height",
            screen.contains("maxHeight = measuredHeight")
        )
        assertFalse(
            "the fit must never measure with an unbounded height",
            screen.contains("Constraints.Infinity")
        )
        // Scale is the stage-to-scene ratio on each axis, never above 1, and
        // zero stage or scene sizes fall back to no scaling instead of
        // dividing by zero.
        assertTrue(
            "the fit must guard zero widths",
            screen.contains("stageWidth > 0 && childWidth > 0")
        )
        assertTrue(
            "the fit must guard zero heights",
            screen.contains("stageHeight > 0 && childHeight > 0")
        )
        assertTrue(
            "the fit must scale by the width ratio",
            screen.contains("stageWidth.toFloat() / childWidth")
        )
        assertTrue(
            "the fit must scale by the height ratio",
            screen.contains("stageHeight.toFloat() / childHeight")
        )
        assertTrue(
            "the fit must never scale the demo up",
            screen.contains("minOf(1f, widthScale, heightScale)")
        )
        // The scene is placed at the stage's top-start corner and scaled
        // about that same corner, so its top-left stays put.
        assertTrue(
            "the fit must place the demo with a layer at the origin",
            screen.contains("placeWithLayer(0, 0)")
        )
        assertTrue(
            "the fit must scale the layer on both axes",
            screen.contains("scaleX = scale") && screen.contains("scaleY = scale")
        )
        assertTrue(
            "the fit must scale about the top-start corner",
            screen.contains("transformOrigin = TransformOrigin(0f, 0f)")
        )
    }

    @Test
    fun theFingerTargetsUndoTheStageScale() {
        val kit = source("DemoKit.kt")
        // demoRoot captures the scene root's effective scale: its bounds in
        // root coordinates (post-scale) over its layout size. The public
        // demoRoot/demoTarget signatures the demos call stay unchanged.
        assertTrue(
            "demoRoot must keep its signature",
            kit.contains("internal fun Modifier.demoRoot(targets: DemoTargets): Modifier")
        )
        assertTrue(
            "demoTarget must keep its signature",
            kit.contains("internal fun Modifier.demoTarget(targets: DemoTargets, name: String): Modifier")
        )
        assertTrue(
            "demoRoot must read the root's layout size",
            kit.contains("coordinates.size.width") && kit.contains("coordinates.size.height")
        )
        assertTrue(
            "demoRoot must divide scaled bounds by layout size",
            kit.contains("rootBounds.width / coordinates.size.width") &&
                kit.contains("rootBounds.height / coordinates.size.height")
        )
        assertTrue(
            "demoRoot must guard zero sizes",
            kit.contains("coordinates.size.width > 0 && rootBounds.width > 0f") &&
                kit.contains("coordinates.size.height > 0 && rootBounds.height > 0f")
        )
        // The scale defaults to unscaled, is recorded with the root, and
        // center() divides by it so the finger (drawn inside the scene, in
        // local coordinates) lands on the part it points at.
        assertTrue(
            "targets must default to an unscaled root",
            kit.contains("private var rootScale by mutableStateOf(Offset(1f, 1f))")
        )
        assertTrue(
            "rootAt must record the root scale",
            kit.contains("internal fun rootAt(topLeft: Offset, scale: Offset)")
        )
        assertTrue(
            "center must undo the root scale",
            kit.contains("centre.x / rootScale.x") && kit.contains("centre.y / rootScale.y")
        )
    }

    @Test
    fun theScreenUsesVerticalSectionsAndHorizontalDemos() {
        val screen = source("WhatsNewScreen.kt")
        assertTrue("screen must render sections vertically", screen.contains("LazyColumn"))
        assertTrue("screen must page demos horizontally within a section", screen.contains("HorizontalPager"))
        assertTrue("screen must group by demoSections()", screen.contains("demoSections()"))
        assertTrue("screen must size sections to the viewport height", screen.contains("height(sectionHeight)"))
        assertTrue("stage must fill remaining space for full-screen feel", screen.contains(".weight(1f)"))
    }
}
