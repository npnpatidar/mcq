package com.mcqapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source guards for the zero-display-change countdown refactor.
 *
 * The Robolectric test proves the flow contract; these pin the wiring that
 * keeps the rendered top bar identical and the rich question body out of the
 * tick's recomposition scope.
 */
class TestCountdownDisplayParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/test/$name").readText()

    @Test
    fun theCountdownIsAPublicFlowAndTicksNoLongerRepublishState() {
        val vm = source("TestViewModel.kt")
        assertTrue(
            "the countdown must be its own StateFlow",
            vm.contains("val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()")
        )
        assertTrue(
            "each tick must publish to the countdown flow",
            vm.contains("_remainingSeconds.value = target")
        )
        assertFalse(
            "a tick must never copy the countdown into the shared state",
            vm.contains("_state.update { it.copy(remainingSeconds =")
        )
    }

    @Test
    fun onlyTheSmallTopBarComposableCollectsTheCountdown() {
        val screen = source("TestSessionScreen.kt")
        assertFalse(
            "the screen root must not read a countdown from the shared state",
            screen.contains("state.remainingSeconds")
        )
        assertTrue(
            "the top bar must read the countdown flow",
            screen.contains("TestTimeRemaining(remainingSeconds = viewModel.remainingSeconds)")
        )
        val at = screen.indexOf("private fun TestTimeRemaining")
        assertTrue("the dedicated composable is missing", at >= 0)
        val body = screen.substring(at, screen.indexOf("private fun QuestionHeader", at))
        assertTrue(
            "the new composable must collect the flow itself",
            body.contains("remainingSeconds.collectAsStateWithLifecycle()")
        )
        // The exact same resources, merged semantics and urgent colour as before.
        assertTrue(body.contains("R.string.r2_test_time_remaining"))
        assertTrue(body.contains("R.string.l_02d_02d"))
        assertTrue(body.contains("clearAndSetSemantics { contentDescription = timerLabel }"))
        assertTrue(body.contains("Icons.Default.Timer"))
    }
}
