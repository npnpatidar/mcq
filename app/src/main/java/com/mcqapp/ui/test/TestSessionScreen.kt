package com.mcqapp.ui.test

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.ui.theme.verdictColors
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import android.app.Application
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.AnswerReview
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.ExamMode
import com.mcqapp.domain.Feedback
import com.mcqapp.domain.Question
import com.mcqapp.domain.Scoring
import com.mcqapp.domain.SubmitSummary
import com.mcqapp.domain.TestPlan
import com.mcqapp.ui.TestViewModelFactory
import com.mcqapp.ui.common.LocalAnnouncer
import com.mcqapp.ui.haptics.rememberHaptics
import com.mcqapp.ui.study.StudyKey
import com.mcqapp.ui.study.StudyKeyAction
import com.mcqapp.util.Logger
import com.mcqapp.util.ContentElements
import com.mcqapp.util.QuestionImage
import com.mcqapp.R

/** The three ways the top-bar arrow can resolve, mirroring system Back. */
internal enum class TestBackAction { CLOSE_PALETTE, CONFIRM_SUBMIT, POP }

/**
 * The arrow's decision, kept pure so it can be tested without a Compose host.
 * System Back closes an open palette; the top-bar arrow must do the same rather
 * than pop the test out from under an open overlay. The mid-save guard is
 * unchanged: `backConfirmsSubmit` is false while saving, and `popBack()` itself
 * refuses to navigate, so an in-flight attempt is never discarded.
 */
