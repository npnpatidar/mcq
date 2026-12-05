package com.mcqapp.ui.navigation

import android.net.Uri
import androidx.navigation.NavType
import androidx.navigation.navArgument

/** The Tags screen's argument-free destination; every route below has ids. */
const val TAGS_ROUTE = "tags"

/**
 * Destination templates shared by [McqNavHost] and the Tags UI test's recording
 * navigator. One spelling means the harness cannot silently drift from the
 * graph it pretends to exercise. The builders below emit concrete URLs; these
 * constants are the Navigation placeholders for the same three destinations.
 */
internal const val TEST_ROUTE_TEMPLATE =
    "test?paperId={paperId}&categories={categories}&mistakes={mistakes}&drillCount={drillCount}&drillMinutes={drillMinutes}&minutes={minutes}&type={type}&count={count}&exclusion={exclusion}&breadth={breadth}&variant={variant}"

internal const val BROWSE_ROUTE_TEMPLATE =
    "browse/{paperId}?focus={focus}&categories={categories}&tag={tag}&tags={tags}&tagMode={tagMode}"

internal const val STUDY_ROUTE_TEMPLATE =
    "study/{paperId}?categories={categories}&leechesOnly={leechesOnly}&tag={tag}&mistakes={mistakes}&bookmarks={bookmarks}"

/** Arguments for [TEST_ROUTE_TEMPLATE], in the graph and in the test harness. */
internal fun testRouteArguments() = listOf(
    navArgument("paperId") { type = NavType.StringType },
    navArgument("categories") { type = NavType.StringType; defaultValue = "" },
    navArgument("mistakes") { type = NavType.BoolType; defaultValue = false },
    navArgument("drillCount") { type = NavType.IntType; defaultValue = 0 },
    navArgument("drillMinutes") { type = NavType.IntType; defaultValue = 0 },
    navArgument("minutes") { type = NavType.IntType; defaultValue = -1 },
    navArgument("type") { type = NavType.StringType; defaultValue = "" },
    navArgument("count") { type = NavType.IntType; defaultValue = 0 },
    navArgument("exclusion") { type = NavType.StringType; defaultValue = "" },
    navArgument("breadth") { type = NavType.StringType; defaultValue = "" },
    navArgument("variant") { type = NavType.StringType; defaultValue = "" }
)

/** Arguments for [BROWSE_ROUTE_TEMPLATE]. */
internal fun browseRouteArguments() = listOf(
    navArgument("paperId") { type = NavType.StringType },
    navArgument("focus") { type = NavType.StringType; defaultValue = "" },
    navArgument("categories") { type = NavType.StringType; defaultValue = "" },
    // Folded tag identity; absent on older links, which leaves Browse unfiltered.
    navArgument("tag") { type = NavType.StringType; defaultValue = "" },
    // CSV of folded tags (multi-select). Backward compat: `tag` still works.
    navArgument("tags") { type = NavType.StringType; defaultValue = "" },
    // OR/AND for multi-tag matching.
    navArgument("tagMode") { type = NavType.StringType; defaultValue = "OR" }
)

/** Arguments for [STUDY_ROUTE_TEMPLATE]. */
internal fun studyRouteArguments() = listOf(
    navArgument("paperId") { type = NavType.StringType },
    navArgument("categories") { type = NavType.StringType; defaultValue = "" },
    navArgument("leechesOnly") { type = NavType.BoolType; defaultValue = false },
    navArgument("tag") { type = NavType.StringType; defaultValue = "" },
    navArgument("mistakes") { type = NavType.BoolType; defaultValue = false },
    navArgument("bookmarks") { type = NavType.BoolType; defaultValue = false }
)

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
 * A dependency-free equivalent of [encode] for tests and callers that must run
 * on a host without Android. Android's `Uri.encode` leaves ASCII letters,
 * digits and `-_.!~*'()` alone and escapes every other UTF-8 byte as `%XX`
 * with upper-case hex (AOSP `Uri.encode`, https://android.googlesource.com/platform/frameworks/base/+/refs/heads/master/core/java/android/net/Uri.java).
 */
internal fun encodeUriValue(value: String): String {
    val hex = "0123456789ABCDEF"
    return buildString {
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val v = byte.toInt() and 0xFF
            val ch = v.toChar()
            when {
                ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' -> append(ch)
                ch in "-_.!~*'()" -> append(ch)
                else -> {
                    append('%')
                    append(hex[v shr 4])
                    append(hex[v and 0x0F])
                }
            }
        }
    }
}

