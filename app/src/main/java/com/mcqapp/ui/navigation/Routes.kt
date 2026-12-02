package com.mcqapp.ui.navigation

import android.net.Uri

/**
 * Builds navigation routes with every id percent-encoded.
 *
 * Ids come from imported files and are not validated, so an id containing
 * `&`, `#`, `/` or `?` used to reshape the route: `"id": "x&paperId=other"`
 * opened the editor against a different paper, and a following save wrote the
 * question into it. Navigation decodes query values for us, so encoding at the
 * point of construction is the whole fix.
 *
 * Centralising the routes also keeps a new screen from reintroducing the bug by
 * interpolating an id by hand.
 */
internal fun encode(value: String): String = Uri.encode(value)

/**
 * The comma-joined category list, each id encoded twice: Navigation decodes
 * the query argument once, so a single encoding would hand a comma inside an
 * id back as a separator — one id `"a,b"` became two ids, possibly matching
 * other real categories (consolidated_bugs.md D12).
 */
internal fun encodeCategoryList(ids: List<String>): String =
    ids.joinToString(",") { encode(encode(it)) }

/** The inverse of [encodeCategoryList] after Navigation's own decode. */
internal fun decodeCategoryList(raw: String): List<String> =
    raw.split(",").filter { it.isNotBlank() }.map { Uri.decode(it) }

/**
 * The `tag=` value of [browseRoute], folded and percent-encoded without
 * touching [android.net.Uri]. Keeping this one value pure lets the route's
 * tag contract — folded identity and safe escaping — be tested on any host,
 * including ARM64 where Robolectric cannot run. Unreserved bytes are left
 * alone; everything else (including `%`, `&`, `=` and non-ASCII) is escaped.
 */
internal fun browseTagRouteValue(tag: String): String {
    val hex = "0123456789ABCDEF"
    return buildString {
        for (byte in com.mcqapp.domain.TagNormalizer.fold(tag).toByteArray(Charsets.UTF_8)) {
            val value = byte.toInt() and 0xFF
            when {
                value in 'A'.code..'Z'.code -> append(value.toChar())
                value in 'a'.code..'z'.code -> append(value.toChar())
                value in '0'.code..'9'.code -> append(value.toChar())
                value in intArrayOf('-'.code, '_'.code, '.'.code, '~'.code) -> append(value.toChar())
                else -> {
                    append('%')
                    append(hex[value shr 4])
                    append(hex[value and 0x0F])
                }
            }
        }
    }
}

/**
 * The editor route. [source] names what is being edited (`database`, `new`,
 * `import`); it is appended only when given so every pre-source caller keeps
 * its exact URL shape. An absent source stays inferable from the question id,
 * but an import edit must state itself: after process death the draft is gone
 * and the id alone would point at an unrelated database row
 * (question_editor_audit.md H-04).
 */
fun editorRoute(
    questionId: String,
    paperId: String,
    categoryId: String,
    source: String = ""
): String =
    "editor?questionId=${encode(questionId)}" +
        "&paperId=${encode(paperId)}" +
        "&categoryId=${encode(categoryId)}" +
        if (source.isBlank()) "" else "&source=${encode(source)}"

/**
 * The passage management route. [editPassageId] opens the full-screen editor
 * for one passage on arrival; it is percent-encoded like every other id and
 * omitted when blank, so the Library entry point keeps its exact URL shape.
 */
fun passagesRoute(editPassageId: String? = null): String =
    if (editPassageId.isNullOrBlank()) {
        "passages"
    } else {
        "passages?editId=" + encode(editPassageId)
    }

/**
 * Browse's route. [categoryIds] seed the screen's category filter (the ticked
 * branches, not the expanded scope: the destination re-expands them from the
 * paper it already loads), and are appended only when there are any, so every
 * pre-scope caller keeps its URL shape. [tag] is an optional FOLDED tag
 * identity for the exact-tag filter (a later Tags screen's "Browse these"):
 * it is folded again at the point of construction and encoded like every
 * other untrusted value, so a tag containing `&` cannot reshape the route.
 */