internal fun testBackAction(
    showPalette: Boolean,
    backConfirmsSubmit: Boolean,
    saving: Boolean
): TestBackAction = when {
    showPalette -> TestBackAction.CLOSE_PALETTE
    // Mid-save the arrow must never open the confirmation: popBack() is the
    // guarded no-op that keeps the screen-scoped ViewModel owning the write.
    saving || !backConfirmsSubmit -> TestBackAction.POP
    else -> TestBackAction.CONFIRM_SUBMIT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestSessionScreen(
    repository: McqRepository,
    paperId: String,
    categoryIds: List<String>,
    mistakesOnly: Boolean = false,
    drillCount: Int = 0,
    drillMinutes: Int = 0,
    durationMinutes: Int = com.mcqapp.domain.ExamTiming.USE_PAPER_DURATION,
    /** Bounded-Test selector name, or blank for a legacy deep link. */
    testType: String = "",
    /** Requested length, or 0 for a legacy deep link. */
    requestedCount: Int = 0,
    /** Exclusion rule name, or blank for NONE. */
    exclusionMode: String = "",
    /** Weakest/Mixed breadth name, or blank for the medium default. */
    breadth: String = "",
    /** Custom type's choice (phase 3: tag or difficulty name). */
    variant: String = "",
    navController: NavController
) {
    val context = LocalContext.current
    val viewModel: TestViewModel = viewModel(
        key = "test-$paperId-${categoryIds.joinToString(",")}-mistakes=$mistakesOnly" +
            "-drill=$drillCount/$drillMinutes-minutes=$durationMinutes" +
            "-type=$testType-count=$requestedCount-exclusion=$exclusionMode-breadth=$breadth-variant=$variant",
        factory = TestViewModelFactory(
            context.applicationContext as Application,
            paperId,
            categoryIds,
            mistakesOnly,
            drillCount,
            drillMinutes,
            durationMinutes,
            testType,
            requestedCount,
            exclusionMode,
            breadth,
            variant
        )
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val liveDwell by viewModel.liveDwell.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()

    // Load and save failures already render inline with Retry/Try again; speak
    // them as well so the failure is not silent for screen-reader users.
    val announcer = LocalAnnouncer.current
    LaunchedEffect(state.loadError) {
        state.loadError?.let { announcer.announce(it) }
    }
    LaunchedEffect(state.saveError) {
        state.saveError?.let { announcer.announce(it) }
    }
    LaunchedEffect(state.saveExitError) {
        state.saveExitError?.let { announcer.announce(it) }
    }
    // The countdown itself is deliberately NOT spoken each tick — live regions
    // must not read a ticking timer. Speak each threshold warning once, when it
    // first appears; `warnedThresholds` in the ViewModel keeps it from re-firing
    // and the warning text itself is the 60-second (and 5-minute) announcement.
    LaunchedEffect(state.timeWarning) {
        state.timeWarning?.let { announcer.announce(it) }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_RESUME -> viewModel.onAppForegrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.attemptId) {
        state.attemptId?.let { id ->
            navController.navigate(com.mcqapp.ui.navigation.resultsRoute(id)) {
                popUpTo("library") { inclusive = false }
            }
        }
    }

    // Every way off this screen has to agree: once submit() has set `saving`,
    // the screen-scoped ViewModel is the only owner of the in-flight attempt
    // write. Popping now clears it and cancels the write (the Room transaction
    // rolls back), so navigation is a no-op until the attempt is durable. After
    // the save lands the very same call pops normally.
    // dropUnlessResumed at the definition (main composition, so the dialog
    // caller is covered too): a second tap while exiting must not pop one
    // destination too many, exactly as on Browse's back arrow.
    val popBack = dropUnlessResumed {
        if (!state.saving && !state.exiting) navController.popBackStack()
    }

    // Save & exit always lands on Library, even when the Test was opened from
    // Results as a retake: popping to the library destination drops every
    // screen above it so the unfinished-test card is the next thing seen.
    val exitTest: () -> Unit = {
        viewModel.saveAndExit {
            navController.popBackStack("library", inclusive = false)
        }
    }

    // Saveable, not remember: a rotation mid-exam must not resurrect dealt-with
    // state. The ungraded dialog reappeared on every rotation even after
    // Continue was chosen (and its being open re-paused dwell each time).
    var showPalette by rememberSaveable { mutableStateOf(false) }
    var showSubmitDialog by rememberSaveable { mutableStateOf(false) }
    var ungradedDismissed by rememberSaveable { mutableStateOf(false) }
    val ungradedTotal = state.ungradedTotal
    val resumeOffer = state.resumeOffer
    if (resumeOffer != null) {
        val answered = resumeOffer.selections.count { it.value.isNotEmpty() }
        val minutes = resumeOffer.remainingSeconds / 60
        val seconds = resumeOffer.remainingSeconds % 60
        // Fewer surviving ids than a real test, or a snapshot from before the
        // bounded-Test metadata (section 7.6): the dialog must say what the
        // resume would actually run instead of offering it as a normal test.
        val short = state.resumeOfferCount < TestPlan.MIN_LENGTH
        val legacy = state.resumeOfferLegacy
        AlertDialog(
            onDismissRequest = { /* explicit choice required */ },
            title = {
                Text(
                    stringResource(
                        when {
                            legacy -> R.string.resume_legacy_attempt
                            short -> R.string.resume_short_attempt
                            else -> R.string.resume_previous_attempt
                        }
                    )
                )
            },
            text = {
                Column {
                    Text(
                        if (resumeOffer.totalSeconds > 0) {
                            pluralStringResource(
                                R.plurals.resume_saved_with_time_text,
                                answered,
                                answered,
                                minutes,
                                seconds
                            )
                        } else {
                            pluralStringResource(
                                R.plurals.resume_saved_text,
                                answered,
                                answered
                            )
                        }
                    )
                    if (short || legacy) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(
                                if (legacy) {
                                    R.string.resume_legacy_text
                                } else {
                                    R.string.resume_short_text
                                },
                                state.resumeOfferCount
                            )
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.resume() }) {
                    Text(
                        if (short || legacy) {
                            pluralStringResource(R.plurals.resume_with_n, state.resumeOfferCount, state.resumeOfferCount)
                        } else {
                            stringResource(R.string.resume)
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.discardResume() }) {
                    Text(
                        stringResource(
                            if (short || legacy) {
                                R.string.start_new_test
                            } else {
                                R.string.start_fresh
                            }
                        )
                    )
                }
            }
        )
    }
    if (!state.loading && ungradedTotal > 0 && !ungradedDismissed) {
        AlertDialog(
            onDismissRequest = { ungradedDismissed = true },
            title = { Text(stringResource(R.string.questions_without_an_answer_key)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.ungraded_practice_note,
                        ungradedTotal,
                        ungradedTotal
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { ungradedDismissed = true }) { Text(stringResource(R.string.continue_label)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        ungradedDismissed = true
                        popBack()
                    }
                ) { Text(stringResource(R.string.go_back)) }
            }
        )
    }

    val ungradedBlocking = !state.loading && ungradedTotal > 0 && !ungradedDismissed
    val questionVisible =
        !state.loading &&
            state.loadError == null &&
            state.currentQuestion != null &&
            !showPalette &&
            !showSubmitDialog &&
            !state.reviewOpen &&
            resumeOffer == null &&
            !state.exiting &&
            !ungradedBlocking
    LaunchedEffect(questionVisible) {
        viewModel.setQuestionVisible(questionVisible)
    }

    // Back inside a live sitting is the test's own "finish" affordance: it
    // opens the same submit confirmation the Submit button does, instead of
    // dropping the learner out with the paper ungraded. An overlay keeps its
    // own back handling; while a submit is in flight there is nothing to
    // confirm — but Back must still be *consumed*, or it falls through to the
    // NavController, which would pop the destination and cancel the write.
    val backConfirmsSubmit =
        questionVisible && !state.submitted && !state.saving && !state.exiting
    BackHandler(enabled = state.saving || state.exiting || backConfirmsSubmit) {
        // Mid-attempt-save and mid-exit-save Back is consumed but does nothing:
        // falling through to the NavController would clear the screen-scoped
        // ViewModel and cancel the write in flight.
        if (!state.saving && !state.exiting && backConfirmsSubmit) {
            showSubmitDialog = true
        }
    }

    // Keyboard shortcuts mirror Study: Space shows the answer then advances,
    // arrows move between questions, and digits are inert because a test has
    // no grade. Focus is requested on the question surface and keys are ignored
    // while a dialog/overlay owns the screen or the result is being saved. The
    // mode flags go through TestKeyboard's reveal gate — the same ExamMode rule
    // the on-screen button uses — so Strict-mode Space cannot expose an answer.
    // Auto-advance stays entirely in the ViewModel.
    val keyFocus = remember { FocusRequester() }
    val keyboardBlocked = state.loading || state.loadError != null ||
        resumeOffer != null || ungradedBlocking || showSubmitDialog ||
        state.reviewOpen || showPalette || state.saving || state.submitted ||
        state.exiting || state.currentQuestion == null
    LaunchedEffect(keyboardBlocked) {
        if (!keyboardBlocked) keyFocus.requestFocus()
    }
    fun onTestKey(event: KeyEvent): Boolean {
        if (event.nativeKeyEvent.action != android.view.KeyEvent.ACTION_DOWN) return false
        if (event.nativeKeyEvent.isCtrlPressed ||
            event.nativeKeyEvent.isAltPressed ||
            event.nativeKeyEvent.isMetaPressed
        ) return false
        if (keyboardBlocked) return false
        val key = when (event.nativeKeyEvent.keyCode) {
            android.view.KeyEvent.KEYCODE_SPACE -> StudyKey.SPACE
            android.view.KeyEvent.KEYCODE_1 -> StudyKey.ONE
            android.view.KeyEvent.KEYCODE_2 -> StudyKey.TWO
            android.view.KeyEvent.KEYCODE_3 -> StudyKey.THREE
            android.view.KeyEvent.KEYCODE_4 -> StudyKey.FOUR
            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> StudyKey.LEFT
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> StudyKey.RIGHT
            else -> StudyKey.OTHER
        }
        return when (TestKeyboard.action(key, state.isCurrentRevealed, state.practiceMode, state.strictMode)) {
            StudyKeyAction.NONE -> false
            StudyKeyAction.REVEAL -> {
                viewModel.revealCurrent()
                true
            }
            StudyKeyAction.NEXT -> {
                viewModel.next()
                true
            }
            StudyKeyAction.SELECT_PREVIOUS_OPTION -> {
                viewModel.previous()
                true
            }
            StudyKeyAction.SELECT_NEXT_OPTION -> {
                viewModel.next()
                true
            }
            // A test never grades, so these are unreachable from TestKeyboard.
            else -> false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = state.paper?.title ?: stringResource(R.string.test)
                    // One ellipsized line, as in Browse: maxLines alone clips
                    // mid-word and the uncut title must remain spoken.
                    Text(
                        title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .testTag("test-paper-title")
                            .semantics { contentDescription = title }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            // Same gesture as system Back: an open palette is
                            // dismissed first; otherwise confirm rather than
                            // drop a half-done paper. Mid-save resolves to POP,
                            // which popBack() turns into a no-op so the
                            // in-flight attempt is never cancelled.
                            when (testBackAction(showPalette, backConfirmsSubmit, state.saving)) {
                                TestBackAction.CLOSE_PALETTE -> showPalette = false
                                TestBackAction.CONFIRM_SUBMIT -> showSubmitDialog = true
                                TestBackAction.POP -> popBack()
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (!state.loading && state.loadError == null &&
                        state.resumeOffer == null && !state.submitted
                    ) {
                        // The non-destructive way out of a live test: keep the
                        // resume snapshot, drop nothing, submit nothing. The
                        // ViewModel calls back only after the snapshot landed,
                        // so the pop cannot cancel an in-flight DataStore edit.
                        val saveExitLabel = stringResource(R.string.test_ux_save_and_exit)
                        TextButton(
                            onClick = exitTest,
                            enabled = !state.saving && !state.exiting,
                            modifier = Modifier
                                .testTag("test-save-and-exit")
                                .semantics { contentDescription = saveExitLabel }
                        ) { Text(saveExitLabel) }
                    }
                    if (state.totalSeconds > 0) {
                        // Own composable, reading the countdown's own flow: the
                        // tick invalidates this readout alone, not the shared
                        // state collected at the screen root (and the rich card
                        // body in its scope). Same label, colours and layout.
                        TestTimeRemaining(remainingSeconds = viewModel.remainingSeconds)
                    }
                    val question = state.currentQuestion
                    if (question != null) {
                        if (ExamMode.canFlag(state.strictMode)) {
                            // The result is being saved (or already is): the real
                            // guard lives in the view model, this only keeps the
                            // control from promising otherwise.
                            val flagged = question.id in state.flagged
                            val flagState = stringResource(
                                if (flagged) R.string.r2_test_flagged else R.string.r2_test_unflagged
                            )
                            IconToggleButton(
                                checked = flagged,
                                onCheckedChange = { checked ->
                                    haptics.toggle(checked)
                                    viewModel.toggleFlag()
                                },
                                enabled = !(state.saving || state.submitted || state.exiting),
                                modifier = Modifier.semantics { stateDescription = flagState }
                            ) {
                                Icon(
                                    Icons.Default.Flag,
                                    contentDescription = stringResource(R.string.flag_question),
                                    tint = if (flagged) verdictColors().tricky
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        val bookmarked = question.id in state.bookmarked
                        val bookmarkState = stringResource(
                            if (bookmarked) R.string.r2_test_bookmarked
                            else R.string.r2_test_not_bookmarked
                        )
                        IconToggleButton(
                            checked = bookmarked,
                            onCheckedChange = { checked ->
                                haptics.toggle(checked)
                                viewModel.toggleBookmarkCurrent()
                            },
                            enabled = !(state.saving || state.submitted || state.exiting),
                            modifier = Modifier.semantics { stateDescription = bookmarkState }
                        ) {
                            Icon(
                                if (bookmarked) Icons.Default.Bookmark
                                else Icons.Default.BookmarkBorder,
                                contentDescription = stringResource(R.string.bookmark_question),
                                tint = if (bookmarked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (state.loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.loading))
            }
            return@Scaffold
        }

        state.loadError?.let { error ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = { viewModel.retry() }) { Text(stringResource(R.string.retry)) }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { popBack() }) { Text(stringResource(R.string.go_back)) }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .focusRequester(keyFocus)
                .focusable(true)
                .onKeyEvent(::onTestKey)
                .testTag("test-keyboard-surface")
        ) {
            // The palette is an inline Card, not a dialog, so nothing consumed
            // system Back while it was open and the NavController popped the
            // whole test. Close the palette first; the submit-confirm handler
            // above still owns Back once the palette is gone.
            BackHandler(enabled = showPalette) { showPalette = false }
            if (showPalette) {
                QuestionPalette(
                    state = state,
                    showFeedback = ExamMode.paletteShowsFeedback(state.strictMode),
                    onPick = { index ->
                        haptics.tick()
                        viewModel.goTo(index)
                        showPalette = false
                    }
                )
            }

            // Finding 3: the saved test is only taken over on the first answer,
            // but the learner is told now, while the saved work still exists.
            // "Keep the saved test" leaves without writing anything; the card on
            // Library/History then resumes it from its own route.
            if (state.replaceNotice) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("test-replace-notice"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.test_ux_replace_notice),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Row {
                            TextButton(onClick = { popBack() }) {
                                Text(stringResource(R.string.test_ux_replace_keep))
                            }
                            TextButton(onClick = { viewModel.dismissReplaceNotice() }) {
                                Text(stringResource(R.string.test_ux_replace_dismiss))
                            }
                        }
                    }
                }
            }

            state.timeWarning?.let { warning ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            warning,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.dismissTimeWarning() }) {
                            Text(stringResource(R.string.dismiss))
                        }
                    }
                }
            }

            state.saveError?.let { error ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            error,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f)
                        )
                        // The snapshot is still on disk, so the only thing
                        // standing between the user and their result is this.
                        TextButton(
                            onClick = {
                                viewModel.dismissSaveError()
                                viewModel.submit()
                            },
                            enabled = !state.saving
                        ) {
                            Text(if (state.saving) stringResource(R.string.saving) else stringResource(R.string.retry))
                        }
                    }
                }
            }

            state.saveExitError?.let { error ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("test-save-exit-error"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            error,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f)
                        )
                        // Retrying re-runs the same snapshot write; nothing has
                        // been submitted and the clocks are running again.
                        TextButton(
                            onClick = {
                                viewModel.dismissSaveExitError()
                                exitTest()
                            }
                        ) { Text(stringResource(R.string.retry)) }
                    }
                }
            }

            // A large paper writes its result rows in batches; show how far it
            // got instead of an indeterminate spinner that can sit for minutes.
            if (state.saving && state.saveTotal > 0) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            stringResource(R.string.saving_progress_text, state.saveDone, state.saveTotal),
                            style = MaterialTheme.typography.labelMedium
                        )
                        LinearProgressIndicator(
                            progress = { state.saveDone.toFloat() / state.saveTotal },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        )
                    }
                }
            }

            val question = state.currentQuestion
            if (question == null) {
                // An empty order really is empty. A null card over a non-empty
                // order is either the first resolve still in flight (spinner)
                // or an id that no longer resolves (currentUnavailable). In the
                // latter case an eternal spinner used to freeze the countdown —
                // timerShouldRun requires a question, so the exam could never
                // reach auto-submit. Offer Skip (continue) and Submit instead.
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.questionCount == 0) {
                        Text(stringResource(R.string.no_questions_in_this_selection))
                    } else if (!state.currentUnavailable) {
                        CircularProgressIndicator()
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.r2_test_question_unavailable))
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { viewModel.next() }) {
                                Text(stringResource(R.string.r2_test_skip_question))
                            }
                            Spacer(Modifier.height(4.dp))
                            // Skip at the last slot is a no-op; Submit is always
                            // reachable so the sitting can be finished.
                            Button(onClick = { showSubmitDialog = true }) {
                                Text(stringResource(R.string.submit_test_2))
                            }
                        }
                    }
                }
                return@Scaffold
            }

            // The question body scrolls; the scroll state must not outlive the
            // question it belongs to, or question N+1 opens at question N's
            // offset (consolidated_bugs.md F8).
            val scrollState = rememberScrollState()
            LaunchedEffect(question.id) { scrollState.scrollTo(0) }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(16.dp)
            ) {
                // Own composable, and it reads the dwell clock from its own
                // flow: a read of `state` here would put the per-second tick
                // in this scope and re-execute the whole question body below,
                // including every image.
                QuestionHeader(
                    index = state.currentIndex,
                    total = state.questionCount,
                    marks = question.marks,
                    liveDwell = viewModel.liveDwell,
                    dwellActive = state.dwellActive,
                    onToggleDwellPause = { viewModel.toggleDwellPause() }
                )
                val practice = ExamMode.effectivePractice(state.practiceMode, state.strictMode)
                if (practice) {
                    Text(
                        stringResource(R.string.practice_answers_shown_instantly),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (state.strictMode) {
                    Text(
                        stringResource(R.string.strict_exam_aids_hidden_until_submit),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                // A bounded Test names its type and length (§7.7); a legacy
                // deep link keeps the old Mistakes/drill banners.
                val boundedType = state.testType
                if (!boundedType.isNullOrBlank() && state.requestedCount > 0) {
                    val shown = state.questionCount
                    val asked = state.requestedCount
                    // The practice badge names the type the plan actually ran,
                    // so a resumed focus session is never mislabelled Random.
                    val bounded = com.mcqapp.domain.TestType.entries
                        .firstOrNull { it.name == boundedType }
                    Text(
                        when {
                            shown < com.mcqapp.domain.TestPlan.MIN_LENGTH ->
                                pluralStringResource(R.plurals.test_banner_short, shown, shown)
                            bounded == com.mcqapp.domain.TestType.MISTAKES ->
                                pluralStringResource(
                                    R.plurals.test_banner_mistakes, minOf(asked, shown), minOf(asked, shown)
                                )
                            // Everything except a plain Random run names its
                            // type: the focus selectors, Balanced, the
                            // phase-3 custom types (Bookmarked, Tag, Authored
                            // difficulty, Slowest, Fixed panel) and Blueprint.
                            // Falling
                            // through to the Random banner mislabelled a Tag
                            // run as "Random · N questions" (plan §9.2).
                            // A representative type (Balanced, Blueprint) is a
                            // mock on the result page, so the banner must not
                            // call it Practice; only a real practice type gets
                            // that badge.
                            // A blueprint names itself as well as its type: two
                            // blueprint mocks of the same length are different
                            // tests (exam_blueprint §9.3).
                            bounded == com.mcqapp.domain.TestType.BLUEPRINT &&
                                !state.blueprintLabel.isNullOrBlank() -> stringResource(
                                R.string.test_banner_blueprint,
                                state.blueprintLabel.orEmpty(),
                                minOf(asked, shown)
                            )
                            bounded != null &&
                                bounded != com.mcqapp.domain.TestType.RANDOM &&
                                bounded.isRepresentative -> stringResource(
                                R.string.test_banner_mock,
                                stringResource(com.mcqapp.ui.common.testTypeLabelRes(bounded)),
                                minOf(asked, shown)
                            )
                            bounded != null &&
                                bounded != com.mcqapp.domain.TestType.RANDOM -> stringResource(
                                R.string.test_banner_practice,
                                stringResource(com.mcqapp.ui.common.testTypeLabelRes(bounded)),
                                minOf(asked, shown)
                            )
                            else ->
                                pluralStringResource(
                                    R.plurals.test_banner_random, minOf(asked, shown), minOf(asked, shown)
                                )
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    if (shown > asked) {
                        // A passage block crossed the requested cut: whole
                        // blocks are shown rather than splitting one.
                        Text(
                            stringResource(R.string.drill_overshoot_shown, asked, shown),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    } else if (shown < asked) {
                        // A clamp, a short scope or a deleted id left the run
                        // smaller than the request; say so instead of silently
                        // showing a different length.
                        Text(
                            stringResource(R.string.test_asked_shown, asked, shown),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                if (state.mistakesOnly && boundedType.isNullOrBlank()) {
                    Text(
                        stringResource(R.string.mistakes_round_previously_missed_questions),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (state.isDrill) {
                    Text(
                        pluralStringResource(R.plurals.drill_banner_text, state.questionCount, state.questionCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    if (state.drillRequested > 0 && state.questionCount > state.drillRequested) {
                        // A passage block crossed the requested cut (D1):
                        // whole blocks are shown rather than splitting one.
                        Text(
                            stringResource(
                                R.string.drill_overshoot_shown,
                                state.drillRequested,
                                state.questionCount
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                if (question.isMultiCorrect) {
                    Text(
                        stringResource(R.string.multiple_correct_select_all_that_apply),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (question.correctOptionIds.isEmpty()) {
                    Text(
                        stringResource(R.string.no_answer_key_not_scored),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Spacer(Modifier.height(8.dp))
                // The passage the question reads from. Repeated on every member
                // rather than sticky: the question column scrolls as one, so the
                // context is always above the stem (D8 philosophy — each question
                // stays self-contained).
                state.currentPassage?.let { passage ->
                    PassageCard(passage = passage)
                    Spacer(Modifier.height(8.dp))
                }
                ContentElements(question.elements, textStyle = MaterialTheme.typography.titleMedium)
                QuestionImage(
                    src = question.image,
                    contentDescription = stringResource(R.string.question_image),
                    modifier = Modifier.padding(top = 8.dp)
                )

                Spacer(Modifier.height(16.dp))
                val questionUngraded = question.correctOptionIds.isEmpty()
                val manuallyRevealed = question.id in state.revealed
                question.options.forEach { option ->
                    val selected = option.id in (state.selections[question.id] ?: emptySet())
                    val revealed = Feedback.liveReveal(
                        practice, manuallyRevealed, questionUngraded
                    )
                    val isCorrectOption = option.id in question.correctOptionIds
                    OptionRow(
                        text = option.text,
                        elements = option.elements,
                        image = option.image,
                        selected = selected,
                        revealed = revealed,
                        isCorrectOption = isCorrectOption,
                        multi = question.isMultiCorrect,
                        // Saving the scored attempt or exiting: no more edits,
                        // visual as well as logical (the VM refuses them too).
                        enabled = !(state.saving || state.submitted || state.exiting),
                        onClick = { viewModel.toggleOption(option.id) }
                    )
                    Spacer(Modifier.height(8.dp))
                }

                if (Feedback.showExplanation(practice, manuallyRevealed)) {
                    Spacer(Modifier.height(8.dp))
                    ExplanationCard(question = question)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        haptics.tick()
                        viewModel.previous()
                    },
                    enabled = !(state.saving || state.submitted || state.exiting) && state.currentIndex > 0
                ) {
                    Text(stringResource(R.string.previous))
                }
                if (ExamMode.canOpenPalette(state.strictMode)) {
                    TextButton(onClick = { showPalette = !showPalette }) {
                        Text(stringResource(R.string.answered_progress_text, state.answeredCount, state.questionCount))
                    }
                } else if (ExamMode.canJumpToQuestion(state.strictMode)) {
                    // Strict mode hides feedback, not navigation. Tapping the
                    // position opens a neutral numbered grid so a learner can
                    // revisit Q12 from Q80 without seeing which were answered.
                    TextButton(
                        onClick = { showPalette = !showPalette },
                        modifier = Modifier.testTag("test-jump-grid-toggle")
                    ) {
                        Text(
                            stringResource(
                                if (showPalette) R.string.test_ux_jump_grid_hide
                                else R.string.test_ux_jump_grid
                            )
                        )
                    }
                    Text(
                        stringResource(R.string.position_progress_text, state.currentIndex + 1, state.questionCount),
                        style = MaterialTheme.typography.labelMedium
                    )
                } else {
                    Text(
                        stringResource(R.string.position_progress_text, state.currentIndex + 1, state.questionCount),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (state.currentIndex < state.questionCount - 1) {
                    Button(
                        onClick = {
                            haptics.tick()
                            viewModel.next()
                        },
                        enabled = !(state.saving || state.submitted || state.exiting)
                    ) { Text(stringResource(R.string.next)) }
                } else {
                    Button(
                        onClick = {
                            haptics.tick()
                            showSubmitDialog = true
                        },
                        enabled = !(state.saving || state.submitted || state.exiting)
                    ) { Text(stringResource(R.string.submit)) }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (ExamMode.canReveal(state.practiceMode, state.strictMode)) {
                    OutlinedButton(
                        onClick = {
                            // Revealing is the learner asking for the verdict;
                            // the pulse may only judge an answer they gave.
                            val chosen = state.selections[question.id].orEmpty()
                            haptics.tick()
                            viewModel.revealCurrent()
                            if (chosen.isNotEmpty()) {
                                if (Scoring.isCorrect(chosen, question.correctOptionIds)) {
                                    haptics.confirm()
                                } else {
                                    haptics.reject()
                                }
                            }
                        },
                        enabled = question.id !in state.revealed &&
                            !(state.saving || state.submitted || state.exiting),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.show_answer))
                    }
                }
                Button(
                    onClick = {
                        haptics.tick()
                        showSubmitDialog = true
                    },
                    enabled = !(state.saving || state.submitted || state.exiting),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.submit_test_2))
                }
            }
        }
    }

    if (showSubmitDialog) {
        // The on-screen question's dwell lives in its own flow now (the
        // per-second tick no longer copies the whole map), so fold it in before
        // picking the slowest — otherwise the question being answered right now
        // could never win.
        val currentId = state.currentQuestion?.id
        val dwell = if (currentId != null && liveDwell > (state.dwellSeconds[currentId] ?: 0L)) {
            state.dwellSeconds + (currentId to liveDwell)
        } else {
            state.dwellSeconds
        }
        val slowest = dwell.maxByOrNull { it.value }
        val slowestIndex = slowest?.let { entry ->
            state.order.indexOfId(entry.key).takeIf { it >= 0 }
        }
        val summary = SubmitSummary.Summary(
            answered = state.answeredCount,
            total = state.questionCount,
            flagged = state.flagged.size,
            ungraded = ungradedTotal,
            slowestQuestion = slowestIndex?.plus(1),
            slowestSeconds = slowest?.value ?: 0L
        )
        val firstFlagged = state.order.firstIndexOfAny(state.flagged)
        AlertDialog(
            onDismissRequest = { showSubmitDialog = false },
            title = { Text(stringResource(R.string.submit_test)) },
            text = {
                Column {
                    // Each summary line through its own resource, so the
                    // dialog is localisable (SubmitSummary.parts is the order).
                    SubmitSummary.parts(summary).forEach { line ->
                        val text = when (line) {
                            is SubmitSummary.Line.Answered -> stringResource(
                                R.string.submit_answered_line, line.answered, line.total
                            )
                            is SubmitSummary.Line.Unanswered -> stringResource(
                                R.string.submit_unanswered_line, line.unanswered
                            )
                            is SubmitSummary.Line.Flagged -> stringResource(
                                R.string.submit_flagged_line, line.count
                            )
                            is SubmitSummary.Line.Ungraded -> stringResource(
                                R.string.submit_ungraded_line, line.count
                            )
                            is SubmitSummary.Line.Slowest -> stringResource(
                                R.string.submit_slowest_line,
                                line.question,
                                Dwell.format(line.seconds)
                            )
                        }
                        Text(text, style = MaterialTheme.typography.bodyMedium)
                    }
                    TextButton(onClick = {
                        showSubmitDialog = false
                        viewModel.openAnswerReview()
                    }) {
                        Text(stringResource(R.string.review_answers))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.confirm()
                        showSubmitDialog = false
                        viewModel.submit()
                    },
                    modifier = Modifier.testTag("confirm-submit")
                ) { Text(stringResource(R.string.submit)) }
            },
            dismissButton = {
                if (firstFlagged >= 0) {
                    TextButton(onClick = {
                        showSubmitDialog = false
                        viewModel.goTo(firstFlagged)
                    }) { Text(stringResource(R.string.review_flagged)) }
                } else {
                    TextButton(onClick = { showSubmitDialog = false }) { Text(stringResource(R.string.cancel)) }
                }
            }
        )
    }

    if (state.reviewOpen) {
        // Rows page over the session order: only the visible slice's question
        // content is resolved, so a huge paper never builds every row.
        val reviewItems = viewModel.reviewPagingData.collectAsLazyPagingItems()
        AlertDialog(
            onDismissRequest = { viewModel.dismissAnswerReview() },
            title = { Text(stringResource(R.string.your_answers)) },
            text = {
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(
                        count = reviewItems.itemCount,
                        key = reviewItems.itemKey { it.questionId }
                    ) { index ->
                        val row = reviewItems[index] ?: return@items
                        val goToLabel = stringResource(
                            R.string.r2_test_go_to_question, row.number
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    haptics.tick()
                                    viewModel.dismissAnswerReview()
                                    viewModel.goTo(row.number - 1)
                                }
                                .padding(vertical = 6.dp)
                                .semantics { contentDescription = goToLabel },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.review_row_number, row.number),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.width(44.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    row.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1
                                )
                                Text(
                                    when (row.status) {
                                        AnswerReview.Status.ANSWERED -> stringResource(R.string.status_answered)
                                        AnswerReview.Status.UNANSWERED -> stringResource(R.string.status_unanswered)
                                        AnswerReview.Status.UNGRADED -> stringResource(R.string.status_ungraded)
                                    } + if (row.flagged) " · " + stringResource(R.string.status_flagged) else "",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissAnswerReview()
                    showSubmitDialog = true
                }) { Text(stringResource(R.string.back_to_submit)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissAnswerReview() }) { Text(stringResource(R.string.close)) }
            }
        )
    }
}

private fun formatMarks(marks: Double): String =
    if (marks == kotlin.math.floor(marks) && marks.isFinite()) {
        marks.toLong().toString()
    } else {
        marks.toString()
    }

/**
 * The top-bar exam countdown, rendered exactly as before.
 *
 * Like [QuestionHeader], it collects its own flow so the once-a-second tick is
 * confined to this composable: the screen root keeps reading only [TestUiState],
 * which no longer changes on a tick, and the question body (passage, stem,
 * options and images) is not re-composed. The merged TalkBack node, the urgent
 * colour and the `00:42` text are unchanged.
 */
@Composable
private fun TestTimeRemaining(remainingSeconds: StateFlow<Int>) {
    val seconds by remainingSeconds.collectAsStateWithLifecycle()
    val minutes = seconds / 60
    val remainder = seconds % 60
    val urgent = seconds <= 60
    // One merged node, not an icon plus a bare number:
    // TalkBack reads "Time remaining 00:42" in one breath.
    // The ticking value is intentionally not a live region;
    // the one-shot threshold warning is announced separately.
    val timerLabel = stringResource(R.string.r2_test_time_remaining, minutes, remainder)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .clearAndSetSemantics { contentDescription = timerLabel }
    ) {
        Icon(
            Icons.Default.Timer,
            contentDescription = null,
            tint = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.width(4.dp))
        Text(
            stringResource(R.string.l_02d_02d).format(minutes, remainder),
            color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * The "Question 2 of 10 · 1 mark · 0:07 here" control.
 *
 * Collects the dwell flow itself so the once-a-second tick is confined to
 * this composable. `dwellSeconds` also arrives as a parameter for
 * previews and tests that have no ViewModel.
 */
@Composable
private fun QuestionHeader(
    index: Int,
    total: Int,
    marks: Double,
    liveDwell: StateFlow<Long>? = null,
    dwellSeconds: Long = 0L,
    dwellActive: Boolean = true,
    onToggleDwellPause: () -> Unit = {}
) {
    val live by (liveDwell ?: MutableStateFlow(dwellSeconds))
        .collectAsStateWithLifecycle()
    // `semantics {}` is not composable: accessibility strings come from
    // Resources; the visible clock text renders via resources too, because
    // its three pieces are glued by questionProgressLabel, a pure function.
    val resources = LocalContext.current.resources
    val progressLabel = questionProgressLabel(
        question = resources.getString(R.string.question_progress_text, index + 1, total),
        marks = if (marks == 1.0) resources.getString(R.string.marks_one, formatMarks(marks))
        else resources.getString(R.string.marks_many, formatMarks(marks)),
        here = resources.getString(R.string.dwell_here, Dwell.format(live))
    )
    TextButton(
        onClick = onToggleDwellPause,
        modifier = Modifier
            .height(48.dp)
            .testTag("test-question-clock")
            .semantics {
                contentDescription = resources.getString(R.string.question_clock)
                stateDescription = if (dwellActive) resources.getString(R.string.clock_running)
                else resources.getString(R.string.clock_paused)
            }
    ) {
        Text(
            progressLabel + if (dwellActive) ""
            else " · ${stringResource(R.string.clock_paused)}",
            style = MaterialTheme.typography.labelMedium
        )
    }
}

/**
 * "Question 3 of 10 · 1 mark · 0:42 here", from the localized pieces the
 * composable pulls out of resources. Built in one expression on purpose:
 * an inline `if` inside a `+` chain silently swallows the rest of the
 * string, which is how the dwell time used to disappear for every
 * single-mark question.
 */
internal fun questionProgressLabel(
    question: String,
    marks: String,
    here: String
): String = question + " · " + marks + " · " + here

@Composable
private fun OptionRow(
    text: String,
    elements: List<com.mcqapp.domain.ContentElement>,
    image: String?,
    selected: Boolean,
    revealed: Boolean,
    isCorrectOption: Boolean,
    multi: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val verdicts = verdictColors()
    val haptics = rememberHaptics()
    // The card, the checkbox and the radio button all toggle the same answer.
    // Sharing one lambda keeps a tap on the control from pulsing twice.
    val select = {
        haptics.toggle(!selected)
        onClick()
    }
    val containerColor = when {
        revealed && isCorrectOption -> verdicts.correctContainer
        revealed && selected && !isCorrectOption -> verdicts.wrongContainer
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        revealed && isCorrectOption -> verdicts.correctBorder
        revealed && selected && !isCorrectOption -> verdicts.wrongBorder
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    // The option body has to stay legible on the verdict container, which in
    // dark mode is no longer a pale green.
    val bodyColor = when {
        revealed && isCorrectOption -> verdicts.correctOnContainer
        revealed && selected && !isCorrectOption -> verdicts.wrongOnContainer
        else -> LocalContentColor.current
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = select),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = if (selected || revealed) 2.dp else 1.dp,
            color = borderColor
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (multi) {
                Checkbox(checked = selected, onCheckedChange = { select() }, enabled = enabled)
            } else {
                RadioButton(selected = selected, onClick = select, enabled = enabled)
            }
            CompositionLocalProvider(LocalContentColor provides bodyColor) {
                Column(modifier = Modifier.weight(1f)) {
                    ContentElements(elements.ifEmpty { listOf(com.mcqapp.domain.ContentElement.TextElement(text)) })
                    if (image != null) {
                        QuestionImage(
                            src = image,
                            contentDescription = stringResource(R.string.image_for_this_option),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
            if (revealed) {
                // One decision drives both the glyph and its colour: an
                // option that is neither correct nor picked gets no marker.
                when (com.mcqapp.domain.Feedback.revealMarker(isCorrectOption, selected)) {
                    com.mcqapp.domain.Feedback.RevealMarker.CORRECT -> Icon(
                        Icons.Default.Check,
                        contentDescription = stringResource(R.string.correct_answer),
                        tint = verdicts.correctBorder
                    )
                    com.mcqapp.domain.Feedback.RevealMarker.WRONG -> Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.wrong_answer),
                        tint = verdicts.wrongBorder
                    )
                    com.mcqapp.domain.Feedback.RevealMarker.NONE -> Unit
                }
            }
        }
    }
}

@Composable
private fun ExplanationCard(question: Question) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.explanation),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            // `resources` rather than stringResource: the fallback travels
            // inside a ContentElement, not a Text sink, so the render guard
            // cannot see it — a wide context read is the honest form.
            val explanationFallback = LocalContext.current.resources
                .getString(R.string.no_explanation)
            ContentElements(
                question.explanationElements.ifEmpty {
                    listOf(com.mcqapp.domain.ContentElement.TextElement(explanationFallback))
                },
                textStyle = MaterialTheme.typography.bodyMedium
            )
            QuestionImage(
                src = question.explanationImage,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun QuestionPalette(
    state: TestUiState,
    showFeedback: Boolean = true,
    onPick: (Int) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(stringResource(R.string.questions), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(44.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Count + key avoids boxing an Int on every composition.
                items(count = state.questionCount, key = { state.order.idAt(it) }) { index ->
                    val id = state.order.idAt(index)
                    val answered = state.selections[id]?.isNotEmpty() == true
                    val flagged = id in state.flagged
                    val current = index == state.currentIndex
                    val palette = verdictColors()
                    val bg = when {
                        !showFeedback -> MaterialTheme.colorScheme.surfaceVariant
                        current -> MaterialTheme.colorScheme.primary
                        answered -> palette.correctContainer
                        flagged -> palette.trickyContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val fg = when {
                        !showFeedback -> MaterialTheme.colorScheme.onSurfaceVariant
                        current -> MaterialTheme.colorScheme.onPrimary
                        answered -> palette.correctOnContainer
                        flagged -> palette.trickyOnContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val resources = LocalContext.current.resources
                    // In strict mode every cell is the same neutral number: only
                    // the position is shown, never answered/flagged status.
                    val spoken = if (showFeedback) {
                        val status = when {
                            current -> resources.getString(R.string.palette_status_current)
                            answered -> resources.getString(R.string.status_answered)
                            flagged -> resources.getString(R.string.status_flagged)
                            else -> resources.getString(R.string.status_unanswered)
                        }
                        resources.getString(R.string.palette_go_to_question, index + 1, status)
                    } else {
                        resources.getString(R.string.test_ux_jump_go, index + 1)
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(bg, RoundedCornerShape(8.dp))
                            .semantics { contentDescription = spoken }
                            .clickable { onPick(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text((index + 1).toString(), color = fg, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

/**
 * The shared reading context above a passage member's stem. Carded and
 * distinctly styled so the learner can tell "what I read" from "what is
 * being asked" at a glance.
 */
@Composable
private fun PassageCard(passage: com.mcqapp.domain.Passage) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                passage.title.ifBlank { stringResource(R.string.passage) },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            ContentElements(
                passage.elements,
                textStyle = MaterialTheme.typography.bodyMedium
            )
            QuestionImage(
                src = passage.image,
                contentDescription = stringResource(R.string.passage_image),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}
