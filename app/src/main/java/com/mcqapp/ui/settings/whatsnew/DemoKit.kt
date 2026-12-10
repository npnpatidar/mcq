package com.mcqapp.ui.settings.whatsnew

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mcqapp.util.Logger
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The log tag of the demo kit: an unknown target name is a script bug. */
private const val DEMO_TARGET_TAG = "WhatsNewDemo"

/**
 * The toolkit of the feature demos. A demo is a small scene drawn with the
 * app's own composables and theme tokens, played by a script in a loop:
 *
 *     @Composable
 *     internal fun MyDemo(active: Boolean) {
 *         val finger = remember { DemoFinger() }
 *         val targets = remember { DemoTargets() }
 *         var step by remember { mutableIntStateOf(0) }
 *         DemoLoop(active, finalFrame = { step = LAST; finger.hide() }) {
 *             step = 0
 *             delay(700)
 *             finger.show(targets.center("button") + Offset(0f, 140f))
 *             finger.moveTo(targets.center("button"))
 *             finger.tap()
 *             step = 1
 *             delay(2000)
 *         }
 *         Box(Modifier.fillMaxSize().demoRoot(targets)) {
 *             ... the scene, with .demoTarget(targets, "button") on what the
 *             finger touches
 *             finger.Draw()
 *         }
 *     }
 *
 * No pictures, no gifs, no video: the scene follows the theme, the text size
 * and the language of the app, and a scene that changes never needs a new
 * asset. The finger is theatre — it never dispatches a touch — so the script
 * drives the scene's own state instead.
 *
 * [DemoLoop]'s [active] and its `finalFrame` belong to the kit, not to the
 * page that uses it: today's one caller is what's new, which always runs the
 * script and cancels it on dispose, so the final frame never plays there. It
 * stays for reuse, where a demo can be composed off-screen and that parked
 * state still deserves one honest frame instead of a scene frozen mid-script.
 */
@Composable
internal fun DemoLoop(active: Boolean, finalFrame: suspend () -> Unit, script: suspend () -> Unit) {
    LaunchedEffect(active) {
        if (!active) {
            // The explanatory frame, so a stage that is not running still says
            // what the feature does.
            finalFrame()
            return@LaunchedEffect
        }
        // Lets the scene lay out once, so the targets of the finger are known.
        delay(300)
        while (true) {
            script()
        }
    }
}

/**
 * Where the parts of a scene are, so the [DemoFinger] can move to them. The
 * scene's root registers itself with [demoRoot] and every part the finger will
 * touch with [demoTarget]; both store root coordinates, and [center] reads a
 * part back relative to the scene, so the scene can sit anywhere in the page
 * and the finger still lands on it.
 *
 * [center] returns the stored centre directly: the stage measures every
 * scene at its exact fixed size with no graphics layer, so root coordinates
 * and scene-local coordinates differ only by the scene's origin, which
 * [partAt] already translates away when it records a part.
 *
 * A name the scene never declared is a bug in the script — a typo — and is
 * reported with an error line instead of passing silently: the silent
 * version parked the finger at [Offset.Zero], so the finger stayed hidden
 * and the demo pointed at nothing with no diagnostic anywhere. A part the
 * scene declares but has not laid out yet (a later step of the script, or a
 * part outside the visible frame) is not a bug: [center] still returns
 * [Offset.Zero], and the finger's own zero guard keeps it hidden.
 */
@Stable
internal class DemoTargets {
    /** The scene's own top-left in root coordinates. */
    private var origin by mutableStateOf(Offset.Zero)

    private val bounds = mutableStateMapOf<String, Rect>()

    /**
     * The names the scene declared with [demoTarget], laid out or not. A name
     * outside this set is a typo in the script, so it is worth an error line.
     */
    private val declared = mutableSetOf<String>()

    /** The unknown names already reported: one error line per name, not per frame. */
    private val reported = mutableSetOf<String>()

    /** Where a registered part of the scene is, in the scene's local coordinates. */
    fun center(name: String): Offset {
        val centre = bounds[name]?.center
        if (centre != null) return centre
        // Declared but not laid out: normal while the script moves between
        // steps, and [DemoFinger] keeps the finger hidden on Offset.Zero.
        if (name !in declared && reported.add(name)) {
            Logger.e(
                DEMO_TARGET_TAG,
                "unknown demo target \"$name\": no demoTarget in this scene uses that name"
            )
        }
        return Offset.Zero
    }