fun browseRoute(
    paperId: String,
    focusQuestionId: String? = null,
    categoryIds: List<String> = emptyList(),
    tag: String = ""
): String {
    val tagValue = browseTagRouteValue(tag)
    val params = buildList {
        if (focusQuestionId != null) add("focus=${encode(focusQuestionId)}")
        if (categoryIds.isNotEmpty()) add("categories=${encodeCategoryList(categoryIds)}")
        if (tagValue.isNotEmpty()) add("tag=$tagValue")
    }
    return "browse/${encode(paperId)}" + if (params.isEmpty()) "" else "?" + params.joinToString("&")
}

/**
 * [categoryIds] are the **ticked** ids, not the expanded scope: the header
 * JSON is rewritten on every answer, and an expanded scope would cost a write
 * per category per tap. The destination re-expands them from the paper it
 * already loads (§6.4).
 */
fun studyRoute(
    paperId: String,
    categoryIds: List<String> = emptyList(),
    leechesOnly: Boolean = false,
    /** Folded tag identity; a tag-scoped sitting draws only those questions. */
    tag: String = "",
    /** A mistake-scoped sitting draws the paper's currently-wrong questions. */
    mistakes: Boolean = false,
    /**
     * A bookmark-scoped sitting draws the paper's bookmarked questions through
     * the same id-based queue tag/mistakes use. Appended last, like the other
     * optional flags, so every pre-bookmark caller keeps its exact URL shape.
     */
    bookmarks: Boolean = false
): String {
    val query = buildList {
        if (categoryIds.isNotEmpty()) add("categories=${encodeCategoryList(categoryIds)}")
        if (leechesOnly) add("leechesOnly=true")
        if (tag.isNotBlank()) add("tag=${encode(tag)}")
        if (mistakes) add("mistakes=true")
        if (bookmarks) add("bookmarks=true")
    }
    return "study/${encode(paperId)}" + if (query.isEmpty()) "" else "?" + query.joinToString("&")
}

fun resultsRoute(attemptId: Long): String = "results/$attemptId"

fun testRoute(
    paperId: String,
    categoryIds: List<String> = emptyList(),
    mistakes: Boolean = false,
    drillCount: Int = 0,
    drillMinutes: Int = 0,
    /** Per-attempt duration in minutes; -1 = the paper's own duration. */
    minutes: Int = com.mcqapp.domain.ExamTiming.USE_PAPER_DURATION,
    /**
     * The bounded-Test selector (a [com.mcqapp.domain.TestType] name), or
     * blank for a legacy deep link. The setup sheet passes this with [count];
     * the old drill and mistakes links leave it blank and stay legacy.
     */
    type: String = "",
    /** The requested length (20..150 step 10); 0 for a legacy link. */
    count: Int = 0,
    /** The exclusion rule name; blank means [com.mcqapp.domain.ExclusionMode.NONE]. */
    exclusion: String = "",
    /** The Weakest/Mixed breadth name; blank means the medium default. */
    breadth: String = "",
    /**
     * The custom type's choice (phase 3: tag or difficulty name); blank for
     * every non-custom type. The variant is the *folded* tag: the session
     * folds again before reading the index, so case cannot split the pool.
     */
    variant: String = ""
): String = "test?paperId=${encode(paperId)}" +
    "&categories=${encodeCategoryList(categoryIds)}" +
    "&mistakes=$mistakes" +
    "&drillCount=$drillCount" +
    "&drillMinutes=$drillMinutes" +
    "&minutes=$minutes" +
    "&type=${encode(type)}" +
    "&count=$count" +
    "&exclusion=${encode(exclusion)}" +
    "&breadth=${encode(breadth)}" +
    "&variant=${encode(variant)}"
