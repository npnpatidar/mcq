package com.mcqapp.ui.library

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqapp.McqApplication
import com.mcqapp.R
import com.mcqapp.data.anki.AnkiPackageException
import com.mcqapp.data.io.AnkiApkgImporter
import com.mcqapp.data.io.Exporter
import com.mcqapp.data.io.ImportReport
import com.mcqapp.data.io.Importer
import com.mcqapp.data.io.LegacyParser
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.data.repository.dataStore
import com.mcqapp.data.repository.editCategoryAtomic
import com.mcqapp.data.repository.editPreferences
import com.mcqapp.domain.CategoryCounts
import com.mcqapp.domain.DailyGoal
import com.mcqapp.domain.CategoryNode
import com.mcqapp.domain.CategorySelection
import com.mcqapp.domain.ExclusionMode
import com.mcqapp.domain.Paper
import com.mcqapp.domain.ScopeKey
import com.mcqapp.domain.TestPlan
import com.mcqapp.domain.TestType
import com.mcqapp.domain.signals.Breadth
import com.mcqapp.domain.signals.SelectionPreview
import com.mcqapp.domain.signals.TestSelector
import com.mcqapp.util.AppStrings
import com.mcqapp.util.Logger
import com.mcqapp.util.displayName
import java.io.InputStream
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The import router's smallest Anki signal: the classifier's OTHER bucket is
 * an Anki package. Word banks and library backups are explicitly not Anki, so
 * the scheduling-memory note must never be shown for them.
 */
internal fun pickedArchiveIsAnki(kind: PickedArchive): Boolean = kind == PickedArchive.OTHER

/**
 * The scope a Test-Start route must carry. A blueprint owns its scope: the
 * route carries its section union, not the ticked categories, because the
 * session derives its own scope from that union. The lookup is asynchronous,
 * so the decision is a pure seam the route builder and its test share.
 *
 * A blueprint whose plan cannot be built falls back to the sheet's scope
 * rather than dropping the tap (the same fallback the old screen used).
 */
internal fun testRouteCategories(
    type: com.mcqapp.domain.TestType,
    blueprintCategoryIds: List<String>?,
    scopeCategoryIds: List<String>
): List<String> = if (type == com.mcqapp.domain.TestType.BLUEPRINT) {
    blueprintCategoryIds ?: scopeCategoryIds
} else {
    scopeCategoryIds
}

/**
 * One-shot guard for loading the sample bank. The empty-state button used to
 * have no in-flight guard, so a double tap started two concurrent asset reads
 * and imports. Pure so the positive (first tap) and negative (second tap)
 * paths run on the ARM64 host.
 */
internal class SampleLoadGate {
    private var inFlight = false

    fun tryStart(): Boolean {
        if (inFlight) return false
        inFlight = true
        return true
    }

    fun finish() { inFlight = false }

    val isInFlight: Boolean get() = inFlight
}

/**
 * The first-run chooser is a one-shot on a *genuine* fresh install. Both other
 * conditions matter: an upgrade must never be treated as new (it would offer
 * to replace a bank the learner already has), and an install that has since
 * imported a paper must not be talked into loading a sample over it. The
 * persisted marker survives rotation and process death.
 */
internal fun shouldShowFirstRunChooser(
    isNewInstall: Boolean,
    hasPapers: Boolean,
    chooserShown: Boolean
): Boolean = isNewInstall && !hasPapers && !chooserShown

/**
 * Onboarding advances only after the bundled sample actually parsed into at
 * least one paper. A failed load must leave the chooser marker unset so the
 * learner can retry, and must never queue a first-study navigation.
 */
internal data class FirstRunAfterSample(
    val markChooserShown: Boolean,
    val studyRoutePaperId: String?
)

internal fun firstRunAfterSample(papersCreated: Int, availablePaperId: String?): FirstRunAfterSample =
    if (papersCreated > 0) {
        FirstRunAfterSample(true, availablePaperId)
    } else {
        FirstRunAfterSample(false, null)
    }

