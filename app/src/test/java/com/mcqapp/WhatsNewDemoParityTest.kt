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
 * section rule), the kit conventions every scene must follow, the stage's
 * height contract, and the two kit contracts the review found only
 * documented — an unknown finger target name, and the reuse-only
 * `finalFrame`.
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
        // The height contract, as the owner ruled it: the measure bound is the
        // scene's own finite intrinsic height, with no cap at the stage height,
        // and the scale below then shrinks the whole scene to fit the stage —
        // the whole scene is visible and nothing is clipped. A scene that
        // scrolls hands the intrinsic query its whole scroll height
        // (Modifier.verticalScroll forwards its intrinsic measurements to its
        // content), so a scrolling scene shrinks with everything else and its
        // content is trimmed to read at a reasonable scale. The scale is
        // pinned below to never go above 1, so the fit only ever shrinks.
        assertFalse(
            "the fit must not cap the measured height at the stage height",
            screen.contains(".coerceAtMost(stageHeight)")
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
     * The version label is a contract, not decoration: a released feature
     * carries the literal version that shipped it, and an unreleased demo
     * carries the current build. `hidden_cards` shipped 0.0.82 — the release
     * notes and the string file's own comment both say so, and the
     * instrumented test pins the same label on the page — so a card that
     * silently moves to `BuildConfig.VERSION_NAME`, or the other way round,
     * fails here.
     */
    @Test
    fun onlyTheReleasedDemoCarriesALiteralVersionLabel() {
        val cards = registryCards()
        assertEquals(
            "exactly one card carries a literal version label",
            listOf("hidden_cards"),
            cards.filter { it.versionLabel.startsWith("\"") }.map { it.id }
        )
        assertEquals(
            "the released card carries the version that shipped it",
            "\"0.0.82\"",
            cards.first { it.id == "hidden_cards" }.versionLabel
        )
        assertEquals(
            "every other card labels itself with the current build",
            cards.size - 1,
            cards.count { it.versionLabel == "BuildConfig.VERSION_NAME" }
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
     * files, so a scene that reads another demo's string cannot hide.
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
        // One fit path: every registered scene is measured through FittedDemo,
        // so the stage's height contract applies to each of the 52.
        assertTrue("the stage must fit each demo through one wrapper", screen.contains("FittedDemo(card)"))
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
     * The height contract, both sides of the same rule: the fit measures a
     * scene at the scene's own finite intrinsic height and scales the whole
     * scene to the stage, so nothing is clipped — and a scene that scrolls an
     * inner block hands that intrinsic query the block's full scroll height
     * (`Modifier.verticalScroll` forwards its intrinsic measurements to its
     * content), which is why a scrolling scene's content is trimmed.
     *
     * Two claims are pinned, and both are checked against the code that has to
     * carry them instead of against the file as a whole — a bound token left
     * anywhere else in a file proves nothing:
     *
     * 1. The bound itself is read from `FittedDemo`'s own body: the intrinsic
     *    query at the stage width, the zero and unbounded-sentinel rejection,
     *    the stage-height fallback, the bound handed to `measure`, no cap at
     *    the stage height, no unbounded constraint, and a scale that never
     *    goes above 1.
     * 2. Each `verticalScroll(` site keeps a height bound on that node's own
     *    modifier chain, so a scrolling scene shows the top of a bounded list
     *    rather than an unbounded one.
     *
     * The check is a source-level proxy — no Compose measurement is possible
     * here (the unit-test classpath has no `androidx.compose.ui.test`, and
     * Robolectric cannot run on this ARM64 host), so a rendered height stays a
     * CI/device question. Scenes that cut their content to fit, as the brief
     * prefers, simply drop out of this list.
     */
    @Test
    fun aSceneThatScrollsDrawsAHeightBoundedViewport() {
        val screen = source("WhatsNewScreen.kt")
        // Claim 1: the bound lives in the fit's own body, and nowhere else in
        // the file has to be read to find it. `FittedDemo` is the last function
        // in the file, so this region is its body and its trailing content.
        val fit = screen.substringAfter("private fun FittedDemo(")
        assertTrue(
            "the fit must ask the scene for its intrinsic height at the stage width",
            fit.contains("measurable.maxIntrinsicHeight(stageWidth)")
        )
        assertTrue(
            "the fit must reject a zero or unbounded-sentinel intrinsic height",
            fit.contains("intrinsicHeight > 0 && intrinsicHeight < Int.MAX_VALUE")
        )
        assertTrue(
            "the fit must fall back to the stage height",
            fit.contains("else -> stageHeight")
        )
        assertTrue(
            "the fit must measure with the scene's own finite height",
            fit.contains("maxHeight = measuredHeight")
        )
        assertFalse(
            "the fit must not cap the measure bound at the stage height",
            fit.contains(".coerceAtMost(stageHeight)")
        )
        assertFalse(
            "the fit must never measure with an unbounded height",
            fit.contains("Constraints.Infinity")
        )
        assertTrue(
            "the fit must scale the whole scene to the stage",
            fit.contains("minOf(1f, widthScale, heightScale)")
        )
        // Claim 2: the bound sits on the scrolling node's own chain, found by
        // walking back from each scroll site to the chain's start.
        val bounds = listOf(
            "weight(",
            ".heightIn(",
            ".height(",
            ".sizeIn(",
            ".requiredHeightIn(",
        )
        sceneFiles()
            .filter { it.readText().contains("verticalScroll(") }
            .forEach { file ->
                val text = file.readText()
                Regex("verticalScroll\\(").findAll(text).forEach { match ->
                    val site = match.range.first
                    // Generous, because a comment on the chain can sit between
                    // the chain's start and the scroll site; the window still
                    // ends at the site, so only that node's chain is read.
                    val windowStart = (site - 600).coerceAtLeast(0)
                    val chainStart = windowStart +
                        text.substring(windowStart, site).lastIndexOf("Modifier")
                    assertTrue(
                        "${file.name} scrolls a node whose modifier chain does not start in view",
                        chainStart >= 0
                    )
                    // A little way past the site too: the bound can sit before
                    // or after the scroll on the same chain.
                    val node = text.substring(
                        chainStart,
                        (site + 140).coerceAtMost(text.length)
                    )
                    assertTrue(
                        "${file.name} scrolls an inner block without bounding its height",
                        bounds.any { node.contains(it) }
                    )
                }
            }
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