/**
 * The comma-joined category list, each id encoded twice: Navigation decodes
 * the query argument once, so a single encoding would hand a comma inside an
 * id back as a separator — one id `"a,b"` became two ids, possibly matching
 * other real categories (consolidated_bugs.md D12). [encode] is injected so
 * the Android and pure-JVM route builders share this one implementation.
 */
internal fun encodeCategoryListWith(
    ids: List<String>,
    encode: (String) -> String
): String = ids.joinToString(",") { encode(encode(it)) }

/** The inverse of [encodeCategoryListWith] after Navigation's own decode. */
internal fun decodeCategoryList(raw: String): List<String> =
    raw.split(",").filter { it.isNotBlank() }.map { Uri.decode(it) }

/**
 * The `tag=` value of [browseRoute], folded and percent-encoded without
 * touching [android.net.Uri]. Keeping this one value pure lets the route's
 * tag contract — folded identity and safe escaping — be tested on any host,
 * including ARM64 where Robolectric cannot run. Unreserved bytes are left
 * alone; everything else (including `%`, `&`, `=` and non-ASCII) is escaped.
 *
 * The value is encoded **exactly once**, and the contract the route has to
 * honour is the single decode the framework performs when it reads a query
 * argument: `NavDeepLink.getMatchingQueryArguments` reads it with
 * `Uri.getQueryParameters` (which decodes the value it returns) and hands the
 * decoded string straight to the argument's `NavType` — the older builds that
 * decoded a second time were fixed upstream in "Only decode deep link args
 * once" (https://github.com/androidx/androidx/commit/20308453fed8feb34c6eafd4dc51fe0d2ba575f2,
 * Navigation 2.4.1 / 2.5.0-alpha01; issue
 * https://issuetracker.google.com/issues/210711399), and this app depends on
 * 2.10.2. Decoding once is also exactly one inversion of encoding once, so a
 * tag that already carries a percent escape — a folded identity such as
 * `50%20off` — survives intact; a second escape would leave Browse holding the
 * *escaped* string, and `BrowseViewModel.updateTagFilter` would fold that into
 * an identity no stored tag matches (empty list).
 *
 * The one-escape contract is pinned in
 * `BrowseTagFilterPersistenceTest.aRouteTagIsFoldedEscapedAndRoundTrips` and in
 * `RoutesTest.theBrowseTagSurvivesTheDecodeTheFrameworkPerforms`.
 */
internal fun browseTagRouteValue(tag: String): String =
    browseTagEscape(com.mcqapp.domain.TagNormalizer.fold(tag))

/**
 * One percent-escape pass over a folded tag, on the character set this value
 * has always used (only `-_.~` unreserved, escaping `!*'()` as well). The pure
 * twin of [encode]; kept local to the tag so it can be tested without Android
 * on this host.
 */
