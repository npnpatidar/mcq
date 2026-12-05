package com.mcqapp.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.mcqapp.ui.browse.BrowseViewModel
import com.mcqapp.ui.editor.EditorSource
import com.mcqapp.ui.editor.EditorViewModel
import com.mcqapp.ui.results.ResultsViewModel
import com.mcqapp.ui.study.StudyViewModel
import com.mcqapp.ui.test.TestViewModel

class TestViewModelFactory(
    private val application: Application,
    private val paperId: String,
    private val categoryIds: List<String>,
    private val mistakesOnly: Boolean = false,
    private val drillCount: Int = 0,
    private val drillMinutes: Int = 0,
    private val durationMinutes: Int = com.mcqapp.domain.ExamTiming.USE_PAPER_DURATION,
    private val testType: String = "",
    private val requestedCount: Int = 0,
    private val exclusionMode: String = "",
    private val breadth: String = "",
    private val variant: String = ""
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return TestViewModel(
            application, paperId, categoryIds, mistakesOnly, drillCount, drillMinutes,
            durationMinutes, testType, requestedCount, exclusionMode, breadth, variant
        ) as T
    }
}

class ResultsViewModelFactory(
    private val application: Application,
    private val attemptId: Long
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return ResultsViewModel(application, attemptId) as T
    }
}

class EditorViewModelFactory(
    private val application: Application,
    private val questionId: String,
    private val paperId: String,
    private val categoryId: String,
    private val source: EditorSource = EditorSource.UNSPECIFIED
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return EditorViewModel(application, questionId, paperId, categoryId, source) as T
    }
}

class BrowseViewModelFactory(
    private val application: Application,
    private val paperId: String,
    private val initialCategoryFilterIds: List<String> = emptyList(),
    private val initialTagFolded: String = "",
    private val initialTagFoldeds: List<String> = emptyList(),
    private val initialTagMatchMode: com.mcqapp.ui.browse.TagMatchMode = com.mcqapp.ui.browse.TagMatchMode.OR
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return BrowseViewModel(
            application,
            paperId,
            initialCategoryFilterIds,
            initialTagFolded,
            initialTagFoldeds,
            initialTagMatchMode
        ) as T
    }
}

class StudyViewModelFactory(
    private val application: Application,
    private val paperId: String,
    private val categoryIds: List<String> = emptyList(),
    private val leechesOnly: Boolean = false,
    private val tag: String = "",
    private val mistakes: Boolean = false,
    private val bookmarks: Boolean = false
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return StudyViewModel(
            application, paperId, categoryIds, leechesOnly, tag, mistakes, bookmarks
        ) as T
    }
}