    /**
     * Where a registered part of the scene is, in root coordinates: the stored
     * scene-local bounds translated back by the scene's origin. [DemoScroll]
     * reads this against its viewport's root bounds to work out how far to
     * scroll. Null for a name that is not laid out (or never declared, which
     * is reported exactly as [center] reports it).
     */
    fun boundsInRoot(name: String): Rect? {
        val stored = bounds[name]
        if (stored != null) return stored.translate(origin)
        if (name !in declared && reported.add(name)) {
            Logger.e(
                DEMO_TARGET_TAG,
                "unknown demo target \"$name\": no demoTarget in this scene uses that name"
            )
        }
        return null
    }

    /** Called by [demoRoot] when the scene is laid out. */
    internal fun rootAt(topLeft: Offset) {
        origin = topLeft
    }

    /** Called by [demoTarget] when a part of the scene is laid out. */
    internal fun partAt(name: String, rootBounds: Rect) {
        bounds[name] = rootBounds.translate(-origin)
    }

    /** Called by [demoTarget] when the scene composes the part. */
    internal fun declare(name: String) {
        declared.add(name)
    }
}

/**
 * On the root of a scene. Captures the root's top-left in root coordinates,
 * so [DemoTargets.partAt] can translate every part back into scene-local
 * coordinates and [DemoTargets.center] hands the finger the stored centre
 * directly. The stage draws the scene at its exact fixed size with no
 * graphics layer, so there is no scale for the finger to undo.
 */
internal fun Modifier.demoRoot(targets: DemoTargets): Modifier =
    this.onGloballyPositioned { coordinates ->
        targets.rootAt(coordinates.boundsInRoot().topLeft)
    }

/**
 * A scene declares its finger targets as it composes: building the chain
 * records [name] with [DemoTargets] before the part has any size, so
 * [DemoTargets.center] can tell a typo from a part that is declared and not
 * laid out yet. This element carries no layout behaviour of its own — the
 * measurement and the bounds still come from [onGloballyPositioned] below it,
 * exactly as before.
 */
private class DemoTargetName(
    private val targets: DemoTargets,
    private val name: String,
) : Modifier.Element {
    init {
        targets.declare(name)
    }
}

/** On a part of a scene the finger will touch; [name] is what the script taps. */
internal fun Modifier.demoTarget(targets: DemoTargets, name: String): Modifier =
    this.then(DemoTargetName(targets, name))
        .onGloballyPositioned { targets.partAt(name, it.boundsInRoot()) }

/**
 * One scrolling region of a demo scene, owned by the scene that draws it.
 *
 * A scene wraps exactly the region that scrolls on the real screen — a page
 * body, a list, a card body, a dialog's rows — in [viewport], and keeps the
 * chrome around it (top bar, buttons, dialog actions) outside the scroll, as
 * on the real screen. The finger stays outside the scroll container too:
 * `finger.Draw()` remains the last child of the scene root, so it is never
 * scrolled away or clipped by the viewport. A script that must tap a part
 * below the fold scrolls first and only then re-reads the part's centre —
 * the pre-scroll centre of a part laid out below the fold points off-stage,
 * and [DemoTargets.center]'s not-laid-out guard does not cover it, because a
 * part inside a scrolling `Column` is composed and laid out with real
 * off-stage bounds:
 *
 *     scroll.scrollToTarget(targets, TARGET_ROW)  // suspends until settled
 *     finger.moveTo(targets.center(TARGET_ROW))   // re-read after scrolling
 *     finger.tap()
 *
 * Where a gesture is being mimicked, hide the finger for the scroll itself
 * (`finger.hide()` — scroll — `finger.show(centre)`), matching the real
 * "swipe, then tap" reading.
 *
 * Use a scrolling `Column`, not a lazy list, for a region that holds finger
 * targets: a lazy list does not compose below-fold items, so their centre
 * reads as not laid out and the finger silently hides. Composing every row
 * is fine at demo scale.
 */
@Stable
internal class DemoScroll {
    /** The region's own scroll state, remembered by the scene that owns it. */
    val state = ScrollState(0)