private fun browseTagEscape(value: String): String = buildString {
    val hex = "0123456789ABCDEF"
    for (byte in value.toByteArray(Charsets.UTF_8)) {
        val v = byte.toInt() and 0xFF
        when {
            v in 'A'.code..'Z'.code -> append(v.toChar())
            v in 'a'.code..'z'.code -> append(v.toChar())
            v in '0'.code..'9'.code -> append(v.toChar())
            v in intArrayOf('-'.code, '_'.code, '.'.code, '~'.code) -> append(v.toChar())
            else -> {
                append('%')
                append(hex[v shr 4])
                append(hex[v and 0x0F])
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
    tag: String = "",
    tags: List<String> = emptyList(),
    tagMode: String = "OR"
): String = browseRouteWith(
    encode = ::encode,
    paperId = paperId,
    focusQuestionId = focusQuestionId,
    categoryIds = categoryIds,
    tag = tag,
    tags = tags,
    tagMode = tagMode
)

/** The byte-identical Browse route built with a pure encoder (Tags actions). */
internal fun browseRoutePure(
    paperId: String,
    tag: String = "",
    tags: List<String> = emptyList(),
    tagMode: String = "OR"
): String = browseRouteWith(
    encode = ::encodeUriValue,
    paperId = paperId,
    tag = tag,
    tags = tags,
    tagMode = tagMode
)

/** One construction for both encoders; no existing caller's URL shape changes. */
private fun browseRouteWith(
    encode: (String) -> String,
    paperId: String,
    focusQuestionId: String? = null,
    categoryIds: List<String> = emptyList(),
    tag: String = "",
    tags: List<String> = emptyList(),
    tagMode: String = "OR"
): String {
    val single = browseTagRouteValue(tag)
    val foldedTags = (tags + listOf(tag))
        .map { com.mcqapp.domain.TagNormalizer.fold(it) }
        .filter { it.isNotEmpty() }
        .distinct()
    val params = buildList {
        if (focusQuestionId != null) add("focus=${encode(focusQuestionId)}")
        if (categoryIds.isNotEmpty()) add("categories=${encodeCategoryListWith(categoryIds, encode)}")
        if (foldedTags.size == 1) {
            add("tag=${browseTagEscape(foldedTags.first())}")
        } else if (foldedTags.size > 1) {
            add("tags=${encode(foldedTags.joinToString(","))}")
            if (tagMode.equals("AND", ignoreCase = true)) add("tagMode=AND")
        } else if (single.isNotEmpty()) {
            add("tag=$single")
        }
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
): String = studyRouteWith(
    encode = ::encode,
    paperId = paperId,
    categoryIds = categoryIds,
    leechesOnly = leechesOnly,
    tag = tag,
    mistakes = mistakes,
    bookmarks = bookmarks
)

/** The byte-identical Study route built with a pure encoder (Tags actions). */
internal fun studyRoutePure(paperId: String, tag: String): String = studyRouteWith(
    encode = ::encodeUriValue,
    paperId = paperId,
    tag = tag
)

/** One construction for both encoders; no existing caller's URL shape changes. */
private fun studyRouteWith(
    encode: (String) -> String,
    paperId: String,
    categoryIds: List<String> = emptyList(),
    leechesOnly: Boolean = false,
    tag: String = "",
    mistakes: Boolean = false,
    bookmarks: Boolean = false
): String {
    val query = buildList {
        if (categoryIds.isNotEmpty()) add("categories=${encodeCategoryListWith(categoryIds, encode)}")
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
): String = testRouteWith(
    encode = ::encode,
    paperId = paperId,
    categoryIds = categoryIds,
    mistakes = mistakes,
    drillCount = drillCount,
    drillMinutes = drillMinutes,
    minutes = minutes,
    type = type,
    count = count,
    exclusion = exclusion,
    breadth = breadth,
    variant = variant
)

/** The byte-identical Test route built with a pure encoder (Tags actions). */
internal fun testRoutePure(
    paperId: String,
    type: String,
    count: Int,
    variant: String
): String = testRouteWith(
    encode = ::encodeUriValue,
    paperId = paperId,
    type = type,
    count = count,
    variant = variant
)

/** One construction for both encoders; no existing caller's URL shape changes. */
private fun testRouteWith(
    encode: (String) -> String,
    paperId: String,
    categoryIds: List<String> = emptyList(),
    mistakes: Boolean = false,
    drillCount: Int = 0,
    drillMinutes: Int = 0,
    minutes: Int = com.mcqapp.domain.ExamTiming.USE_PAPER_DURATION,
    type: String = "",
    count: Int = 0,
    exclusion: String = "",
    breadth: String = "",
    variant: String = ""
): String = "test?paperId=${encode(paperId)}" +
    "&categories=${encodeCategoryListWith(categoryIds, encode)}" +
    "&mistakes=$mistakes" +
    "&drillCount=$drillCount" +
    "&drillMinutes=$drillMinutes" +
    "&minutes=$minutes" +
    "&type=${encode(type)}" +
    "&count=$count" +
    "&exclusion=${encode(exclusion)}" +
    "&breadth=${encode(breadth)}" +
    "&variant=${encode(variant)}"