/** Preference marker that the welcome chooser was answered on this install. */
private val firstRunChooserShownKey =
    androidx.datastore.preferences.core.booleanPreferencesKey("onboarding_chooser_shown")

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    /** Exposed for the setup sheet's scoped mistake count query. */
    val repository: McqRepository = (application as McqApplication).repository

    /** Friendly, localized copy for the learner; exception text goes to the log only. */
    private fun msg(resId: Int, vararg args: Any): String =
        AppStrings.getString(getApplication<Application>(), resId, *args)

    /**
     * Whether a representative test should avoid recently asked questions.
     * Read by the setup sheet so the route it emits and the preview agree.
     */
    val avoidRecentQuestions: StateFlow<Boolean> = repository.avoidRecentQuestions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /**
     * The unfinished test that needs a home on the Library. A saved session is
     * not a notification or a hidden dialog: the card is re-read on every
     * resume because the slot belongs to the process, not to this screen's
     * backstack entry (a test started from Results changes it while we are
     * away).
     */
    private val _unfinishedTest = MutableStateFlow<com.mcqapp.domain.UnfinishedTest?>(null)
    val unfinishedTest: StateFlow<com.mcqapp.domain.UnfinishedTest?> = _unfinishedTest.asStateFlow()

    fun refreshUnfinishedTest() {
        viewModelScope.launch {
            _unfinishedTest.value = runCatching { repository.unfinishedTest() }.getOrNull()
        }
    }

    // --- Reporting-only daily goal ---
    // The count is the overview tab's existing today bucket: review_log rows in
    // the current study day (04:00 boundary), self-graded cards included. No
    // new SQL and no separate "goal reached" gate — this flow only feeds the
    // small gauge at the top of the paper list.
    private val dailyGoalEnabled: StateFlow<Boolean> = repository.dailyGoalEnabled()
        .stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000),
            DailyGoal.DEFAULT_ENABLED
        )
    private val dailyGoalCount: StateFlow<Int> = repository.dailyGoalCount()
        .stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000),
            DailyGoal.DEFAULT_COUNT
        )
    private val _dailyGoalReviews = MutableStateFlow(0)

    val dailyGoalProgress: StateFlow<DailyGoal.Progress> = combine(
        dailyGoalEnabled, dailyGoalCount, _dailyGoalReviews
    ) { enabled, count, reviews -> DailyGoal.progress(reviews, count, enabled) }
        .stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000),
            DailyGoal.progress(0, DailyGoal.DEFAULT_COUNT, DailyGoal.DEFAULT_ENABLED)
        )

    /** Re-reads today's reviews on first composition and on every resume. */
    fun refreshDailyGoal() {
        viewModelScope.launch {
            // Read the preference, not the WhileSubscribed state mirror: at init
            // (and whenever the screen is off-screen) that mirror still holds its
            // default, so a returning learner would see 0 / 20 even with the goal
            // on. Statistics reads the same preference directly for this reason.
            if (!repository.dailyGoalEnabled().first()) {
                _dailyGoalReviews.value = 0
                return@launch
            }
            try {
                _dailyGoalReviews.value = DailyGoal.todayReviews(
                    load = { scope, range, at ->
                        repository.statsOverview(scope, range, at).today.reviews
                    },
                    now = System.currentTimeMillis()
                )
            } catch (e: Exception) {
                // A gauge must never break the library: leave the last count.
                Logger.e("LIB", "Could not load the daily goal count", e)
            }
        }
    }

    init {
        refreshDailyGoal()
        refreshUnfinishedTest()
    }

    // Library editor state lives here, not in the screen's `remember`: the
    // ViewModel survives configuration changes, so an edit dialog or a pending
    // test setup is still open (with its typed input) after a rotation, and a
    // cancel still clears it. Keeping these in composition lost them on
    // rotation (H12).
    /** The paper being edited (Manage → Edit paper); null hides the dialog. */
    private val _editingPaper = MutableStateFlow<Paper?>(null)
    val editingPaper: StateFlow<Paper?> = _editingPaper.asStateFlow()
    fun beginEditPaper(paper: Paper) { _editingPaper.value = paper }
    fun clearEditPaper() { _editingPaper.value = null }

    /** A Test/Mistakes tap waiting on the setup sheet, with its scope and type. */
    data class PendingTestSetup(
        val paper: Paper,
        val categoryIds: List<String>,
        val type: TestType
    )

    private val _pendingTestSetup = MutableStateFlow<PendingTestSetup?>(null)
    val pendingTestSetup: StateFlow<PendingTestSetup?> = _pendingTestSetup.asStateFlow()
    fun setPendingTestSetup(request: PendingTestSetup?) { _pendingTestSetup.value = request }

    /**
     * The route a confirmed Test-Start tap produces. Built and emitted in
     * [viewModelScope], not in the composition scope: a rotation landing
     * between the sheet being cleared and the async blueprint lookup used to
     * cancel that scope, so the tap was lost and no test started (L2). The
     * screen only observes and consumes this value; the ViewModel outlives the
     * rotation that used to swallow the navigation.
     */
    private val _testStartRoute = MutableStateFlow<String?>(null)
    val testStartRoute: StateFlow<String?> = _testStartRoute.asStateFlow()

    /** Consumes the pending route exactly once; a rotation cannot replay it. */
    fun consumeTestStartRoute(): String? {
        val route = _testStartRoute.value
        _testStartRoute.value = null
        return route
    }

    /**
     * Confirms the setup sheet and queues its test route. Everything that used
     * to live in the screen's `rememberCoroutineScope` — clearing the sheet,
     * remembering the length, the blueprint's section union and the route — is
     * owned here so a configuration change cannot cancel it halfway.
     */
    fun startTest(
        request: PendingTestSetup,
        type: com.mcqapp.domain.TestType,
        requestedCount: Int,
        minutes: Int,
        exclusion: com.mcqapp.domain.ExclusionMode,
        breadth: com.mcqapp.domain.signals.Breadth,
        variant: String?
    ) {
        _pendingTestSetup.value = null
        rememberTestLength(requestedCount)
        viewModelScope.launch {
            val blueprintCategoryIds = if (type == com.mcqapp.domain.TestType.BLUEPRINT) {
                val blueprint = variant?.toLongOrNull()?.let { repository.blueprint(it) }
                blueprint?.let { repository.buildPlanBlueprint(it)?.categoryIds }
            } else {
                null
            }
            val routeCategories = testRouteCategories(type, blueprintCategoryIds, request.categoryIds)
            Logger.i(
                "LIB",
                "Test: paperId=${request.paper.id}, type=${type.name}, " +
                    "categories=${routeCategories.size}, count=$requestedCount, minutes=$minutes, " +
                    "exclusion=${exclusion.name}, breadth=${breadth.name}, variant=${variant ?: ""}"
            )
            _testStartRoute.value = com.mcqapp.ui.navigation.testRoute(
                request.paper.id,
                routeCategories,
                minutes = minutes,
                type = type.name,
                count = requestedCount,
                exclusion = exclusion.name,
                breadth = breadth.name,
                variant = variant ?: ""
            )
        }
    }

    /** The category node being edited; null hides the dialog. */
    private val _editingCategory = MutableStateFlow<CategoryNode?>(null)
    val editingCategory: StateFlow<CategoryNode?> = _editingCategory.asStateFlow()
    fun beginEditCategory(node: CategoryNode) { _editingCategory.value = node }
    fun clearEditCategory() { _editingCategory.value = null }

    /**
     * The export the format dialog and the system save dialog are working on.
     *
     * Held in the VM: the save dialog recreates the activity, and composition
     * state came back all-null, so the re-delivered URI fell through to
     * [exportAll] — the whole library written to the file the user picked for
     * one paper or selection (consolidated_bugs.md F2).
     */
    data class PendingExportTarget(
        val paperId: String? = null,
        val selection: Triple<String, List<String>, Int>? = null,
        val format: com.mcqapp.data.export.ExportFormat? = null
    )

    private val _pendingExport = MutableStateFlow<PendingExportTarget?>(null)
    val pendingExport: StateFlow<PendingExportTarget?> = _pendingExport.asStateFlow()

    fun setPendingExport(target: PendingExportTarget?) {
        _pendingExport.value = target
    }

    fun consumePendingExport(): PendingExportTarget? {
        val target = _pendingExport.value
        _pendingExport.value = null
        return target
    }

    /**
     * Classifies a picked import file and hands the result to the callbacks.
     *
     * This runs in [viewModelScope]: the composition scope the picker callback
     * used to run in is cancelled by the recreation a picker can itself
     * trigger, silently dropping the pick with no error and no navigation
     * (consolidated_bugs.md F13).
     *
     * Off the main thread and size-capped: the pick used to be read with
     * readBytes() on the UI thread, which ANR'd or died on OOM — a failure
     * `catch (Exception)` does not cover.
     */
    fun onImportPicked(
        picked: Uri,
        contentResolver: android.content.ContentResolver,
        onDocx: (bytes: ByteArray, name: String) -> Unit,
        onJsonUri: (Uri) -> Unit,
        onJsonBytes: (ByteArray, name: String?) -> Unit
    ) {
        viewModelScope.launch {
            // One display-name read for every route: the Word and CSV paths name
            // the new paper after the picked file, and a flat CSV has no title of
            // its own. Content Urls carry an opaque row id in lastPathSegment, so
            // only the provider's display name is usable.
            val pickedName = contentResolver.displayName(picked)
            // Read a bounded prefix first. It is enough to tell a zip from
            // JSON and to keep a small bank in memory, but it never allocates
            // the whole large bank: a bigger JSON is streamed from the Uri.
            val prefix = try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contentResolver.openInputStream(picked)?.use { stream ->
                        com.mcqapp.util.readPrefix(
                            stream,
                            com.mcqapp.ui.importscreen.JSON_STREAM_THRESHOLD_BYTES.toLong()
                        )
                    }
                }
            } catch (e: Exception) {
                Logger.e("LIB", "Failed to read import file", e)
                showError(msg(R.string.final_read_picked_failed))
                return@launch
            } ?: run {
                showError(msg(R.string.final_read_picked_failed))
                return@launch
            }

            // Route by content, not by name or MIME type (pickers report
            // both inconsistently). Both .apkg and .docx are zips, so a
            // .docx is told apart by its word/document.xml entry; our
            // JSON can arrive under any extension and stays on the text
            // path below.
            val isZip = com.mcqapp.ui.library.isZipMagic(prefix.bytes)

            if (isZip) {
                // Classify by streaming the archive's entry names, so the file
                // is never read whole. Both .apkg and .docx are zips; a Word
                // file is told apart by its word/document.xml entry, a backup
                // by its manifest. A backup with images in it is often over the
                // old size cap — "too large to import" would be the wrong thing
                // to tell someone who picked a file that was never meant to be
                // imported at all.
                val kind = try {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        contentResolver.openInputStream(picked)?.use { stream ->
                            com.mcqapp.ui.library.classifyPickedArchive(stream)
                        }
                    }
                } catch (e: Exception) {
                    Logger.e("LIB", "Failed to read import file", e)
                    showError(msg(R.string.final_read_picked_failed))
                    return@launch
                } ?: run {
                    showError(msg(R.string.final_read_picked_failed))
                    return@launch
                }
                when {
                    kind == com.mcqapp.ui.library.PickedArchive.DOCX -> {
                        // A Word bank is small and the parser wants its bytes,
                        // so read it now, under the same cap as before.
                        val bytes = try {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                contentResolver.openInputStream(picked)?.use { stream ->
                                    com.mcqapp.util.readBounded(stream)
                                }
                            }
                        } catch (e: Exception) {
                            Logger.e("LIB", "Failed to read import file", e)
                            showError(
                                if (e is com.mcqapp.util.ImportTooLargeException) {
                                    com.mcqapp.util.tooLargeMessage(
                                        e.atLeastBytes,
                                        com.mcqapp.util.MAX_IMPORT_BYTES
                                    )
                                } else {
                                    msg(R.string.final_read_picked_failed)
                                }
                            )
                            return@launch
                        } ?: run {
                            showError(msg(R.string.final_read_picked_failed))
                            return@launch
                        }
                        Logger.i("LIB", "picked Word file: bytes=${bytes.size}")
                        // The file name becomes the paper title (the document
                        // rarely names its own paper). The provider's display
                        // name, not the opaque row id a content Uri carries in
                        // lastPathSegment.
                        onDocx(bytes, pickedName ?: "")
                    }
                    kind == com.mcqapp.ui.library.PickedArchive.BACKUP -> {
                        // Restore is the reverse of export: it replaces the
                        // whole library, while import only adds papers.
                        Logger.i("LIB", "picked library backup: not an import")
                        showError(backupNotABankMessage())
                    }
                    pickedArchiveIsAnki(kind) -> {
                        // The deck is streamed straight from the Uri by the
                        // importer, so the archive is never held as bytes.
                        val title = pickedName ?: "deck.apkg"
                        importAnkiPackage(title) {
                            contentResolver.openInputStream(picked)
                        }
                    }
                }
                return@launch
            }

            if (prefix.truncated) {
                // Too large to hold as bytes: the import screen re-opens the
                // Uri, previews a bounded sample and streams the rest.
                Logger.i("LIB", "picked large import file: streaming from uri")
                onJsonUri(picked)
            } else {
                // Bytes stay bytes: the String copy that used to be made here
                // doubled the bank in memory before the parser ever saw it.
                val bytes = prefix.bytes
                val fingerprint = try {
                    val digest = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(bytes)
                    digest.joinToString("") { "%02x".format(it) }.take(12)
                } catch (e: Exception) {
                    "unknown"
                }
                Logger.i("LIB", "picked import file: bytes=${bytes.size}, sha=$fingerprint, name=$pickedName")
                onJsonBytes(bytes, pickedName)
            }
        }
    }

    /**
     * The "picked a backup" message. It used to be an English literal built in
     * [PickedArchive.backupNotABankMessage]; the ViewModel already resolves
     * strings through [msg], so the same channel now carries a localized one.
     * (The literal helper stays for its existing regression test.)
     */
    private fun backupNotABankMessage(): String =
        msg(R.string.r2_lib_backup_not_bank)

    val papers: StateFlow<List<Paper>> = repository.observePapers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _mistakeCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val mistakeCounts: StateFlow<Map<String, Int>> = _mistakeCounts.asStateFlow()

    // Due counts move whenever a study session rewrites a schedule, so they
    // are recomputed with the rest of the badges. Declared BEFORE the init
    // block: viewModelScope dispatches with Main.immediate, so the papers
    // StateFlow's first emission runs synchronously inside the constructor
    // and a later declaration would still be null at that point (the
    // every-startup "getStudyCounts failed" NPE).
    private val _studyCounts = MutableStateFlow<Map<String, com.mcqapp.data.repository.StudyCounts>>(
        emptyMap()
    )
    val studyCounts: StateFlow<Map<String, com.mcqapp.data.repository.StudyCounts>> =
        _studyCounts.asStateFlow()

    // One selection per paper, owned here (D2): the drawer's own remember map
    // died on rotation and could not be shared with the card, and two owners
    // for one paper is the bug class category_study.md §7.1.1 fixed.
    private val _selection = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val selection: StateFlow<Map<String, Set<String>>> = _selection.asStateFlow()

    // Per-category counts, loaded lazily per expanded paper (D4): the library
    // must not pay two grouped queries per paper on every startup, only when
    // a card or drawer tree is actually opened.
    private val _categoryCounts =
        MutableStateFlow<Map<String, Map<String, CategoryCounts>>>(emptyMap())
    val categoryCounts: StateFlow<Map<String, Map<String, CategoryCounts>>> =
        _categoryCounts.asStateFlow()

    fun selectedFor(paperId: String): Set<String> = _selection.value[paperId].orEmpty()

    /** Flattens a paper's category tree into its live ids (one pass, no queries). */
    private fun collectCategoryIds(nodes: List<CategoryNode>, into: MutableSet<String>) {
        nodes.forEach { node ->
            into.add(node.id)
            collectCategoryIds(node.children, into)
        }
    }

    fun toggleCategory(paperId: String, categoryId: String) {
        val paper = papers.value.firstOrNull { it.id == paperId } ?: return
        val next = CategorySelection.toggle(paper.categories, selectedFor(paperId), categoryId)
        _selection.value = _selection.value + (paperId to next)
    }

    /** Loads a paper's per-category counts once; a second expand is free. */
    fun ensureCategoryCounts(paperId: String) {
        if (_categoryCounts.value.containsKey(paperId)) return
        viewModelScope.launch {
            try {
                _categoryCounts.value =
                    _categoryCounts.value + (paperId to repository.categoryCounts(paperId))
            } catch (e: Exception) {
                Logger.e("LIBVM", "categoryCounts failed", e)
            }
        }
    }

    init {
        viewModelScope.launch {
            repository.observeAttempts().collect {
                try {
                    _mistakeCounts.value = repository.getMistakeCounts()
                } catch (e: Exception) {
                    Logger.e("LIBVM", "getMistakeCounts failed", e)
                }
            }
        }
        viewModelScope.launch {
            // Due counts move whenever a study session rewrites a schedule,
            // so they are recomputed with the rest of the badges.
            papers.collect { list ->
                try {
                    val counts = list.associate { paper ->
                        paper.id to repository.getStudyCounts(paper.id)
                    }
                    _studyCounts.value = counts
                } catch (e: Exception) {
                    Logger.e("LIBVM", "getStudyCounts failed", e)
                }
            }
        }
        viewModelScope.launch {
            // A ticked category that disappeared (a delete here or an import
            // elsewhere) makes Test/Study scope expand to nothing and blocks
            // Start with "no questions". Reconcile against the live trees on
            // every papers emission — one pass over the already-emitted list,
            // never a per-category query — and keep live ticks untouched.
            papers.collect { list ->
                val liveIds = HashSet<String>()
                val livePaperIds = HashSet<String>()
                list.forEach { paper ->
                    livePaperIds.add(paper.id)
                    collectCategoryIds(paper.categories, liveIds)
                }
                val current = _selection.value
                val pruned = buildMap {
                    current.forEach { (paperId, ids) ->
                        if (paperId in livePaperIds) {
                            put(paperId, ids.filterTo(HashSet()) { it in liveIds })
                        }
                    }
                }
                if (pruned != current) _selection.value = pruned
            }
        }
    }

    /** Re-reads due counts, e.g. after returning from a study session. */
    fun refreshStudyCounts() {
        viewModelScope.launch {
            try {
                _studyCounts.value = papers.value.associate { paper ->
                    paper.id to repository.getStudyCounts(paper.id)
                }
                // The papers whose trees are open show per-category counts too:
                // re-read only those, so an unexpanded library pays nothing.
                val cached = _categoryCounts.value.keys
                if (cached.isNotEmpty()) {
                    _categoryCounts.value = _categoryCounts.value + cached.associate { paperId ->
                        paperId to repository.categoryCounts(paperId)
                    }
                }
            } catch (e: Exception) {
                Logger.e("LIBVM", "refreshStudyCounts failed", e)
            }
        }
    }

    /** Paper awaiting delete confirmation, with what deleting it would cost. */
    data class PendingDelete(
        val paperId: String,
        val title: String,
        val impact: com.mcqapp.data.repository.McqRepository.DeleteImpact
    )

    private val _pendingDelete = MutableStateFlow<PendingDelete?>(null)
    val pendingDelete: StateFlow<PendingDelete?> = _pendingDelete.asStateFlow()

    /** Loads the impact and asks for confirmation. Deletion never happens here. */
    fun requestDelete(paperId: String, title: String) {
        viewModelScope.launch {
            try {
                _pendingDelete.value = PendingDelete(
                    paperId = paperId,
                    title = title,
                    impact = repository.deleteImpact(paperId)
                )
            } catch (e: Exception) {
                Logger.e("LIBVM", "deleteImpact failed", e)
                _exportError.value = msg(R.string.final_delete_failed)
            }
        }
    }

    fun cancelDelete() {
        _pendingDelete.value = null
    }

    private val _exportError = MutableStateFlow<String?>(null)
    val exportError: StateFlow<String?> = _exportError.asStateFlow()

    /** Surfaces a failure in the library screen's error dialog. */
    fun showError(message: String) {
        _exportError.value = message
    }

    fun exportAll(uri: Uri) {
        viewModelScope.launch {
            try {
                // Streamed: the whole bank never lives in memory as a String.
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    Exporter(repository.db()).exportAllTo(
                        java.io.BufferedWriter(java.io.OutputStreamWriter(out, Charsets.UTF_8), 1 shl 14)
                    )
                } ?: throw IllegalStateException("Could not open output stream")
                _exportError.value = null
            } catch (e: Exception) {
                _exportError.value = msg(R.string.final_export_failed)
            }
        }
    }

    fun exportPaper(uri: Uri, paperId: String) {
        exportPaperAs(uri, paperId, com.mcqapp.data.export.ExportFormat.JSON_INLINE)
    }

    fun exportPaperAs(uri: Uri, paperId: String, format: com.mcqapp.data.export.ExportFormat) {
        viewModelScope.launch {
            try {
                val file = writeExport(uri) { sink ->
                    com.mcqapp.data.export.PaperExporter(repository.db())
                        .exportPaper(paperId, format, sink, twoColumnPdf = repository.pdfTwoColumn().first())
                }
                Logger.i("LIBVM", "Exported ${file.fileName}")
                _exportError.value = null
            } catch (e: Exception) {
                Logger.e("LIBVM", "Export failed", e)
                _exportError.value = msg(R.string.final_export_failed)
            }
        }
    }

    fun exportSelectionAs(
        uri: Uri,
        paperId: String,
        categoryIds: List<String>,
        format: com.mcqapp.data.export.ExportFormat
    ) {
        viewModelScope.launch {
            try {
                val file = writeExport(uri) { sink ->
                    com.mcqapp.data.export.PaperExporter(repository.db())
                        .exportSelection(paperId, categoryIds, format, sink, twoColumnPdf = repository.pdfTwoColumn().first())
                }
                Logger.i("LIBVM", "Exported ${file.fileName}")
                _exportError.value = null
            } catch (e: Exception) {
                Logger.e("LIBVM", "Export failed", e)
                _exportError.value = msg(R.string.final_export_failed)
            }
        }
    }

    private val _isSharing = MutableStateFlow(false)
    val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

    /**
     * Renders a whole paper into `cacheDir/shared` and returns the raw
     * `ACTION_SEND` intent (the screen wraps it in a chooser). Null on
     * failure, with [exportError] set; [isSharing] drives the dialog's
     * progress while the render runs on IO.
     */
    suspend fun sharePaperIntent(
        paperId: String,
        format: com.mcqapp.data.export.ExportFormat
    ): android.content.Intent? {
        _isSharing.value = true
        try {
            return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val app = getApplication<Application>()
                val title = repository.getPaper(paperId)?.title ?: "paper"
                val file = com.mcqapp.util.nextSharedFile(
                    app.cacheDir,
                    com.mcqapp.data.export.PaperExporter.fileNameFor(title, format)
                )
                java.io.FileOutputStream(file).use { sink ->
                    com.mcqapp.data.export.PaperExporter(repository.db())
                        .exportPaper(paperId, format, sink, twoColumnPdf = repository.pdfTwoColumn().first())
                }
                Logger.i("LIBVM", "Shared '${file.name}' (${file.length()} bytes)")
                com.mcqapp.util.shareIntent(app, file, format.mimeType)
            }
        } catch (e: Exception) {
            Logger.e("LIBVM", "Share failed", e)
            _exportError.value = msg(R.string.final_export_failed)
            return null
        } finally {
            _isSharing.value = false
        }
    }

    /**
     * Renders a ticked selection into `cacheDir/shared` and returns the raw
     * share intent. Same fallible contract as [sharePaperIntent].
     */
    suspend fun shareSelectionIntent(
        paperId: String,
        categoryIds: List<String>,
        format: com.mcqapp.data.export.ExportFormat
    ): android.content.Intent? {
        _isSharing.value = true
        try {
            return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val app = getApplication<Application>()
                val paperTitle = repository.getPaper(paperId)?.title ?: "paper"
                val file = com.mcqapp.util.nextSharedFile(
                    app.cacheDir,
                    com.mcqapp.data.export.PaperExporter.fileNameFor(
                        "$paperTitle (selection)",
                        format
                    )
                )
                java.io.FileOutputStream(file).use { sink ->
                    com.mcqapp.data.export.PaperExporter(repository.db())
                        .exportSelection(paperId, categoryIds, format, sink, twoColumnPdf = repository.pdfTwoColumn().first())
                }
                Logger.i("LIBVM", "Shared '${file.name}' (${file.length()} bytes)")
                com.mcqapp.util.shareIntent(app, file, format.mimeType)
            }
        } catch (e: Exception) {
            Logger.e("LIBVM", "Share failed", e)
            _exportError.value = msg(R.string.final_export_failed)
            return null
        } finally {
            _isSharing.value = false
        }
    }

    /**
     * Renders one export into a scratch file under `cacheDir`, then copies the
     * finished bytes into [uri]. The resolver's stream is opened only after a
     * successful render, so a mid-render failure never leaves a partial
     * document at the user's SAF URI. Format/MIME/name logic is unchanged.
     */
    private suspend fun writeExport(
        uri: Uri,
        export: suspend (java.io.OutputStream) -> com.mcqapp.data.export.ExportFile
    ): com.mcqapp.data.export.ExportFile =
        com.mcqapp.util.renderToTempThenCopy(
            cacheDir = getApplication<Application>().cacheDir,
            openUriOutput = { mode ->
                getApplication<Application>().contentResolver.openOutputStream(uri, mode)
                    ?: throw IllegalStateException("Could not open output stream")
            },
            render = export
        )

    private suspend fun writeUri(uri: Uri, text: String) {
        getApplication<Application>().contentResolver.openOutputStream(uri)?.use {
            it.write(text.toByteArray())
        } ?: throw IllegalStateException("Could not open output stream")
    }

    fun dismissError() {
        _exportError.value = null
    }

    /**
     * Moves a paper one slot up (-1) or down (+1). The store normalises the
     * order, so a boundary tap simply returns false.
     */
    fun movePaper(paperId: String, delta: Int) {
        viewModelScope.launch {
            try {
                repository.movePaper(paperId, delta)
            } catch (e: Exception) {
                Logger.e("LIBVM", "Move paper failed", e)
                _exportError.value = msg(R.string.final_reorder_failed)
            }
        }
    }

    fun deletePaper(paperId: String) {
        viewModelScope.launch {
            try {
                repository.deletePaper(paperId)
                // A deleted paper's selection and counts are dead weight, and a
                // stale count map would resurrect them on the next expansion.
                _selection.value = _selection.value - paperId
                _categoryCounts.value = _categoryCounts.value - paperId
            } catch (e: Exception) {
                // Unguarded, a database error here escaped viewModelScope and
                // took the app down on an ordinary tap. Do not clear the
                // selection/counts here: the delete may have failed *before*
                // commit, and live ticks must survive. The papers.collect
                // reconciliation prunes only ids that are actually gone.
                Logger.e("LIBVM", "Delete paper failed", e)
                _exportError.value = msg(R.string.final_delete_failed)
            }
        }
    }

    fun addPaper(title: String, description: String, durationMinutes: Int, negativeMarking: Double) {
        viewModelScope.launch {
            try {
                val id = "paper-" + System.currentTimeMillis().toString(36)
                repository.savePaper(
                    Paper(
                        id = id,
                        title = title,
                        description = description,
                        // Clamped at the point of entry too, not just on import.
                        durationMinutes = com.mcqapp.domain.ExamTiming.minutesFrom(durationMinutes),
                        negativeMarking = negativeMarking
                    )
                )
            } catch (e: Exception) {
                Logger.e("LIBVM", "Add paper failed", e)
                _exportError.value = msg(R.string.final_add_paper_failed)
            }
        }
    }

    /**
     * Rewrites a paper's details (title, description, duration, negative
     * marking) in place. [savePaper] upserts while keeping the paper's
     * categories and questions, so an edit never orphans a bank's content.
     */
    fun updatePaper(
        paperId: String,
        title: String,
        description: String,
        durationMinutes: Int,
        negativeMarking: Double
    ) {
        viewModelScope.launch {
            try {
                val current = repository.getPaper(paperId)
                if (current == null) {
                    _exportError.value = msg(R.string.final_paper_gone)
                    return@launch
                }
                repository.savePaper(
                    current.copy(
                        title = title,
                        description = description,
                        durationMinutes = com.mcqapp.domain.ExamTiming.minutesFrom(durationMinutes),
                        negativeMarking = negativeMarking
                    )
                )
            } catch (e: Exception) {
                Logger.e("LIBVM", "Update paper failed", e)
                _exportError.value = msg(R.string.final_update_paper_failed)
            }
        }
    }

    fun addCategory(paperId: String, title: String, parentId: String?) {
        viewModelScope.launch {
            try {
                repository.addCategory(paperId, title, parentId)
            } catch (e: Exception) {
                Logger.e("LIBVM", "Add category failed", e)
                _exportError.value = msg(R.string.final_add_category_failed)
            }
        }
    }

    /** Nests a category into the sibling above it (the outline -> gesture). */
    fun nestCategory(categoryId: String) {
        viewModelScope.launch {
            try {
                repository.nestCategoryIntoSibling(categoryId)
            } catch (e: Exception) {
                Logger.e("LIBVM", "Nest category failed", e)
                _exportError.value = msg(R.string.final_nest_failed)
            }
        }
    }

    /** Promotes a category out of its parent (the outline <- gesture). */
    fun promoteCategory(categoryId: String) {
        viewModelScope.launch {
            try {
                repository.promoteCategoryOutOfParent(categoryId)
            } catch (e: Exception) {
                Logger.e("LIBVM", "Promote category failed", e)
                _exportError.value = msg(R.string.final_promote_failed)
            }
        }
    }

    /**
     * The edit dialog's save: rename and re-parent are one transaction, so a
     * refused reparent can no longer land the rename on its own. A refusal
     * leaves nothing changed and tells the user why.
     */
    fun editCategory(categoryId: String, title: String, parentId: String?) {
        viewModelScope.launch {
            try {
                val saved = editCategoryAtomic(repository.db(), categoryId, title, parentId)
                if (!saved) {
                    _exportError.value = msg(R.string.final_edit_category_failed)
                }
            } catch (e: Exception) {
                Logger.e("LIBVM", "Edit category failed", e)
                _exportError.value = msg(R.string.final_edit_category_failed)
            }
        }
    }

    fun moveCategory(categoryId: String, delta: Int) {
        viewModelScope.launch {
            try {
                repository.moveCategory(categoryId, delta)
            } catch (e: Exception) {
                Logger.e("LIBVM", "Move category failed", e)
                _exportError.value = msg(R.string.final_move_failed)
            }
        }
    }

    fun deleteCategory(categoryId: String) {
        Logger.i("LIBVM", "deleteCategory($categoryId)")
        viewModelScope.launch {
            try {
                repository.deleteCategory(categoryId)
                // A ticked category that no longer exists must not survive in
                // the selection: it would expand Test/Study scope to empty.
                // Category ids are globally unique, so drop it from every
                // paper's set without a per-paper query.
                _selection.value = _selection.value.mapValues { (_, ids) -> ids - categoryId }
            } catch (e: Exception) {
                Logger.e("LIBVM", "Delete category failed", e)
                _exportError.value = msg(R.string.final_delete_failed)
            }
        }
    }

    private val _importReport = MutableStateFlow<ImportReport?>(null)
    val importReport: StateFlow<ImportReport?> = _importReport.asStateFlow()

    private val _importReportTitle = MutableStateFlow<String?>(null)
    val importReportTitle: StateFlow<String?> = _importReportTitle.asStateFlow()

    /** The paper the just-finished import created/updated, for follow-up actions. */
    private val _lastImportedPaperId = MutableStateFlow<String?>(null)
    val lastImportedPaperId: StateFlow<String?> = _lastImportedPaperId.asStateFlow()

    fun dismissImportReport() {
        _importReport.value = null
        _importReportTitle.value = null
        _lastImportedPaperId.value = null
    }

    /**
     * Imports an Anki `.apkg` straight into the database. The package is read
     * from [source] as it streams — neither the archive nor the bank is held
     * whole — so a deck of any size within the archive caps imports the same
     * way. Merge decisions are the same ones the JSON path makes: papers match
     * by id then title, questions by content hash.
     */
    fun importAnkiPackage(uri: Uri) {
        importAnkiPackage(uri.lastPathSegment?.substringAfterLast('/') ?: "deck.apkg") {
            getApplication<Application>().contentResolver.openInputStream(uri)
        }
    }

    /**
     * Imports a package read from [source], which is opened once (on the IO
     * dispatcher) and must return a fresh stream over the file.
     */
    fun importAnkiPackage(title: String, source: () -> InputStream?) {
        viewModelScope.launch {
            val beforeIds = runCatching { repository.observePapers().first().map { it.id }.toSet() }
                .getOrDefault(emptySet())
            Logger.i("LIBVM", "Reading Anki package '$title'")
            // Only the import call is the transaction: a failure there rolls
            // every batch back, so the "no changes" note is true. The report
            // writes below are bookkeeping after the commit and must not claim
            // the library was untouched if one of them fails.
            val report = try {
                AnkiApkgImporter(
                    repository.db(),
                    repository.updateAnswersOnDuplicate().first(),
                    schedulerConfig = repository.schedulerConfigNow()
                ).import({
                    source() ?: throw AnkiPackageException("Could not open $title.")
                })
            } catch (e: AnkiPackageException) {
                // The reader's specific reason is logged, not shown: the
                // learner gets one friendly, localized, actionable sentence.
                Logger.e("LIBVM", "Anki package rejected", e)
                _exportError.value = msg(R.string.final_anki_package_rejected)
                return@launch
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException ||
                    e is java.util.concurrent.CancellationException
                ) {
                    // Leaving the screen cancels the import; a cancellation is
                    // not a user-facing failure to show as an error.
                    throw e
                }
                // The whole deck was one transaction; a failure rolled every
                // batch back, so the library is exactly as it was before.
                Logger.e("LIBVM", "Anki import failed", e)
                _exportError.value = msg(R.string.final_import_anki_failed)
                return@launch
            }
            try {
                Logger.i(
                    "LIBVM",
                    "Anki import done: ${report.newPapers} new, ${report.updatedPapers} updated papers, " +
                        "${report.newQuestions} new, ${report.updatedQuestions} updated, " +
                        "${report.duplicateQuestions} duplicate questions, " +
                        "${report.restoredSchedules} schedules"
                )
                _importReport.value = report
                _importReportTitle.value = title
                val after = runCatching { repository.observePapers().first() }
                    .getOrDefault(emptyList())
                _lastImportedPaperId.value = after.firstOrNull { it.id !in beforeIds }?.id
                    ?: after.firstOrNull { it.title.equals(title.substringBeforeLast('.'), true) }?.id
                    ?: after.firstOrNull()?.id
            } catch (e: Exception) {
                // The deck already imported; do not tell the user nothing was
                // saved just because showing the report failed.
                Logger.e("LIBVM", "Anki import bookkeeping failed", e)
            }
        }
    }

    /**
     * Turns the paper's currently-wrong questions into a reusable tag, keeping
     * each question's existing tags. No schema change: the exact-tag index is
     * rebuilt by [bulkUpdateQuestions] from the canonical CSV.
     */
    suspend fun saveMistakesAsTag(paperId: String): Int = withContext(Dispatchers.IO) {
        try {
            val mistakes = repository.getMistakenQuestions(paperId)
            // One transaction for the whole pool: a half-tagged bank was
            // possible when each question was its own write, and a big pool
            // paid one transaction per row.
            repository.addTagToQuestions(mistakes.map { it.id }, MISTAKES_POOL_TAG)
            mistakes.size
        } catch (e: Exception) {
            Logger.e("LIBVM", "Could not save the mistakes pool", e)
            // Not an import: say what actually failed.
            _exportError.value = msg(R.string.of_mistakes_pool_failed)
            0
        }
    }

    companion object {
        /** Stable identity of the reusable mistake pool; never a display token. */
        const val MISTAKES_POOL_TAG = "my mistakes"
    }

    /**
     * One-shot notification that a quick-capture write finished, consumed by
     * the NavHost to dismiss the dialog and show the confirmation. Living in
     * the activity-scoped ViewModel (not in a dialog tied to one composition)
     * is what makes a Save survive rotation: the dialog is closed on the tap,
     * the write runs in [viewModelScope], and this event is buffered even if
     * no collector is attached during the rotation gap.
     */
    private val _quickCaptureSaved = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 1)
    val quickCaptureSaved: SharedFlow<String> = _quickCaptureSaved.asSharedFlow()

    /**
     * Clears the replayed completion after the NavHost has shown it. Without
     * this, a configuration change would replay an old "saved" message again;
     * without the replay buffer, a save that finished while no collector was
     * attached (the rotation gap) was lost entirely.
     */
    @kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun consumeQuickCaptureSaved() = _quickCaptureSaved.resetReplayCache()

    /**
     * Saves a shared snippet straight into the bank as a flashcard. A blank
     * paper/category name creates one, so capturing is a two-field action even
     * on a fresh install. Fire-and-forget by design: the caller closes the
     * dialog on the tap, and completion is reported through [quickCaptureSaved]
     * so a rotation mid-write cannot re-offer the snippet and write it twice.
     */
    fun saveQuickCapture(
        paperId: String?,
        paperTitle: String,
        categoryId: String?,
        categoryTitle: String,
        front: String,
        back: String,
        tag: String
    ) {
        viewModelScope.launch {
            val savedPaperId = withContext(Dispatchers.IO) {
                try {
                    val resolvedPaperId = if (paperId.isNullOrBlank()) {
                        val id = "paper-" + System.currentTimeMillis().toString(36)
                        repository.savePaper(
                            Paper(id = id, title = paperTitle.trim().ifBlank {
                                com.mcqapp.data.io.FALLBACK_PAPER_TITLE
                            })
                        )
                        id
                    } else paperId
                    val resolvedCategoryId = if (categoryId.isNullOrBlank()) {
                        repository.addCategory(
                            resolvedPaperId,
                            categoryTitle.trim().ifBlank {
                                com.mcqapp.data.io.FALLBACK_CATEGORY_TITLE
                            },
                            null
                        )
                    } else categoryId
                    val id = "q-" + System.currentTimeMillis().toString(36) + "-" +
                        (0..9999).random()
                    repository.saveQuestion(
                        com.mcqapp.domain.Question(
                            id = id,
                            categoryId = resolvedCategoryId,
                            text = front.trim(),
                            options = emptyList(),
                            correctOptionIds = emptySet(),
                            explanation = back.trim(),
                            // The field is the one CSV the editor's tag field and the CSV readers
                            // parse back into a tag list, so a comma-separated
                            // pair must split here too: `listOf(tag.trim())`
                            // made "a, b" one tag whose identity was the whole
                            // string, while the CSV reader split it into two
                            // and the index — which never splits, it only
                            // folds — held one. The shared parser also trims
                            // and drops blanks.
                            tags = com.mcqapp.domain.TagNormalizer.fromCsv(tag)
                                .map { it.tag }
                        )
                    )
                    refreshStudyCounts()
                    resolvedPaperId
                } catch (e: Exception) {
                    Logger.e("LIBVM", "Quick capture failed", e)
                    // Not an import: naming "Import failed" for a snippet save
                    // sent the learner looking for a file they never picked.
                    _exportError.value = msg(R.string.of_quick_capture_failed)
                    null
                }
            }
            if (savedPaperId != null) _quickCaptureSaved.emit(savedPaperId)
        }
    }

    // --- First-run chooser -------------------------------------------------
    data class FirstRunState(val showChooser: Boolean = false, val isNewInstall: Boolean = false)

    private val _firstRun = MutableStateFlow(FirstRunState())
    val firstRun: StateFlow<FirstRunState> = _firstRun.asStateFlow()

    /** Editor route for "Add your first question" on a paper with no content. */
    private val _editorRoute = MutableStateFlow<String?>(null)
    val editorRoute: StateFlow<String?> = _editorRoute.asStateFlow()
    fun consumeEditorRoute(): String? {
        val route = _editorRoute.value
        _editorRoute.value = null
        return route
    }

    /**
     * A brand-new paper has no category, and the editor needs one. Create the
     * default branch only when there is none, then emit the route in VM scope
     * so a rotation between the write and the navigation cannot drop the tap.
     */
    fun ensureCategoryAndEditor(paperId: String) {
        viewModelScope.launch {
            try {
                val paper = repository.getPaper(paperId)
                val categoryId = paper?.categories?.firstOrNull()?.id
                    ?: repository.addCategory(
                        paperId,
                        com.mcqapp.data.io.FALLBACK_CATEGORY_TITLE,
                        null
                    )
                _editorRoute.value = com.mcqapp.ui.navigation.editorRoute(
                    "", paperId, categoryId, "new"
                )
            } catch (e: Exception) {
                Logger.e("LIBVM", "Could not open the first-question editor", e)
                _exportError.value = msg(R.string.final_add_category_failed)
            }
        }
    }

    /** One-shot Study route after the learner picks "Try the sample". */
    private val _firstStudyRoute = MutableStateFlow<String?>(null)
    val firstStudyRoute: StateFlow<String?> = _firstStudyRoute.asStateFlow()
    fun consumeFirstStudyRoute(): String? {
        val route = _firstStudyRoute.value
        _firstStudyRoute.value = null
        return route
    }

    /** Read once on composition; an answered chooser never reopens. */
    fun checkFirstRun() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val shown = app.dataStore.data.first()[firstRunChooserShownKey] == true
            if (shown) {
                _firstRun.value = FirstRunState(false, false)
                return@launch
            }
            val fresh = repository.decideInstallFreshness()
            _firstRun.value = FirstRunState(
                showChooser = shouldShowFirstRunChooser(fresh, papers.value.isNotEmpty(), false),
                isNewInstall = fresh
            )
        }
    }

    fun markFirstRunChooserShown() {
        viewModelScope.launch {
            getApplication<Application>().editPreferences { it[firstRunChooserShownKey] = true }
            _firstRun.value = FirstRunState(false, _firstRun.value.isNewInstall)
        }
    }

    /**
     * Loads the bundled sample and, when it actually created a paper, offers
     * the first Study card. The chooser marker is written only after a parse
     * that produced at least one paper, so a failed load can be retried and no
     * first-study route is queued on failure.
     */
    fun trySampleAndStudy() {
        loadSampleData { papersCreated ->
            viewModelScope.launch {
                val paperId = if (papersCreated > 0) {
                    repository.observePapers().first().firstOrNull()?.id
                } else null
                val decision = firstRunAfterSample(papersCreated, paperId)
                if (decision.markChooserShown) markFirstRunChooserShown()
                decision.studyRoutePaperId?.let {
                    _firstStudyRoute.value = com.mcqapp.ui.navigation.studyRoute(it)
                }
            }
        }
    }

    private val sampleLoadGate = SampleLoadGate()

    private val _isLoadingSample = MutableStateFlow(false)
    /** Drives the empty-state button's enabled state while the asset is read. */
    val isLoadingSample: StateFlow<Boolean> = _isLoadingSample.asStateFlow()

    /**
     * Reads and parses the sample bank off the main thread (the 118 KB asset
     * used to be opened and parsed on Main) and ignores a second tap while one
     * load is in flight. The gate is released in `finally`, so a failed load
     * can be retried and a rotation of the screen does not duplicate it.
     * [onLoaded] reports how many papers the parse actually created; callers
     * that advance one-state onboarding use it to avoid marking a failed load.
     */
    fun loadSampleData(onLoaded: ((Int) -> Unit)? = null) {
        if (!sampleLoadGate.tryStart()) {
            onLoaded?.invoke(0)
            return
        }
        _isLoadingSample.value = true
        Logger.i("LIBVM", "Loading sample data from assets")
        viewModelScope.launch {
            var papersCreated = 0
            try {
                val report = withContext(Dispatchers.IO) {
                    val context = getApplication<Application>()
                    val text = context.assets.open("sample_paper.json").bufferedReader().use { it.readText() }
                    Logger.d("LIBVM", "Read sample JSON (${text.length} chars), importing")
                    val file = LegacyParser.parse(text)
                    Importer(repository.db(), repository.updateAnswersOnDuplicate().first()).import(file)
                }
                papersCreated = report.newPapers
                Logger.i("LIBVM", "Sample data loaded: ${report.newPapers} papers, ${report.newQuestions} questions")
            } catch (e: Exception) {
                Logger.e("LIBVM", "Sample load failed", e)
                _exportError.value = msg(R.string.final_sample_load_failed)
            } finally {
                sampleLoadGate.finish()
                _isLoadingSample.value = false
                onLoaded?.invoke(papersCreated)
            }
        }
    }

    /**
     * Counts the mistakes inside a scoped selection. The paper-level badge
     * counts every mistake in the paper, which would overstate a scoped
     * pool, so the scope needs its own count.
     */
    suspend fun getScopedMistakeCount(paperId: String, scopeIds: List<String>): Int =
        repository.getScopedMistakeCount(paperId, scopeIds)

    /**
     * Dispatcher the setup preview's signal read and selection run on. The
     * sheet calls [previewSelection] from Main, so the heavy body must not sit
     * there; a test swaps in an observing dispatcher to pin the hand-off.
     */
    internal var previewDispatcher: CoroutineDispatcher = Dispatchers.Default

    /**
     * The setup sheet's live composition preview: the same selector the session
     * runs, read against the current signals. Display-only — Start recomputes
     * the real selection, so a preview race cannot change what runs.
     */
    suspend fun previewSelection(
        paper: Paper,
        categoryIds: List<String>,
        type: TestType,
        count: Int,
        breadth: Breadth,
        variant: String? = null,
        /**
         * The Fresh rule the setup selected. Start drops the last three
         * comparable attempts' questions (and their passages) when the
         * remaining pool is at least twice the request; the preview must read
         * the same pool, or it promises a supply and section counts the run
         * will not see (blueprint.md §8 Bug 4).
         */
        exclusionMode: ExclusionMode = ExclusionMode.NONE
    ): SelectionPreview = withContext(previewDispatcher) {
        // A blueprint owns its scope: the preview plan carries the frozen
        // section tree, and signals are read over the section union, so the
        // preview and Start cannot disagree about what the run asks.
        val blueprintPlan = if (type == TestType.BLUEPRINT) {
            variant?.toLongOrNull()?.let { id ->
                repository.blueprint(id)?.let { repository.buildPlanBlueprint(it) }
            }
        } else {
            null
        }
        val scopedIds = if (type == TestType.BLUEPRINT) {
            blueprintPlan?.categoryIds ?: emptyList()
        } else if (categoryIds.isEmpty()) {
            emptyList()
        } else {
            CategorySelection.orderedIds(paper.categories, categoryIds)
        }
        val scopeIds = scopedIds
        val scopeKey = if (type == TestType.BLUEPRINT) {
            if (blueprintPlan != null) {
                ScopeKey.ofExpanded(
                    CategorySelection.orderedIds(paper.categories, blueprintPlan.categoryIds)
                )
            } else {
                ScopeKey.wholePaper(paper.id)
            }
        } else if (categoryIds.isEmpty()) {
            ScopeKey.wholePaper(paper.id)
        } else {
            ScopeKey.ofExpanded(scopeIds)
        }
        val plan = TestPlan(
            paperId = paper.id,
            categoryIds = if (type == TestType.BLUEPRINT) {
                blueprintPlan?.categoryIds ?: emptyList()
            } else {
                categoryIds
            },
            type = type,
            count = count,
            scopeKey = scopeKey,
            variant = variant,
            blueprint = blueprintPlan,
            exclusionMode = exclusionMode
        )
        val signals = repository.getQuestionSignals(paper.id, scopeIds)
        // Fresh parity with Start (blueprint.md §8 Bug 4): the same comparable
        // attempts, the same block-excluding filter, and the same rule that the
        // filter only applies when the remainder is at least twice the request.
        // A rule that cannot exclude anything reads as NONE, exactly as the
        // attempt's saved metadata will.
        val recentIds = if (
            plan.exclusionMode == ExclusionMode.RECENT_3 && type.supportsFreshSample
        ) {
            repository.recentComparableQuestionIds(
                paperId = paper.id,
                testTypes = TestType.representativeNames(),
                scopeKey = scopeKey,
                requestedCount = count,
                limit = 3
            )
        } else {
            emptySet()
        }
        val filtered = TestSelector.withoutRecent(signals, recentIds)
        val freshApplied = filtered.size < signals.size &&
            TestPlan.freshSampleFits(filtered.size, count)
        val effectivePlan = if (freshApplied) {
            plan
        } else {
            plan.copy(exclusionMode = ExclusionMode.NONE)
        }
        val pool = if (freshApplied) filtered else signals
        // The custom pools the sheet previews are the pools Start reads.
        val customPool = when (type) {
            TestType.BOOKMARKED -> repository.bookmarkedIdsInScope(paper.id, categoryIds).toSet()
            TestType.TAG -> variant?.let {
                repository.questionIdsForTagInScope(
                    paper.id, categoryIds, com.mcqapp.domain.TagNormalizer.fold(it)
                ).toSet()
            } ?: emptySet()
            TestType.FIXED_PANEL -> variant?.toLongOrNull()?.let { panelId ->
                repository.panel(panelId)?.questionIds?.toSet()
            } ?: emptySet()
            else -> emptySet()
        }
        val medianDwellSeconds = if (type == TestType.SLOWEST) {
            repository.medianDwellSecondsInScope(paper.id, categoryIds)
        } else {
            emptyMap()
        }
        // Exposure-weighted Coverage reads how often each question has
        // appeared in a stored test (plan §10). Every other mode stays empty.
        val exposure = if (type == TestType.COVERAGE &&
            variant == TestPlan.EXPOSURE_VARIANT
        ) {
            repository.testExposureByPaper(paper.id)
        } else {
            emptyMap()
        }
        TestSelector.preview(
            effectivePlan, pool, breadth, customPool, medianDwellSeconds, exposure
        ).let { preview ->
            // The Bookmarked and Tag reads are testable-only (they are test
            // pools), so an empty custom pool cannot tell an empty scope from
            // one whose questions are all flashcards. Read the raw size for
            // that copy decision only, and only where the testable pool is
            // empty — the one case the distinction matters.
            val rawPool = when {
                customPool.isNotEmpty() -> preview.rawPool
                type == TestType.BOOKMARKED ->
                    repository.bookmarkedCountInScope(paper.id, categoryIds)
                type == TestType.TAG -> variant?.let {
                    repository.questionCountForTagInScope(
                        paper.id, categoryIds, com.mcqapp.domain.TagNormalizer.fold(it)
                    )
                } ?: 0
                else -> preview.rawPool
            }
            preview.copy(rawPool = rawPool)
        }
    }

    /** The scope's distinct tags for the phase-3 Tag picker. */
    suspend fun tagsForScope(
        paperId: String,
        categoryIds: List<String>
    ) = repository.tagCountsForScope(paperId, categoryIds)

    /**
     * The scope's testable (multiple-choice) question count: the setup sheet's
     * pool. Empty [scopeIds] is the whole paper. A flashcard is study-only, so
     * it is never counted here — the library card keeps the raw total.
     */
    suspend fun testableCountForScope(paperId: String, scopeIds: List<String>): Int =
        repository.countTestableForCategories(paperId, scopeIds)

    /**
     * The paper's per-category testable counts: the blueprint editor's preview
     * pools, so a card-heavy section never shows a quota the run cannot fill.
     */
    suspend fun testableCategoryCounts(paperId: String): Map<String, Int> =
        repository.testableCategoryCountsForPaper(paperId)

    /** The paper's fixed panels, for the phase-3 panel picker. */
    suspend fun panelsForPaper(paperId: String) = repository.panelsForPaper(paperId)

    /** The length the setup sheet should start from (plan §10). */
    suspend fun lastTestLength(): Int = repository.lastTestLength().first()

    /** Records the accepted length for the next setup sheet. */
    fun rememberTestLength(count: Int) {
        viewModelScope.launch {
            runCatching { repository.setLastTestLength(count) }
        }
    }

    /**
     * Saves [questionIds] as a named fixed panel. The ids are the preview's
     * own selection, so the panel repeats exactly the sample the learner just
     * saw. Returns the new panel, or null when the name is blank.
     */
    suspend fun createPanel(
        paperId: String,
        name: String,
        questionIds: List<String>
    ): com.mcqapp.domain.PanelSummary? {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || questionIds.isEmpty()) return null
        val id = repository.createPanel(paperId, trimmed, questionIds)
        return repository.panelsForPaper(paperId).firstOrNull { it.id == id }
    }

    /** Removes a fixed panel; its saved id set and member rows go with it. */
    suspend fun deletePanel(panelId: Long) = repository.deletePanel(panelId)

    /** The paper's blueprints, for the setup sheet's Blueprint picker. */
    suspend fun blueprintsForPaper(paperId: String) = repository.blueprintsForPaper(paperId)

    /**
     * One blueprint's section views, for the editor's prefill and the setup
     * sheet's section preview. Empty when the blueprint no longer exists.
     */
    suspend fun blueprintSections(blueprintId: Long): List<com.mcqapp.domain.BlueprintSectionView> =
        repository.blueprint(blueprintId)?.let { repository.blueprintSectionViews(it) } ?: emptyList()

    /**
     * Creates a blueprint and returns its id. Throws with a user-facing
     * message when the repository refuses the save (duplicate name, bad shape).
     */
    suspend fun createBlueprint(
        paperId: String,
        name: String,
        sections: List<com.mcqapp.domain.BlueprintSection>
    ): Long = repository.createBlueprint(paperId, name, sections)

    /**
     * Replaces a blueprint's name and sections. Throws with a user-facing
     * message when the repository refuses the save.
     */
    suspend fun updateBlueprint(
        blueprintId: Long,
        name: String,
        sections: List<com.mcqapp.domain.BlueprintSection>
    ) = repository.replaceBlueprint(blueprintId, name, sections)

    /** Deletes a blueprint; its sections go with it. */
    suspend fun deleteBlueprint(blueprintId: Long) = repository.deleteBlueprint(blueprintId)
}