    /** The region's bounds in root coordinates, tracked by [viewport]. */
    internal var viewportBoundsInRoot by mutableStateOf(Rect.Zero)

    /**
     * Scrolls [name] to the centre of this region's viewport and suspends
     * until the scroll settles, so the caller can re-read the part's centre
     * with [DemoTargets.center] afterwards and land the finger on it. A part
     * that is not laid out yet, or a viewport that has not been laid out,
     * leaves the scroll where it is.
     */
    suspend fun scrollToTarget(targets: DemoTargets, name: String) {
        val targetBounds = targets.boundsInRoot(name) ?: return
        val viewport = viewportBoundsInRoot
        if (viewport.width <= 0f || viewport.height <= 0f) return
        val destination =
            (state.value + (targetBounds.center.y - viewport.center.y)).toInt()
                .coerceIn(0, state.maxValue)
        state.animateScrollTo(destination)
    }
}

/**
 * The scroll viewport of a [DemoScroll]: tracks the region's bounds in root
 * coordinates for [DemoScroll.scrollToTarget], then scrolls vertically with
 * the scene-owned state. Applied to the region's own node (a `Column` meant
 * to be height-bounded by its parent, e.g. inside `Modifier.weight(1f)`),
 * never to the scene root.
 */
internal fun Modifier.viewport(scroll: DemoScroll): Modifier =
    this.onGloballyPositioned { scroll.viewportBoundsInRoot = it.boundsInRoot() }
        .verticalScroll(scroll.state)

/** The fingertip: 36 dp is the look of a touch, not a pointer. */
private val FINGER_SIZE = 36.dp

/**
 * A finger that moves over a demo and taps, so the demo shows where to touch.
 * Every motion is finite: nothing loops inside the finger, so the script owns
 * the timing and the composition stays idle between its steps.
 */
@Stable
internal class DemoFinger {
    private val x = Animatable(0f)
    private val y = Animatable(0f)
    private val alpha = Animatable(0f)
    private val press = Animatable(0f)
    private val ripple = Animatable(0f)

    suspend fun show(at: Offset) {
        // A target that is not laid out (or not in the scene) would put the
        // finger in the corner, so leave it hidden instead. A name the scene
        // never declared has already been reported by DemoTargets.center.
        if (at == Offset.Zero) return
        x.snapTo(at.x)
        y.snapTo(at.y)
        alpha.animateTo(1f, tween(250))
    }

    suspend fun hide() {
        alpha.animateTo(0f, tween(250))
    }

    suspend fun moveTo(target: Offset, durationMillis: Int = 550) {
        if (target == Offset.Zero) return
        coroutineScope {
            launch { x.animateTo(target.x, tween(durationMillis)) }
            launch { y.animateTo(target.y, tween(durationMillis)) }
        }
        delay(120)
    }

    suspend fun tap() {
        press.animateTo(1f, tween(110))
        coroutineScope {
            launch {
                ripple.snapTo(0f)
                ripple.animateTo(1f, tween(450))
            }
            press.animateTo(0f, tween(160))
        }
    }

    /**
     * Draw last in the scene, so it is above everything.
     *
     * The fingertip is drawn with the theme's inverse pair rather than a fixed
     * white dot with a black outline: the pair is contrasty by construction in
     * both light and dark, so the finger reads on every palette the learner can
     * pick.
     */
    @Composable
    fun Draw() {
        val colors = MaterialTheme.colorScheme
        val radius = with(LocalDensity.current) { FINGER_SIZE.toPx() / 2f }
        Box(
            Modifier
                .offset { IntOffset((x.value - radius).roundToInt(), (y.value - radius).roundToInt()) }
                .size(FINGER_SIZE)
                .alpha(alpha.value),
        ) {
            // The ripple: it grows and fades where the tap lands.
            Box(
                Modifier
                    .fillMaxSize()
                    .scale(1f + ripple.value * 0.9f)
                    .alpha((1f - ripple.value) * 0.4f)
                    .clip(CircleShape)
                    .background(colors.inverseSurface),
            )
            // The fingertip: it shrinks a little under the press.
            Box(
                Modifier
                    .fillMaxSize()
                    .scale(1f - press.value * 0.2f)
                    .clip(CircleShape)
                    .background(colors.inverseSurface)
                    .border(2.dp, colors.inverseOnSurface, CircleShape),
            )
        }
    }
}