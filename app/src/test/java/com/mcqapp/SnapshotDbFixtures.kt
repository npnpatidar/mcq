package com.mcqapp

import com.mcqapp.data.backup.BackupRestorer
import com.mcqapp.data.backup.BackupSource
import com.mcqapp.data.backup.McqBackupFormat
import com.mcqapp.data.io.AttemptDto
import com.mcqapp.data.io.AttemptResultDto
import com.mcqapp.data.io.CategoryDto
import com.mcqapp.data.io.McqFileDto
import com.mcqapp.data.io.OptionDto
import com.mcqapp.data.io.PaperDto
import com.mcqapp.data.io.PassageDto
import com.mcqapp.data.io.QuestionDto
import com.mcqapp.data.local.AppDatabase
import kotlinx.serialization.json.JsonPrimitive

/** Seeded library + study state shared by the Robolectric snapshot tests. */
internal object SnapshotDbFixtures {

    const val IN_PROGRESS = """{"paperId":"paper-1","index":3}"""

    val settings = McqBackupFormat.SettingsFile(
        preferences = mapOf(
            "theme_mode" to McqBackupFormat.PreferenceEntry("string", JsonPrimitive("light")),
            "font_scale" to McqBackupFormat.PreferenceEntry("float", JsonPrimitive(1.25f))
        )
    )

    fun content(): McqFileDto = McqFileDto(
        version = 2,
        papers = listOf(
            PaperDto(
                id = "paper-1",
                title = "Snapshot Paper",
                description = "seeded paper",
                durationMinutes = 45,
                negativeMarking = 0.5,
                categories = listOf(
                    CategoryDto(
                        id = "cat-root",
                        title = "Root",
                        questions = listOf(
                            QuestionDto(
                                id = "q-1",
                                text = "What is 2+2?",
                                marks = 2.5,
                                difficulty = "hard",
                                tags = listOf("arithmetic", "tricky"),
                                options = listOf(
                                    OptionDto(id = "a", text = "Three"),
                                    OptionDto(id = "b", text = "Four")
                                ),
                                correctOptionIds = listOf("b"),
                                explanation = "Because four."
                            ),
                            QuestionDto(
                                id = "q-2",
                                text = "Plain one",
                                options = listOf(
                                    OptionDto(id = "a", text = "Yes"),
                                    OptionDto(id = "b", text = "No")
                                ),
                                correctOptionIds = listOf("a")
                            )
                        )
                    )
                )
            )
        ),
        bookmarks = listOf("q-2"),
        attempts = listOf(
            AttemptDto(
                paperId = "paper-1",
                title = "Snapshot Paper",
                totalQuestions = 2,
                correctCount = 1,
                wrongCount = 1,
                skippedCount = 0,
                score = 2.5,
                maxScore = 3.5,
                durationSeconds = 120,
                finishedAt = 1_700_000_000_000,
                results = listOf(
                    AttemptResultDto(
                        questionId = "q-1",
                        categoryTitle = "Root",
                        text = "What is 2+2?",
                        optionsJson = "[]",
                        correctOptionIds = "b",
                        selectedOptionIds = "a",
                        isCorrect = false,
                        explanation = "Because four.",
                        dwellSeconds = 12
                    )
                )
            )
        ),
        passages = listOf(
            PassageDto(
                id = "passage-1",
                title = "A passage",
                categoryId = "cat-root",
                elements = listOf(com.mcqapp.domain.ContentElement.TextElement("Shared context."))
            )
        )
    )

    fun study(): McqBackupFormat.StudyFile = McqBackupFormat.StudyFile(
        // Hashes are intentionally dummy: BackupRestorer.reconcileRestoredCardHashes
        // rewrites them to the imported questions' hashes, as a restore must.
        cardState = listOf(
            McqBackupFormat.CardStateRow(
                paperId = "paper-1",
                questionId = "q-1",
                ease = 2.31,
                intervalDays = 9,
                dueAt = 1_800_000_000_000,
                reps = 7,
                lapses = 1,
                leech = false,
                lastReviewedAt = 1_750_000_000_000,
                contentHash = "dummy-1",
                difficulty = 5.5,
                stability = 21.0,
                stabilityFast = 12.5,
                cardState = "REVIEW",
                reviewCount = 7
            ),
            McqBackupFormat.CardStateRow(
                paperId = "paper-1",
                questionId = "q-2",
                ease = 2.5,
                intervalDays = 0,
                dueAt = 0,
                reps = 0,
                lapses = 0,
                leech = true,
                lastReviewedAt = 0,
                contentHash = "dummy-2",
                cardState = "NEW"
            )
        ),
        reviewLog = listOf(
            McqBackupFormat.ReviewLogRow(
                id = 11,
                paperId = "paper-1",
                questionId = "q-1",
                rating = 3,
                reviewedAt = 1_750_000_000_000,
                elapsedSeconds = 15,
                stateBefore = "REVIEW",
                stabilityAfter = 21.0,
                difficultyAfter = 5.5,
                intervalDaysAfter = 9
            )
        ),
        paperCreated = listOf(
            McqBackupFormat.PaperCreated(
                id = "paper-1",
                createdAt = 1_600_000_000_000,
                sortOrder = 2
            )
        ),
        panels = listOf(
            McqBackupFormat.PanelRow(
                id = 4,
                paperId = "paper-1",
                name = "Half",
                createdAt = 1_700_000_000_500,
                questionIds = listOf("q-2", "q-1")
            )
        ),
        blueprints = listOf(
            McqBackupFormat.BlueprintRow(
                id = 5,
                paperId = "paper-1",
                name = "Blueprint",
                createdAt = 1_700_000_000_600,
                sections = listOf(
                    McqBackupFormat.BlueprintSectionRow(categoryId = "cat-root", parts = 2)
                )
            )
        ),
        gradingVersions = listOf(
            McqBackupFormat.GradingVersionRow(
                id = 2,
                easySeconds = 6,
                slowSeconds = 60,
                effectiveFrom = 1_700_000_000_100,
                reason = "manual",
                correctnessOnly = true
            )
        ),
        studySessions = listOf(
            McqBackupFormat.StudySessionRow(
                id = 3,
                paperId = "paper-1",
                startedAt = 1_700_000_000_000,
                endedAt = 1_700_000_600_000,
                activeSeconds = 600
            )
        ),
        inProgressTest = IN_PROGRESS
    )

    fun backup(): McqBackupFormat.Backup = McqBackupFormat.Backup(
        manifest = McqBackupFormat.Manifest(
            dbVersion = 30,
            appVersion = "test-1.0",
            exportedAt = 1_700_000_000_000,
            papers = 1,
            questions = 2,
            attempts = 1,
            reviews = 1
        ),
        content = content(),
        study = study(),
        settings = settings
    )

    suspend fun seed(db: AppDatabase) {
        BackupRestorer(db).restore(backup())
    }

    suspend fun dump(db: AppDatabase, inProgress: String? = IN_PROGRESS): McqBackupFormat.Backup =
        BackupSource(db).collect("test-1.0", inProgressTest = inProgress)
}
