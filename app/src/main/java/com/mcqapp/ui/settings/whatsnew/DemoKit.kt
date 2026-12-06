package com.mcqapp.ui.settings.whatsnew

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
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
 * [center] returns scene-local (unscaled) coordinates. The recorded bounds
 * are post-scale root coordinates, but the finger is drawn inside the scene,
 * where its offset is applied before any ancestor scale, so a part's centre
 * is divided by the root's effective scale (captured by [demoRoot]) to hand
 * back the local offset the finger must use. At a scale of 1 the division is
 * the identity, exactly as before.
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

    /** The scene root's effective scale, 1 when the scene is not scaled. */
    private var rootScale by mutableStateOf(Offset(1f, 1f))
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
        val centre = bounds[name]?.center ?: run {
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
        return Offset(centre.x / rootScale.x, centre.y / rootScale.y)
    }

    /** Called by [demoRoot] when the scene is laid out. */
    internal fun rootAt(topLeft: Offset, scale: Offset) {
        origin = topLeft
        rootScale = scale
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
 * On the root of a scene. Alongside the root's top-left it captures the
 * root's effective scale — the size of its bounds in root coordinates (which
 * already include any ancestor graphics-layer scale) over its layout size —
 * so [DemoTargets.center] can undo that scale for the finger. Zero layout or
 * bounds sizes (an unlaid-out or fully clipped scene) keep a scale of 1.
 */
internal fun Modifier.demoRoot(targets: DemoTargets): Modifier =
    this.onGloballyPositioned { coordinates ->
        val rootBounds = coordinates.boundsInRoot()
        val scale = Offset(
            x = if (coordinates.size.width > 0 && rootBounds.width > 0f) {
                rootBounds.width / coordinates.size.width
            } else {
                1f
            },
            y = if (coordinates.size.height > 0 && rootBounds.height > 0f) {
                rootBounds.height / coordinates.size.height
            } else {
                1f
            }
        )
        targets.rootAt(rootBounds.topLeft, scale)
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