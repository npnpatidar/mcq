package com.mcqapp

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.test.TestUiState
import com.mcqapp.ui.test.TestViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.Collections

/**
 * The exam countdown used to be a field of the shared state, republished every
 * second, so the screen root re-composed the whole question body (passage,
 * stem, options and images) on each tick. It now rides its own StateFlow.
 *
 * Both halves are pinned here: the shared state flow is *identical* across
 * ticks (no new instance, no emission), while the countdown emits the very
 * same sequence of values the state field used to carry.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class TestSessionCountdownIsolationTest {

    private lateinit var app: McqApplication

    @get:Rule
    val watchdog = HangWatchdogRule(seconds = 90)

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext<Context>() as McqApplication
    }

    @After
    fun tearDown() {
        try {
            clearProgressWithoutBlockingMain()
            AppDatabase::class.java
                .getDeclaredField("INSTANCE")
                .apply { isAccessible = true }
                .set(null, null)
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** Same non-blocking clear as the other test-session Robolectric tests. */
    private fun clearProgressWithoutBlockingMain() {
        val done = CompletableDeferred<Unit>()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repository.clearTestProgress()
            } finally {
                done.complete(Unit)
            }
        }
        repeat(600) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done.isCompleted) return
            Thread.sleep(5)
        }
        assertTrue("clearTestProgress() never completed", done.isCompleted)
    }

    private fun awaitCondition(condition: () -> Boolean): Boolean {
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return true
            Thread.sleep(5)
        }
        return condition()
    }

    /**
     * `idleFor` advances Robolectric's virtual clock but gives the IO collectors
     * no real thread time, so on a loaded runner their lists can still be a
     * tick behind when the assertions run. Pump the looper *and* yield until
     * the countdown collector has caught up and neither list changes for a few
     * rounds. A late state emission — the regression — ends the wait early and
     * is reported by the assertion below.
     */
    private fun pumpUntilCollectorsSettle(
        stateEmissions: MutableList<TestUiState>,
        countdownEmissions: MutableList<Int>,
        stateCount: Int,
        targetCountdownCount: Int,
        quietRounds: Int = 8,
        timeoutMillis: Long = 15_000L
    ) {
        // Wall-clock deadline instead of a fixed poll count: on a loaded runner
        // the IO collectors need more real time to catch up than 400 * 5ms
        // allows. The loop still exits as soon as both lists have settled.
        val deadlineNanos = System.nanoTime() + Duration.ofMillis(timeoutMillis).toNanos()
        var lastState = -1
        var lastCountdown = -1
        var quiet = 0
        while (System.nanoTime() < deadlineNanos) {
            shadowOf(Looper.getMainLooper()).idle()
            val stateSize = stateEmissions.size
            val countdownSize = countdownEmissions.size
            if (stateSize != stateCount) return
            if (countdownSize >= targetCountdownCount &&
                stateSize == lastState && countdownSize == lastCountdown
            ) {
                if (++quiet >= quietRounds) return
            } else {
                quiet = 0
            }
            lastState = stateSize
            lastCountdown = countdownSize
            Thread.sleep(5)
        }
        assertTrue(
            "the countdown collector never caught up with the ticks",
            countdownEmissions.size >= targetCountdownCount
        )
    }

    private fun seed() = runBlocking {
        app.repository.ensurePaperAndCategory("p1", "Timed paper", "c1", "Cat")
        repeat(3) { i ->
            app.repository.saveQuestion(
                Question(
                    id = "q$i",
                    categoryId = "c1",
                    elements = listOf(ContentElement.TextElement("Q q$i")),
                    options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
                    correctOptionIds = setOf("a")
                )
            )
        }
    }

    @Test
    fun aTickPublishesTheCountdownButNeverTheSharedState() {
        seed()
        // Four minutes: far enough from both warning thresholds that a warning
        // cannot add a legitimate state emission during the three observed ticks.
        val vm = TestViewModel(app, "p1", listOf("c1"), durationMinutes = 4)
        assertTrue(awaitCondition { !vm.state.value.loading && vm.state.value.currentQuestion != null })

        val stateEmissions = Collections.synchronizedList(mutableListOf<TestUiState>())
        val countdownEmissions = Collections.synchronizedList(mutableListOf<Int>())
        val stateCollector = CoroutineScope(Dispatchers.IO).launch {
            vm.state.collect { stateEmissions.add(it) }
        }
        val countdownCollector = CoroutineScope(Dispatchers.IO).launch {
            vm.remainingSeconds.collect { countdownEmissions.add(it) }
        }
        try {
            assertTrue(
                awaitCondition {
                    stateEmissions.isNotEmpty() && countdownEmissions.isNotEmpty()
                }
            )
            val stateBefore = vm.state.value
            val stateCount = stateEmissions.size
            val countdownBefore = vm.remainingSeconds.value
            val countdownCount = countdownEmissions.size
            assertTrue("a running countdown is required for this test", countdownBefore > 3)

            val expected = (1..3).map { countdownBefore - it }
            expected.forEachIndexed { index, expectedSeconds ->
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
                assertEquals("tick ${index + 1} must keep the old value", expectedSeconds, vm.remainingSeconds.value)
                assertSame(
                    "a countdown tick must not republish the shared state",
                    stateBefore,
                    vm.state.value
                )
            }
            // Both collectors run on Dispatchers.IO: wait for the countdown
            // list to receive every tick, and for the state list to stay quiet,
            // before asserting on the lists themselves.
            pumpUntilCollectorsSettle(
                stateEmissions,
                countdownEmissions,
                stateCount,
                countdownCount + expected.size
            )
            assertEquals("the state flow must not emit on a tick", stateCount, stateEmissions.size)
            assertTrue(
                "the countdown emitted fewer values than the ticks",
                countdownEmissions.size >= countdownCount + expected.size
            )
            assertEquals(
                "the countdown must emit the old per-second sequence",
                expected,
                countdownEmissions.subList(countdownCount, countdownCount + expected.size)
            )
        } finally {
            stateCollector.cancel()
            countdownCollector.cancel()
        }
    }
}
