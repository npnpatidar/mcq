package com.mcqapp.data.repository

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mcqapp.AppLanguageCache
import com.mcqapp.data.backup.McqBackupFormat
import com.mcqapp.domain.DailyGoal
import com.mcqapp.domain.TestPlan
import com.mcqapp.util.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.util.Locale

// Internal, not private: RepositorySettingsTest seeds the same file directly to
// prove legacy keys are inert and that corrupt values fall back to defaults.
internal val Context.dataStore by preferencesDataStore(name = "settings")

/**
 * How a [SettingsStore] obtains its store. Production uses the single
 * process-wide instance; a test supplies a factory that creates a fresh
 * `PreferenceDataStoreFactory` store so it cannot inherit another test's
 * preferences or cancel the shared write actor. Injecting the factory — not a
 * store instance — keeps the file path scoped to the test's own context.
 */
internal typealias PreferencesDataStoreFactory = (Context) -> DataStore<Preferences>

internal object AppDataStores {
    val production: PreferencesDataStoreFactory = { context -> context.dataStore }
}

/**
 * The in-app language choice. SYSTEM is the original behaviour (follow the
 * device) and is the default for installs that never touched this preference.
 * The other two are explicit overrides applied to this app only.
 */
enum class AppLanguage(val storedValue: String) {
    SYSTEM("system"),
    ENGLISH("en"),
    HINDI("hi");

    /** Null means "no override": let the device decide, as before this picker. */
    fun localeTag(): String? = when (this) {
        SYSTEM -> null
        ENGLISH -> "en"
        HINDI -> "hi"
    }

    /** The override locale, or null for SYSTEM. Pure JVM, so it is directly testable. */
    fun locale(): Locale? = localeTag()?.let { Locale.forLanguageTag(it) }

    companion object {
        const val PREFERENCE_KEY = "app_language"

        /** Unknown or corrupt stored values fall back to following the device. */
        fun fromStored(value: String?): AppLanguage =
            entries.firstOrNull { it.storedValue == value } ?: SYSTEM
    }
}

/**
 * The stored values a backup's `settings.json` and its streamed study rows
 * must agree on: the cut pair, the `grading_versions` id that names that pair
 * and the grading rule.
 *
 * The id is part of the comparison because [SettingsStore.writeCuts] never
 * reuses one: a save that moves a cut and a save that moves it back both mint a
 * new id, so an interleaved change is visible even when the final pair matches
 * the first one.
 */
internal data class GradingGuard(
    val easySeconds: String?,
    val slowSeconds: String?,
    val gradingVersion: String?,
    val correctnessOnly: String?
)

/**
 * Reads the guard fields out of a settings snapshot. Shared by the manual
 * backup and the split-snapshot writer, which only have the exported
 * [McqBackupFormat.SettingsFile] and must re-read the live one to prove the
 * pair still describes one instant.
 */
internal fun McqBackupFormat.SettingsFile.gradingGuard(): GradingGuard = GradingGuard(
    easySeconds = (preferences["anki_fast_seconds"]?.value as? JsonPrimitive)?.content,
    slowSeconds = (preferences["anki_slow_seconds"]?.value as? JsonPrimitive)?.content,
    gradingVersion = (preferences["ladder_version"]?.value as? JsonPrimitive)?.content,
    correctnessOnly = (preferences["correctness_only"]?.value as? JsonPrimitive)?.content
)

/**
 * Every DataStore-backed preference in one place: appearance, behaviour
 * toggles, the Anki-parity scheduler options and the resume snapshot.
 * Split out of [McqRepository] so the repository's Room half can stay about
 * data and this file about user preferences — the two never interleave except
 * in [discardProgressFor], which paper deletion calls by hand.
 *
 * [installFreshness] decides the one default that is not a preference: a new
 * install starts on correctness-only grading, so the dwell it records is
 * unbiased evidence for the answer-time cuts. Whether an install is new is
 * decided once at first start from database content (see [InstallFreshness]),
 * not here; this store only writes the default when that answer is yes.
 */
internal class SettingsStore(
    private val context: Context,
    private val installFreshness: InstallFreshness,
    storeFactory: PreferencesDataStoreFactory = AppDataStores.production
) : TestProgressSlot {

    /**
     * The store this instance reads and writes. Everything goes through
     * [editPreferences] for writes, so a fresh store in a test gets the exact
     * same IO hop and cancellation safety as the production singleton.
     */
    private val dataStore: DataStore<Preferences> = storeFactory(context)

    /**
     * A store with no database behind it, for tests that pin the seed's write
     * behaviour. Production always gets an [InstallFreshness] backed by the
     * database; `freshInstall` stands in for its answer.
     */
    @VisibleForTesting
    internal constructor(context: Context, freshInstall: Boolean) :
        this(context, InstallFreshness.fixed(context, freshInstall))

    /** The same no-database store, with a caller-supplied store factory. */
    @VisibleForTesting
    internal constructor(
        context: Context,
        freshInstall: Boolean,
        storeFactory: PreferencesDataStoreFactory
    ) : this(context, InstallFreshness.fixed(context, freshInstall), storeFactory)

    private val themeKey = stringPreferencesKey("theme_mode")

    fun themeMode(): Flow<String> =
        dataStore.data.map { it[themeKey] ?: "system" }

    suspend fun setThemeMode(mode: String) {
        dataStore.editPreferences { it[themeKey] = mode }
    }

    private val themePaletteKey = stringPreferencesKey("theme_palette")

    fun themePalette(): Flow<String> =
        dataStore.data.map { it[themePaletteKey] ?: "material" }

    suspend fun setThemePalette(key: String) {
        dataStore.editPreferences { it[themePaletteKey] = key }
    }

    /**
     * The in-app language. Stored as a plain string so it rides the generic
     * backup snapshot/restore like every other preference. SYSTEM is written as
     * an absent key: choosing it again clears the override rather than leaving
     * a stale locale behind.
     */
    private val appLanguageKey = stringPreferencesKey(AppLanguage.PREFERENCE_KEY)

    fun appLanguage(): Flow<AppLanguage> =
        dataStore.data.map { prefs ->
            AppLanguage.fromStored(prefs[appLanguageKey])
        }

    suspend fun setAppLanguage(language: AppLanguage) {
        dataStore.editPreferences { prefs ->
            if (language == AppLanguage.SYSTEM) prefs.remove(appLanguageKey)
            else prefs[appLanguageKey] = language.storedValue
        }
        // Mirror for the pre-33 attach hook (SE6). DataStore is still the
        // source of truth; this only keeps the synchronous read up to date.
        AppLanguageCache.write(context, language)
    }

    private val customThemesKey = stringPreferencesKey("custom_themes")

    /**
     * Imported themes, as the JSON blob the UI encodes. The store owns the
     * preference (and its backup round-trip); the theme package owns the
     * format, so this layer never needs to know a colour from a name.
     */
    fun customThemesJson(): Flow<String?> =
        dataStore.data.map { it[customThemesKey] }

    /**
     * Read-modify-write of the imported themes in one DataStore edit. [update]
     * runs on DataStore's IO dispatcher and returns the new blob; throwing
     * from it aborts the write, which is how "too many themes" and a bad file
     * leave the stored list untouched.
     */
    suspend fun updateCustomThemesJson(update: (String?) -> String) {
        dataStore.editPreferences { prefs ->
            prefs[customThemesKey] = update(prefs[customThemesKey])
        }
    }

    private val shuffleQuestionsKey = booleanPreferencesKey("shuffle_questions")
    private val shuffleOptionsKey = booleanPreferencesKey("shuffle_options")
    private val simplifiedStudyKey = booleanPreferencesKey("simplified_study")

    fun shuffleQuestions(): Flow<Boolean> =
        dataStore.data.map { it[shuffleQuestionsKey] ?: false }

    suspend fun setShuffleQuestions(enabled: Boolean) {
        dataStore.editPreferences { it[shuffleQuestionsKey] = enabled }
    }

    /**
     * Simplified study: cards are graded automatically from the answer instead
     * of asking for Again/Hard/Good/Easy. On by default; it only changes where
     * a grade comes from, never the scheduler underneath it.
     */
    fun simplifiedStudy(): Flow<Boolean> =
        dataStore.data.map { it[simplifiedStudyKey] ?: true }

    suspend fun setSimplifiedStudy(enabled: Boolean) {
        dataStore.editPreferences { it[simplifiedStudyKey] = enabled }
    }

    /**
     * Opt-in last-chance grade confirmation for the four-button Classic flow,
     * including self-graded cards there. Off by default so the existing one-
     * tap grade-and-advance behaviour is untouched. Simplified ignores it: a
     * Simplified result card already offers Change grade, so staging here
     * would send a self-graded card down the simplified commit path and
     * fabricate correctness that the regression from 0.0.66 removed.
     */
    private val confirmGradeBeforeNextKey = booleanPreferencesKey("confirm_grade_before_next")

    fun confirmGradeBeforeNext(): Flow<Boolean> =
        dataStore.data.map { it[confirmGradeBeforeNextKey] ?: false }

    suspend fun setConfirmGradeBeforeNext(enabled: Boolean) {
        dataStore.editPreferences { it[confirmGradeBeforeNextKey] = enabled }
    }

    /**
     * One-time Study hint that explains correctness-only grading, the clock's
     * role and when Easy/Hard can appear. False until the learner dismisses it;
     * once written it is never cleared, so a rotation or a process kill cannot
     * bring the hint back. Kept here next to the other study-behaviour flags.
     */
    private val studyGradingHintShownKey =
        booleanPreferencesKey("study_grading_hint_shown")

    fun studyGradingHintShown(): Flow<Boolean> =
        dataStore.data.map { it[studyGradingHintShownKey] ?: false }

    suspend fun setStudyGradingHintShown() {
        dataStore.editPreferences { it[studyGradingHintShownKey] = true }
    }

    fun shuffleOptions(): Flow<Boolean> =
        dataStore.data.map { it[shuffleOptionsKey] ?: false }
    suspend fun setShuffleOptions(enabled: Boolean) {
        dataStore.editPreferences { it[shuffleOptionsKey] = enabled }
    }

    private val hapticsEnabledKey = booleanPreferencesKey("haptics_enabled")

    /**
     * The app's own haptic feedback. On by default: one short tick is standard
     * UI confirmation, and the system's touch-feedback switch still gates it
     * underneath. The Settings switch is the app-level opt-out.
     */
    fun hapticsEnabled(): Flow<Boolean> =
        dataStore.data.map { it[hapticsEnabledKey] ?: true }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.editPreferences { it[hapticsEnabledKey] = enabled }
    }

    private val pdfTwoColumnKey = booleanPreferencesKey("pdf_two_column")

    fun pdfTwoColumn(): Flow<Boolean> =
        dataStore.data.map { it[pdfTwoColumnKey] ?: false }

    suspend fun setPdfTwoColumn(enabled: Boolean) {
        dataStore.editPreferences { it[pdfTwoColumnKey] = enabled }
    }

    private val lastTestLengthKey = intPreferencesKey("last_test_length")

    /**
     * The length the learner last started a test with (plan §10). It is only
     * a starting point: the setup sheet snaps it to a selectable length and
     * clamps it to the current pool, so a smaller scope never inherits an
     * impossible request.
     */
    fun lastTestLength(): Flow<Int> =
        dataStore.data.map {
            it[lastTestLengthKey] ?: TestPlan.DEFAULT_LENGTH
        }

    suspend fun setLastTestLength(length: Int) {
        dataStore.editPreferences { it[lastTestLengthKey] = length }
    }

    private val practiceModeKey = booleanPreferencesKey("practice_mode")

    fun practiceMode(): Flow<Boolean> =
        dataStore.data.map { it[practiceModeKey] ?: false }

    suspend fun setPracticeMode(enabled: Boolean) {
        dataStore.editPreferences { it[practiceModeKey] = enabled }
    }

    private val strictModeKey = booleanPreferencesKey("strict_mode")

    fun strictMode(): Flow<Boolean> =
        dataStore.data.map { it[strictModeKey] ?: false }

    suspend fun setStrictMode(enabled: Boolean) {
        dataStore.editPreferences { it[strictModeKey] = enabled }
    }

    /**
     * When on, re-importing a file whose questions have the same text and
     * options but a corrected answer key refreshes the stored answers instead
     * of reporting them as duplicates. Off by default, which preserves the
     * long-standing behaviour.
     */
    private val updateAnswersKey = booleanPreferencesKey("update_answers_on_duplicate")

    fun updateAnswersOnDuplicate(): Flow<Boolean> =
        dataStore.data.map { it[updateAnswersKey] ?: false }

    suspend fun setUpdateAnswersOnDuplicate(enabled: Boolean) {
        dataStore.editPreferences { it[updateAnswersKey] = enabled }
    }

    private val autoAdvanceKey = booleanPreferencesKey("auto_advance")

    fun autoAdvance(): Flow<Boolean> =
        dataStore.data.map { it[autoAdvanceKey] ?: false }

    suspend fun setAutoAdvance(enabled: Boolean) {
        dataStore.editPreferences { it[autoAdvanceKey] = enabled }
    }

    /**
     * Whether a representative test avoids questions asked in the last three
     * comparable attempts (section 9.8). On by default: a repeat-free sample
     * is the useful default, and turning it off is what produces a strict
     * Random attempt. The attempt records the rule it actually used.
     */
    private val avoidRecentQuestionsKey = booleanPreferencesKey("avoid_recent_questions")

    fun avoidRecentQuestions(): Flow<Boolean> =
        dataStore.data.map { it[avoidRecentQuestionsKey] ?: true }

    suspend fun setAvoidRecentQuestions(enabled: Boolean) {
        dataStore.editPreferences { it[avoidRecentQuestionsKey] = enabled }
    }

    /**
     * Whether http(s) question images may be fetched over the network. Off by
     * default: a fetch hands whoever authored the bank the learner's IP and
     * the moment they opened the question. Data-URI images live inside the
     * bank and are always shown.
     */
    private val loadRemoteImagesKey = booleanPreferencesKey("load_remote_images")

    fun loadRemoteImages(): Flow<Boolean> =
        dataStore.data.map { it[loadRemoteImagesKey] ?: false }

    suspend fun setLoadRemoteImages(enabled: Boolean) {
        dataStore.editPreferences { it[loadRemoteImagesKey] = enabled }
    }

    private val fontScaleKey = floatPreferencesKey("font_scale")

    fun fontScale(): Flow<Float> =
        dataStore.data.map {
            com.mcqapp.util.FontScale.coerce(it[fontScaleKey] ?: com.mcqapp.util.FontScale.DEFAULT)
        }

    suspend fun setFontScale(scale: Float) {
        dataStore.editPreferences { it[fontScaleKey] = scale }
    }

    // --- Reporting-only daily goal (owner ruling) ---
    // Two plain preferences: the generic backup snapshot/restore already
    // carries every boolean/int key, so neither needs a special path. Nothing
    // in the scheduler reads them — the goal only feeds a label and a bar.

    private val dailyGoalEnabledKey = booleanPreferencesKey("daily_goal_enabled")
    private val dailyGoalCountKey = intPreferencesKey("daily_goal_count")

    fun dailyGoalEnabled(): Flow<Boolean> =
        dataStore.data.map { it[dailyGoalEnabledKey] ?: DailyGoal.DEFAULT_ENABLED }

    suspend fun setDailyGoalEnabled(enabled: Boolean) {
        dataStore.editPreferences { it[dailyGoalEnabledKey] = enabled }
    }

    fun dailyGoalCount(): Flow<Int> =
        dataStore.data.map { it[dailyGoalCountKey] ?: DailyGoal.DEFAULT_COUNT }

    suspend fun setDailyGoalCount(count: Int) {
        dataStore.editPreferences { it[dailyGoalCountKey] = DailyGoal.normalizeCount(count) }
    }

    // --- Scheduler settings ---
    // Stored as doubles keyed by field name so a newly added option defaults
    // cleanly on an old install instead of reading back as 0. The old
    // anki_new_limit / anki_review_limit / anki_new_ignore_review_limit keys
    // are inert: daily caps are gone, so nothing reads them back. The SM-2
    // ease and graduating-interval keys met the same end when FSRS replaced
    // that engine.

    private fun schedKey(name: String) = doublePreferencesKey("anki_$name")

    // FSRS-era keys, unprefixed: they belong to this app's scheduler, not to
    // the Anki-parity set above.
    private val desiredRetentionKey = doublePreferencesKey("fsrs_desired_retention")
    private val studyModeKey = stringPreferencesKey("study_mode")
    private val introduceNewCardsKey = booleanPreferencesKey("introduce_new_cards")

    /**
     * Grade on correctness alone, ignoring the clock (v28). Unprefixed like the
     * other FSRS-era keys: it is this app's grading rule, not an Anki knob.
     */
    private val correctnessOnlyKey = booleanPreferencesKey("correctness_only")

    // CSV of the 34 FSRS-7 weights rather than 34 numeric keys: the set is
    // written and read as one value, and a malformed list (wrong length, junk
    // tokens) falls back to the defaults in SchedulerConfig.sanitized.
    private val fsrsParametersKey = stringPreferencesKey("fsrs_parameters")

    /** Which weight set `fsrs_parameters` belongs to (v26). 0 = shipped defaults. */
    private val fsrsFitVersionKey = intPreferencesKey("fsrs_fit_version")

    /** The FSRS model version the stored weights belong to (v27). 0 = FSRS-6. */
    private val fsrsModelVersionKey = intPreferencesKey("fsrs_model_version")

    /** One-shot "your fitted FSRS-6 weights were retired" flag (v27). */
    private val fsrs7NoticeKey = booleanPreferencesKey("fsrs7_upgrade_notice")

    /** The last `review_log.rowid` the FSRS-7 rebuild finished (v27). */
    private val fsrsRebuildCursorKey = longPreferencesKey("fsrs_rebuild_cursor")

    /** Whether the FSRS-7 card-state rebuild finished (v27). */
    private val fsrsRebuildDoneKey = booleanPreferencesKey("fsrs_rebuild_done")

    /**
     * Whether the one-shot fast-trace repair ran (the write-side bug that
     * dropped `stabilityFast`). Cleared by a restore, which is fine: the
     * repair is idempotent and bounded by rows still at zero.
     */
    private val fsrsFastRepairDoneKey = booleanPreferencesKey("fsrs_fast_repair_done")

    /**
     * The grading version the cut points belong to (v26; key kept for upgrade
     * compatibility). Points at a `grading_versions` row.
     */
    private val ladderVersionKey = intPreferencesKey("ladder_version")

    /**
     * The cut pair a build from before the absolute rule stored, kept when the
     * absolute rule retires it. It cannot be reinterpreted under the new rule
     * (it was tuned against the reading allowance), but a rule change that
     * silently replaces a hand-tuned pair should still leave the old value
     * recoverable, so two inert preferences hold it. Nothing reads them for
     * grading.
     */
    private val retiredEasyKey = longPreferencesKey("retired_easy_seconds")
    private val retiredSlowKey = longPreferencesKey("retired_slow_seconds")

    /**
     * Which build of the cut rule the stored pair was calibrated for (v28).
     * Bumped whenever the rule itself changes, so the pair does not outlive the
     * model it was tuned against.
     */
    private val gradingRulesVersionKey = intPreferencesKey("grading_rules_version")

    /**
     * The scheduler config, as stored. This flow deliberately does not seed:
     * the fresh-install rule is a write, and a UI collector must never trigger
     * the database probe behind it. Seeding happens in [schedulerConfigNow]
     * (every non-UI read) and in the startup job; the first emission here is
     * therefore the stored value, seeded by whichever of those ran first.
     */
    fun schedulerConfig(): Flow<com.mcqapp.domain.SchedulerConfig> = flow {
        emitAll(
            dataStore.data.map { prefs ->
                val d = com.mcqapp.domain.SchedulerConfig()
                // v28 fixed the cuts at absolute 6 s / 60 s and deleted the reading
                // allowance, so a pair stored by an older build is measured against
                // a rule that no longer exists: keep it is to grade every answer
                // under a ladder the code no longer implements. Until the learner
                // saves a cut under this rule, the shipped pair wins.
                val cutsCurrent = (prefs[gradingRulesVersionKey] ?: 0) >= GRADING_RULES_VERSION
                com.mcqapp.domain.SchedulerConfig(
                    maxIntervalDays = (prefs[schedKey("max_interval")] ?: d.maxIntervalDays.toDouble()).toInt(),
                    relearnMs = (prefs[schedKey("relearn_ms")] ?: d.relearnMs.toDouble()).toLong(),
                    leechThreshold = (prefs[schedKey("leech_threshold")] ?: d.leechThreshold.toDouble()).toInt(),
                    desiredRetention = prefs[desiredRetentionKey] ?: d.desiredRetention,
                    studyMode = prefs[studyModeKey]?.let { stored ->
                        runCatching { com.mcqapp.domain.StudyMode.valueOf(stored) }.getOrNull()
                    } ?: d.studyMode,
                    introduceNewCards = prefs[introduceNewCardsKey] ?: d.introduceNewCards,
                    dayStartHour = (prefs[schedKey("day_start_hour")] ?: d.dayStartHour.toDouble()).toInt(),
                    correctnessOnlyGrading = prefs[correctnessOnlyKey] ?: d.correctnessOnlyGrading,
                    fastSeconds = if (cutsCurrent) {
                        (prefs[schedKey("fast_seconds")] ?: d.fastSeconds.toDouble()).toLong()
                    } else {
                        d.fastSeconds
                    },
                    slowSeconds = if (cutsCurrent) {
                        (prefs[schedKey("slow_seconds")] ?: d.slowSeconds.toDouble()).toLong()
                    } else {
                        d.slowSeconds
                    },
                    fsrsParameters = prefs[fsrsParametersKey]?.let { stored ->
                        stored.split(',')
                            .mapNotNull { token -> token.toDoubleOrNull() }
                            .takeIf { it.size == com.mcqapp.domain.FsrsScheduler.PARAMETER_COUNT }
                    } ?: d.fsrsParameters,
                    gradingVersion = if (cutsCurrent) prefs[ladderVersionKey] ?: 0 else 0,
                    fsrsFitVersion = prefs[fsrsFitVersionKey] ?: 0
                ).sanitized()
            }
        )
    }

    /** Serializes the seed so two first reads cannot both probe the database. */
    private val seedMutex = Mutex()

    /**
     * A new install starts on correctness-only grading.
     *
     * The rule is the measurement condition for the answer-time suggestion:
     * the dwell of a tinted clock is not free evidence, so a learner who
     * starts with timing on cannot produce that suggestion later without
     * first spending two weeks on correctness-only. Starting here makes the
     * unbiased sample the default path, and the learner turns the rule off
     * once Statistics offers a pair.
     *
     * Freshness is decided once, at first start, from database content by
     * [InstallFreshness]: an install whose database was empty when the app
     * started is new even if the learner then imports a paper in that same
     * run; an install that already held a paper or a review is an upgrade or a
     * restore and keeps its rule. A stored choice always wins, including an
     * explicit `false`: the seed is a default, never an override.
     *
     * Because it writes `correctness_only`, the presence check short-circuits
     * every later read. The edit re-checks the key inside the lambda as well,
     * so a Settings save that lands between the snapshot and the write wins
     * instead of being overwritten by the seed.
     */
    private suspend fun seedFreshInstallRule() = seedMutex.withLock {
        val snapshot = dataStore.data.first()
        if (snapshot[correctnessOnlyKey] != null) return@withLock
        if (!installFreshness.isNewInstall()) return@withLock
        dataStore.editPreferences { prefs ->
            if (prefs[correctnessOnlyKey] == null) prefs[correctnessOnlyKey] = true
        }
    }

    /** The startup job's one-shot seed; every config read repeats it cheaply. */
    internal suspend fun ensureInstallSeed() = seedFreshInstallRule()

    /**
     * The stored config, with the first-start rule seeded before the first
     * read.
     *
     * This is the non-UI read path: a study pull, a stats load, a Settings
     * one-shot all land here before anything renders. [schedulerConfig] is the
     * collection path and stays pure, so a composable collector can never open
     * the database.
     */
    suspend fun schedulerConfigNow(): com.mcqapp.domain.SchedulerConfig {
        seedFreshInstallRule()
        return schedulerConfig().first()
    }

    suspend fun setSchedulerConfig(config: com.mcqapp.domain.SchedulerConfig) {
        val c = config.sanitized()
        dataStore.editPreferences { prefs ->
            prefs[schedKey("max_interval")] = c.maxIntervalDays.toDouble()
            prefs[schedKey("relearn_ms")] = c.relearnMs.toDouble()
            prefs[schedKey("leech_threshold")] = c.leechThreshold.toDouble()
            prefs[desiredRetentionKey] = c.desiredRetention
            prefs[studyModeKey] = c.studyMode.name
            prefs[introduceNewCardsKey] = c.introduceNewCards
            prefs[schedKey("day_start_hour")] = c.dayStartHour.toDouble()
            prefs[correctnessOnlyKey] = c.correctnessOnlyGrading
            prefs[schedKey("fast_seconds")] = c.fastSeconds.toDouble()
            prefs[schedKey("slow_seconds")] = c.slowSeconds.toDouble()
            prefs[gradingRulesVersionKey] = GRADING_RULES_VERSION
        }
        // The weights are written by [writeWeights], the single place that can
        // also bump their fit version in the same edit. A no-op when the
        // caller preserved the stored set (the Settings path does).
        writeWeights(c.fsrsParameters)
    }

    /**
     * The only writer of `fsrs_parameters` (v26). Writes the set and, when it
     * differs from the stored one, bumps `fsrs_fit_version` in the same
     * DataStore edit, so a review can never record a forecast whose weights
     * were never actually in force.
     *
     * [forceVersion] is for a restore (which knows the backup's version) and
     * for resetting to the shipped defaults, which writes version 0 — a reset
     * is not a fit and must not look like one.
     */
    suspend fun writeWeights(parameters: List<Double>, forceVersion: Int? = null) {
        val weights = com.mcqapp.domain.SchedulerConfig(fsrsParameters = parameters)
            .sanitized()
            .fsrsParameters
        val serialized = weights.joinToString(",")
        dataStore.editPreferences { prefs ->
            // Any set written from this build is FSRS-7 shaped, including the
            // defaults written by a restore or a reset.
            prefs[fsrsModelVersionKey] = FSRS_MODEL_VERSION
            if (prefs[fsrsParametersKey] != serialized) {
                prefs[fsrsParametersKey] = serialized
                val current = prefs[fsrsFitVersionKey] ?: 0
                prefs[fsrsFitVersionKey] = forceVersion ?: (current + 1)
            } else if (forceVersion != null) {
                prefs[fsrsFitVersionKey] = forceVersion
            }
        }
    }

    /** A single-key write of the fitted weights; bumps the fit version. */
    suspend fun setFsrsParameters(parameters: List<Double>) = writeWeights(parameters)

    // --- FSRS-7 model migration (v27) ---

    /**
     * One-time model migration, run before the first scheduler read on an
     * upgraded install.
     *
     * FSRS-6's 21 weights cannot be converted: the parameterisation changed,
     * not just the count (the two stability traces and the mixture curve reuse
     * the slots differently). The only honest outcomes are the FSRS-7 defaults
     * or a refit, so this stores the defaults, resets `fsrs_fit_version` to 0
     * so no review claims a fit under a model that was never fitted, and raises
     * the one-shot notice **only** when the learner actually had a fit to lose.
     * A set that is already 34 values long (a restored v27 backup) is kept as
     * is and only stamped with the model version.
     */
    suspend fun ensureFsrs7() {
        dataStore.editPreferences { prefs ->
            if ((prefs[fsrsModelVersionKey] ?: 0) >= FSRS_MODEL_VERSION) return@editPreferences
            val parsed = prefs[fsrsParametersKey]
                ?.split(',')
                ?.mapNotNull { it.toDoubleOrNull() }
            if (parsed != null &&
                parsed.size == com.mcqapp.domain.FsrsScheduler.PARAMETER_COUNT
            ) {
                prefs[fsrsModelVersionKey] = FSRS_MODEL_VERSION
                return@editPreferences
            }
            // An absent or malformed set was already running defaults; only a
            // well-formed, non-default 21-value set was a fit worth telling the
            // learner about.
            val hadFit = parsed != null && parsed.isNotEmpty() &&
                parsed != FSRS6_DEFAULT_PARAMETERS
            prefs[fsrsParametersKey] =
                com.mcqapp.domain.FsrsScheduler.DEFAULT_FSRS_PARAMETERS.joinToString(",")
            prefs[fsrsFitVersionKey] = 0
            if (hadFit) prefs[fsrs7NoticeKey] = true
            prefs[fsrsModelVersionKey] = FSRS_MODEL_VERSION
        }
    }

    /** The stored FSRS model version; 0 means the pre-FSRS-7 build. */
    suspend fun fsrsModelVersion(): Int =
        dataStore.data.map { it[fsrsModelVersionKey] ?: 0 }.first()

    /**
     * The last review-log id the FSRS-7 card rebuild finished, or 0 when it has
     * not started. Persisted so a process kill resumes instead of restarting a
     * million-row replay.
     */
    suspend fun fsrsRebuildCursor(): Long =
        dataStore.data.map { it[fsrsRebuildCursorKey] ?: 0L }.first()

    internal suspend fun setFsrsRebuildCursor(cursor: Long) {
        dataStore.editPreferences { it[fsrsRebuildCursorKey] = cursor }
    }

    /** Stamps the rebuild complete and clears its cursor in one edit. */
    internal suspend fun completeFsrs7Rebuild() {
        dataStore.editPreferences { prefs ->
            prefs[fsrsRebuildDoneKey] = true
            prefs[fsrsRebuildCursorKey] = 0L
            prefs[fsrsModelVersionKey] = FSRS_MODEL_VERSION
        }
    }

    /** Whether the card-state rebuild has already run to completion. */
    internal suspend fun fsrs7RebuildDone(): Boolean =
        dataStore.data.map { it[fsrsRebuildDoneKey] ?: false }.first()

    /** Whether the one-shot fast-trace repair already ran. */
    internal suspend fun fastTraceRepairDone(): Boolean =
        dataStore.data.map { it[fsrsFastRepairDoneKey] ?: false }.first()

    internal suspend fun completeFastTraceRepair() {
        dataStore.editPreferences { it[fsrsFastRepairDoneKey] = true }
    }

    /** Whether the one-shot FSRS-7 migration notice is still waiting. */
    fun fsrs7Notice(): Flow<Boolean> =
        dataStore.data.map { it[fsrs7NoticeKey] ?: false }

    suspend fun dismissFsrs7Notice() {
        dataStore.editPreferences { it.remove(fsrs7NoticeKey) }
    }

    /**
     * The atomic cut-point write GradingRulesStore owns: the two cuts and the
     * version number land in one DataStore edit, so a crash cannot leave a
     * value without its version. The history row is written afterwards and
     * repaired from these preferences on the next read if it is missing.
     */
    internal suspend fun writeCuts(
        easySeconds: Long,
        slowSeconds: Long,
        gradingVersion: Int,
        correctnessOnly: Boolean = false
    ) {
        dataStore.editPreferences { prefs ->
            prefs[schedKey("fast_seconds")] = easySeconds.toDouble()
            prefs[schedKey("slow_seconds")] = slowSeconds.toDouble()
            prefs[ladderVersionKey] = gradingVersion
            prefs[gradingRulesVersionKey] = GRADING_RULES_VERSION
            // The mode travels with the cuts: a version row that says
            // "correctness only" must never coexist with preferences that
            // still grade on the clock, even for the instant before the rest
            // of the config lands.
            prefs[correctnessOnlyKey] = correctnessOnly
        }
    }

    /**
     * Captures the stored pair into the retired keys. A no-op once a pair has
     * been kept, and a no-op when the install never stored one.
     *
     * Written against [MutablePreferences] so the upgrade path can call it in
     * its own edit and Reset can call it inside the edit that is about to
     * overwrite the pair — one copy of the rule, so the two cannot drift.
     */
    private fun MutablePreferences.retainRetiredCutsIfAbsent() {
        if (this[retiredEasyKey] != null) return
        val easy = this[schedKey("fast_seconds")]?.toLong() ?: return
        val slow = this[schedKey("slow_seconds")]?.toLong() ?: return
        this[retiredEasyKey] = easy
        this[retiredSlowKey] = slow
    }

    /**
     * Captures the stored pair before the absolute rule retires it. See
     * [retainRetiredCutsIfAbsent].
     */
    internal suspend fun retainRetiredCuts() {
        dataStore.editPreferences { it.retainRetiredCutsIfAbsent() }
    }

    /**
     * The stored grading version, or null when none has been written yet.
     *
     * Only the versioning test reads the bare key: production takes the id from
     * [schedulerConfigNow], where it rides the same snapshot as the pair it
     * names, so a restore landing between two reads cannot pair one rule's id
     * with another rule's cuts.
     */
    internal suspend fun gradingVersionOrNull(): Int? =
        dataStore.data.map { it[ladderVersionKey] }.first()

    /**
     * Resets the pacing knobs only. The fitted FSRS weights are deliberately
     * left alone: they are the learner's own history, and Settings offers a
     * separate "Restore defaults" for dropping them.
     *
     * The grading rule is left alone for the same reason: it is not a pacing
     * knob, and the confirm dialog names only "schedule knobs, target
     * retention, ranking mode and new-card handling". Flipping the rule here
     * would silently switch a correctness-only learner back to a tinted clock,
     * start a new grading epoch and mix the two kinds of dwell in the
     * evidence.
     *
     * @return whether the effective cut pair changed. An unchanged *current*
     *   pair returns `false`: no row is written, the version id stays, and the
     *   calibration epoch does not move — moving a pacing knob cannot end the
     *   sample.
     *
     *   The first reset of a *retired* old-rule pair is the exception. That pair
     *   was never in force ([schedulerConfig] had already replaced it with the
     *   shipped 6/60), so it also returns `false` and writes no `manual` row,
     *   but its stale version id is dropped and the pair itself is copied into
     *   the retired keys before this edit overwrites it. The next version read
     *   therefore mints a fresh `prior` row at "now", and the epoch **does**
     *   move: the old row's `effectiveFrom` names a pair that no longer grades
     *   anything, so the earliest honest start for the new rule is this moment.
     */
    suspend fun resetSchedulerConfig(): Boolean {
        var pairChanged = false
        dataStore.editPreferences { prefs ->
            val c = com.mcqapp.domain.SchedulerConfig().sanitized()
            val cutsCurrent =
                (prefs[gradingRulesVersionKey] ?: 0) >= GRADING_RULES_VERSION
            // The effective pair before the reset, read the same way
            // [schedulerConfig] reads it: a pair saved under the retired
            // reading-allowance rule was never in force, so the shipped 6/60
            // is what the learner was actually grading under.
            val wasFast = if (cutsCurrent) {
                (prefs[schedKey("fast_seconds")] ?: c.fastSeconds.toDouble()).toLong()
            } else {
                c.fastSeconds
            }
            val wasSlow = if (cutsCurrent) {
                (prefs[schedKey("slow_seconds")] ?: c.slowSeconds.toDouble()).toLong()
            } else {
                c.slowSeconds
            }
            // Decided inside this one edit, from the same snapshot that is
            // about to be overwritten: a concurrent save cannot make two
            // separate reads disagree about whether the pair moved.
            pairChanged = cutsCurrent &&
                (wasFast != c.fastSeconds || wasSlow != c.slowSeconds)
            if (!cutsCurrent) {
                // This edit is about to overwrite a pair the absolute rule
                // retired. Keep it the way the upgrade path does, before the
                // values below replace it: the pair cannot be reinterpreted,
                // but a hand-tuned one should not vanish without a trace.
                prefs.retainRetiredCutsIfAbsent()
            }
            listOf(
                "max_interval" to c.maxIntervalDays.toDouble(),
                "relearn_ms" to c.relearnMs.toDouble(),
                "leech_threshold" to c.leechThreshold.toDouble(),
                "day_start_hour" to c.dayStartHour.toDouble(),
                "fast_seconds" to c.fastSeconds.toDouble(),
                "slow_seconds" to c.slowSeconds.toDouble()
            ).forEach { (name, value) -> prefs[schedKey(name)] = value }
            prefs[desiredRetentionKey] = c.desiredRetention
            prefs[studyModeKey] = c.studyMode.name
            prefs[introduceNewCardsKey] = c.introduceNewCards
            // `correctness_only` is deliberately not written here.
            prefs[gradingRulesVersionKey] = GRADING_RULES_VERSION
            if (!cutsCurrent || pairChanged) {
                // Either the reset changed the pair (the old id names cuts
                // that no longer grade, and the repository records the
                // defaults under a fresh `manual` version) or the id names a
                // retired old-rule pair. In both cases the next version read
                // must not resurrect it; an unchanged current pair keeps its
                // id, and with it the epoch.
                prefs.remove(ladderVersionKey)
            }
        }
        return pairChanged
    }

    companion object {
        /**
         * The build of the cut rule the stored pair belongs to. 1 = absolute
         * 6 s / 60 s with no reading allowance; a stored pair from before it
         * is ignored once (see [schedulerConfig]).
         */
        const val GRADING_RULES_VERSION = 1

        /** FSRS-7 is model version 7; anything lower predates the two traces. */
        private const val FSRS_MODEL_VERSION = 7

        /**
         * The FSRS-6 weights this build shipped. Kept only to tell a learner's
         * fit apart from a set that was never touched, so the migration can
         * stay silent when there was nothing to lose.
         */
        private val FSRS6_DEFAULT_PARAMETERS = listOf(
            0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722,
            0.1666, 0.796, 1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729,
            0.5425, 0.0912, 0.0658, 0.1542
        )
    }

    private val progressKey = stringPreferencesKey("in_progress_test")

    /** The resume slot: the store's saves are provable against this seam. */
    override suspend fun saveTestProgress(json: String) {
        dataStore.editPreferences { it[progressKey] = json }
    }

    override suspend fun loadTestProgress(): String? =
        dataStore.data.map { it[progressKey] }.first()

    override suspend fun clearTestProgress() {
        dataStore.editPreferences { it.remove(progressKey) }
    }

    /** Clears the resume snapshot if it is for [paperId]. */
    suspend fun discardProgressFor(paperId: String) {
        val raw = loadTestProgress() ?: return
        val snapshot = com.mcqapp.domain.TestSnapshot.fromJson(raw)
        // Unparseable snapshots are dead weight either way.
        if (snapshot == null || snapshot.paperId == paperId) {
            Logger.i("REPO", "Discarding in-progress snapshot for $paperId")
            clearTestProgress()
        }
    }

    // --- Backup: every preference, generically ---

    /**
     * Every stored preference with its type, for the backup's settings.json.
     * Keyed by name rather than typed keys so a newly added preference
     * rides along without this file changing; unknown value types are left
     * out rather than half-captured.
     */
    suspend fun snapshot(): McqBackupFormat.SettingsFile {
        val prefs = dataStore.data.first().asMap()
        val out = LinkedHashMap<String, McqBackupFormat.PreferenceEntry>()
        for ((key, value) in prefs) {
            // The resume slot is session state, not a setting. Exporting it
            // would let a settings restore overwrite a newer live snapshot
            // with whatever was in progress when the backup was taken.
            // The install marker describes this installation, not the learner,
            // so it must not travel to another one either.
            if (key.name == progressKey.name ||
                key.name == InstallFreshness.MARKER_KEY.name
            ) {
                continue
            }
            val entry = when (value) {
                is Boolean -> McqBackupFormat.PreferenceEntry("boolean", JsonPrimitive(value))
                is Double -> McqBackupFormat.PreferenceEntry("double", JsonPrimitive(value))
                is Float -> McqBackupFormat.PreferenceEntry("float", JsonPrimitive(value))
                is Int -> McqBackupFormat.PreferenceEntry("int", JsonPrimitive(value))
                is Long -> McqBackupFormat.PreferenceEntry("long", JsonPrimitive(value))
                is String -> McqBackupFormat.PreferenceEntry("string", JsonPrimitive(value))
                // Not representable in the settings file (today: a string set).
                // [restore] preserves these across its wipe for exactly this
                // reason, so extending the vocabulary later is additive.
                else -> continue
            }
            out[key.name] = entry
        }
        return McqBackupFormat.SettingsFile(out)
    }

    /**
     * [snapshot] read as the values a backup's other half must agree with —
     * see [GradingGuard]. Call it on the snapshot the backup writes and again
     * on a fresh one after the study rows have streamed: equal values prove
     * both halves describe one instant.
     *
     * They are two reads of two different stores, minutes apart on a large
     * bank, and the settings screen stays interactive in between. A cut save or
     * a rule switch in that window would put one rule's settings beside the
     * other rule's reviews, and a restore trusts exactly that pairing whenever
     * the row at the restored id describes the restored pair.
     */
    internal fun gradingGuard(snapshot: McqBackupFormat.SettingsFile): GradingGuard =
        snapshot.gradingGuard()

    /** One preference's value as the export wrote it, or null when absent. */
    private fun McqBackupFormat.SettingsFile.text(name: String): String? =
        (preferences[name]?.value as? JsonPrimitive)?.content

    /**
     * Replaces every preference with the backup's values: the restore is a
     * full replace, so a setting changed since the backup does not survive
     * it. Values that fail to decode keep their current (about to be
     * cleared) state out — a malformed entry is skipped, never fatal.
     *
     * The first-start answer is invalidated before the clearing edit, not
     * after it: the database for a full backup has already been replaced by
     * the caller, so a config read in the window between `clear()` and the
     * restored keys must re-ask the restored database, not reuse the
     * pre-restore decision and seed correctness-only over restored history.
     * A throw later in the restore leaves the answer invalidated too, which
     * is the safe direction (the next read re-probes).
     */
    suspend fun restore(settings: McqBackupFormat.SettingsFile) {
        // The weights ride a separate edit through [writeWeights], because the
        // fit version has to move with them; every other preference is a
        // straight replace.
        installFreshness.invalidate()
        var restoredWeights: List<Double>? = null
        var restoredFitVersion: Int? = null
        var restoredRetiredFit = false
        dataStore.editPreferences { prefs ->
            // The resume snapshot is restored separately, and only after this
            // call. Clearing it here would destroy a live snapshot on a
            // settings-only restore, so preserve it across the replace.
            val progress = prefs[progressKey]
            // A value the export cannot represent is not in the file at all, so
            // clearing it here would destroy it silently. Keep exactly those,
            // the way the resume snapshot above is kept. The test is on the
            // value type, so a future `stringSet` preference is covered the
            // day it is added and never becomes a restore-time loss.
            val unportable = prefs.asMap().filterValues { value ->
                value !is Boolean && value !is Double && value !is Float &&
                    value !is Int && value !is Long && value !is String
            }
            prefs.clear()
            if (progress != null) prefs[progressKey] = progress
            for ((key, value) in unportable) {
                @Suppress("UNCHECKED_CAST")
                prefs[key as Preferences.Key<Any>] = value
            }
            for ((name, entry) in settings.preferences) {
                if (name == progressKey.name ||
                    name == InstallFreshness.MARKER_KEY.name
                ) {
                    continue
                }
                val value = entry.value
                if (name == fsrsParametersKey.name) {
                    val text = (value as? JsonPrimitive)?.content ?: continue
                    val parsed = text.split(',').mapNotNull { it.toDoubleOrNull() }
                    if (parsed.size == com.mcqapp.domain.FsrsScheduler.PARAMETER_COUNT) {
                        restoredWeights = parsed
                    } else if (parsed.isNotEmpty() && parsed != FSRS6_DEFAULT_PARAMETERS) {
                        // A fitted FSRS-6 set in the backup cannot be converted
                        // either; the notice says so after the restore.
                        restoredRetiredFit = true
                    }
                    continue
                }
                if (name == fsrsFitVersionKey.name) {
                    restoredFitVersion = (value as? JsonPrimitive)?.intOrNull
                    continue
                }
                when (entry.type) {
                    "boolean" -> (value as? JsonPrimitive)?.booleanOrNull?.let {
                        prefs[booleanPreferencesKey(name)] = it
                    }
                    "double" -> (value as? JsonPrimitive)?.doubleOrNull?.let {
                        prefs[doublePreferencesKey(name)] = it
                    }
                    "float" -> (value as? JsonPrimitive)?.floatOrNull?.let {
                        prefs[floatPreferencesKey(name)] = it
                    }
                    "int" -> (value as? JsonPrimitive)?.intOrNull?.let {
                        prefs[intPreferencesKey(name)] = it
                    }
                    "long" -> (value as? JsonPrimitive)?.longOrNull?.let {
                        prefs[longPreferencesKey(name)] = it
                    }
                    "string" -> (value as? JsonPrimitive)?.let {
                        prefs[stringPreferencesKey(name)] = it.content
                    }
                }
            }
        }
        // A restore can change the language too. Mirror the restored choice
        // for the pre-33 attach hook (SE6): the generic edit above wrote it to
        // DataStore, so read it back from the snapshot just applied. An absent
        // key means SYSTEM, which clears the mirror as well.
        val restoredLanguage = AppLanguage.fromStored(
            (settings.preferences[AppLanguage.PREFERENCE_KEY]?.value as? JsonPrimitive)?.content
        )
        AppLanguageCache.write(context, restoredLanguage)

        // A pre-v26 backup carries weights but no fit version. Version 0 is
        // the honest label there: the backup cannot say which fit produced
        // them, and claiming a bump would invent provenance.
        //
        // A retired FSRS-6 fit is the same story even when the backup recorded
        // a version: the defaults written here were never fitted under FSRS-7,
        // so carrying the old version over would claim provenance they do not
        // have.
        writeWeights(
            restoredWeights ?: com.mcqapp.domain.FsrsScheduler.DEFAULT_FSRS_PARAMETERS,
            forceVersion = if (restoredRetiredFit) 0 else (restoredFitVersion ?: 0)
        )
        // The rebuild cursor names a `review_log` row id from the device the
        // backup was taken on; the restored rows have their own ids, so a
        // restored cursor cannot be trusted to resume. Start the rebuild from
        // scratch (the caller runs it immediately after restoring).
        dataStore.editPreferences {
            it.remove(fsrsRebuildCursorKey)
            it.remove(fsrsRebuildDoneKey)
            it.remove(fsrsFastRepairDoneKey)
        }
        if (restoredRetiredFit) {
            dataStore.editPreferences { it[fsrs7NoticeKey] = true }
        }
        // The restore replaced both the preferences and (for a full backup)
        // the database. [installFreshness] was invalidated before the clear
        // above; [McqRepository.settingsRestore] invalidates it again in a
        // `finally` so a throw after this point cannot leave the pre-restore
        // answer cached either.
    }
}
