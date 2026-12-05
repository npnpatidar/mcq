package com.mcqapp

import android.net.Uri
import com.mcqapp.ui.navigation.browseRoute
import com.mcqapp.ui.navigation.decodeCategoryList
import com.mcqapp.ui.navigation.editorRoute
import com.mcqapp.ui.navigation.passagesRoute
import com.mcqapp.ui.navigation.resultsRoute
import com.mcqapp.ui.navigation.studyRoute
import com.mcqapp.ui.navigation.testRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Ids reach the navigation layer straight from imported files, so they are not
 * trusted to be free of `&`, `#`, `/` or `?`. An unencoded id used to reshape
 * the destination route.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoutesTest {

    private val hostile = "x&paperId=other-paper"
    private val slashy = "a/b?c#d"

    @Test
    fun anEditorRouteCannotBeHijackedByAnId() {
        val route = editorRoute(hostile, "p1", "c1")
        // Exactly the three declared parameters, in order.
        assertEquals(
            "editor?questionId=x%26paperId%3Dother-paper&paperId=p1&categoryId=c1",
            route
        )
        assertEquals(
            3,
            route.split("&").count { it.contains('=') }
        )
    }

    @Test
    fun anEditorRouteEncodesEverySegment() {
        assertEquals(
            "editor?questionId=a%2Fb%3Fc%23d&paperId=&categoryId=",
            editorRoute(slashy, "", "")
        )
    }

    @Test
    fun theEditorRouteCarriesItsSourceWithoutChangingTheOldShape() {
        // Pre-source callers (library, Browse) keep their URL byte-for-byte.
        assertEquals(
            "editor?questionId=q1&paperId=p1&categoryId=c1",
            editorRoute("q1", "p1", "c1")
        )
        // An import edit must state itself: the id alone would load a
        // same-id database row after process death (H-04).
        assertEquals(
            "editor?questionId=q1&paperId=&categoryId=&source=import",
            editorRoute("q1", "", "", source = "import")
        )
    }

    @Test
    fun ordinaryIdsAreUnchanged() {
        assertEquals("paper-1", Uri.decode(testRoute("paper-1").substringAfter("paperId=").substringBefore("&")))
        assertEquals("study/paper-1", studyRoute("paper-1"))
        assertEquals("browse/paper-1", browseRoute("paper-1"))
        assertEquals("browse/paper-1?focus=q1", browseRoute("paper-1", "q1"))
        assertEquals("results/42", resultsRoute(42L))
    }

    @Test
    fun aPathSegmentWithASlashStaysOneSegment() {
        val route = studyRoute(slashy)
        assertEquals("study/a%2Fb%3Fc%23d", route)
        assertEquals(1, route.removePrefix("study/").count { it == '/' } + 1)
    }

    @Test
    fun theCategoryListSurvivesCommas() {
        val route = testRoute("p1", listOf("c1", "c2"))
        assertEquals(
            listOf("c1", "c2"),
            decodeCategoryList(Uri.decode(route.substringAfter("categories=").substringBefore("&")))
        )
        // Each id is encoded twice: Navigation decodes the query argument once,
        // so a comma INSIDE an id must still be escaped after that decode, or
        // it would split exactly like the separator (consolidated_bugs.md D12).
        val sneaky = testRoute("p1", listOf("a,b"))
        assertEquals(
            listOf("a,b"),
            decodeCategoryList(Uri.decode(sneaky.substringAfter("categories=").substringBefore("&")))
        )
    }

    @Test
    fun aCategoryIdCannotSmuggleAnotherParameter() {
        val route = testRoute("p1", listOf("c1&mistakes=true"))
        assertEquals(1, route.split("&").count { it.startsWith("categories=") })
        assertEquals("false", route.substringAfter("&mistakes=").substringBefore("&"))
    }

    @Test
    fun thePassagesRouteCarriesAnEncodedOptionalEditorId() {
        assertEquals("passages", passagesRoute())
        assertEquals("passages", passagesRoute(null))
        assertEquals("passages", passagesRoute(""))
        assertEquals("passages", passagesRoute("   "))
        assertEquals("passages?editId=p1", passagesRoute("p1"))

        // The id is untrusted: every query/path delimiter must be encoded, not
        // allowed to reshape the destination route.
        val route = passagesRoute(slashy + "&x=y")
        assertEquals("passages?editId=a%2Fb%3Fc%23d%26x%3Dy", route)
        assertEquals("a/b?c#d&x=y", Uri.decode(route.substringAfter("editId=")))

        // A percent is the escape character itself; it must be doubled so one
        // decode yields the original, not a second decoding pass.
        val percent = "100%&done"
        val percentRoute = passagesRoute(percent)
        assertEquals("passages?editId=100%25%26done", percentRoute)
        assertEquals(percent, Uri.decode(percentRoute.substringAfter("editId=")))
    }

    @Test
    fun theBrowseRouteCarriesAScopedFilterWithoutChangingTheOldShapes() {
        // Pre-scope callers keep their URL byte-for-byte.
        assertEquals("browse/paper-1", browseRoute("paper-1"))
        assertEquals("browse/paper-1?focus=q1", browseRoute("paper-1", "q1"))

        val route = browseRoute("paper-1", categoryIds = listOf("c1", "c2"))
        assertEquals("browse/paper-1?categories=c1,c2", route)
        assertEquals(
            listOf("c1", "c2"),
            decodeCategoryList(route.substringAfter("categories="))
        )
        assertEquals(
            "browse/paper-1?focus=q1&categories=c1",
            browseRoute("paper-1", focusQuestionId = "q1", categoryIds = listOf("c1"))
        )
    }

    @Test
    fun theBrowseRouteCarriesAFoldedTagWithoutReshapingTheUrl() {
        assertEquals("browse/paper-1", browseRoute("paper-1", tag = "  "))
        val route = browseRoute(
            "paper-1", focusQuestionId = "q1", categoryIds = listOf("c1"), tag = "  Café & Co  "
        )
        // The tag is escaped once: the framework decodes a query argument once,
        // so one decode yields the exact folded identity Browse filters by.
        assertEquals(
            "focus=q1&categories=c1&tag=caf%C3%A9%20%26%20co",
            route.substringAfter("?")
        )
        assertEquals("café & co", Uri.decode(route.substringAfter("tag=")))
        assertEquals(1, route.split("&").count { it.startsWith("tag=") })
        assertEquals("browse/paper-1", browseRoute("paper-1"))
    }

    @Test
    fun theBrowseTagSurvivesTheDecodeTheFrameworkPerforms() {
        // An unencoded tag could reshape the route (a `&` starting a new
        // parameter, a `/` or `?` splitting it). The framework decodes a query
        // argument once, so the ONE decode of this value has to give back the
        // exact folded identity — a second escape would leave Browse holding the
        // escaped string and matching no stored tag (empty list).
        val hostile = "a&b/c?d%e%41f"
        val route = browseRoute("paper-1", tag = hostile)
        assertEquals("browse/paper-1", route.substringBefore("?"))

        // Read only the query part: the route's path segment contains no `&`,
        // so splitting the whole string found nothing.
        val query = route.substringAfter("?").split("&")
        assertEquals(1, query.count { it.startsWith("tag=") })
        val value = query.single { it.startsWith("tag=") }.substringAfter("tag=")

        // Every delimiter is escaped, so the tag stays one parameter.
        assertEquals("a%26b%2Fc%3Fd%25e%2541f", value)
        assertFalse(route, "?" in value)
        assertFalse(route, "&" in value)
        // One decode yields the folded identity exactly.
        assertEquals(com.mcqapp.domain.TagNormalizer.fold(hostile), Uri.decode(value))
    }

    @Test
    fun theBrowseRouteCarriesMultipleTagsAndMode() {
        // Multiple tags emit tags= (folded CSV) and tagMode=AND; default OR omits tagMode.
        val andRoute = browseRoute("paper-1", tags = listOf(" Algebra ", "Geometry"), tagMode = "AND")
        assertEquals("browse/paper-1?tags=algebra%2Cgeometry&tagMode=AND", andRoute)

        val orRoute = browseRoute("paper-1", tags = listOf("Algebra", "Geometry"))
        assertEquals("browse/paper-1?tags=algebra%2Cgeometry", orRoute)
        assertFalse(orRoute.contains("tagMode="))

        // Single tag keeps backward-compat tag= (no tags=/tagMode=).
        val single = browseRoute("paper-1", tags = listOf("Algebra"))
        assertEquals("browse/paper-1?tag=algebra", single)
        assertFalse(single.contains("tags="))
        assertFalse(single.contains("tagMode="))

        // Existing single-tag param still works and is folded/escaped.
        val legacy = browseRoute("paper-1", tag = "  Algebra  ")
        assertEquals("browse/paper-1?tag=algebra", legacy)
    }

    @Test
    fun drillParametersAreCarried() {
        val route = testRoute("p1", drillCount = 10, drillMinutes = 5)
        assertEquals("10", route.substringAfter("drillCount=").substringBefore("&"))
        assertEquals("5", route.substringAfter("drillMinutes=").substringBefore("&"))
    }

    @Test
    fun thePerRunDurationRidesTheRoute() {
        // The duration picker's choice travels with the route: 0 must stay 0
        // (an intentional untimed run), not collapse into the paper default.
        // The bounded-Test parameters follow `minutes`, so read up to the
        // next separator rather than to the end of the route.
        assertEquals(
            "30",
            testRoute("p1", minutes = 30).substringAfter("minutes=").substringBefore("&")
        )
        assertEquals(
            "0",
            testRoute("p1", minutes = 0).substringAfter("minutes=").substringBefore("&")
        )
        // No picker (mistakes practice, drill): the sentinel, not 0.
        assertEquals(
            "-1",
            testRoute("p1").substringAfter("minutes=").substringBefore("&")
        )
    }

    // --- scoped study routes (§9.5) ---

    @Test
    fun aWholePaperStudyRouteIsUnchanged() {
        // No query at all: the old route must stay byte-for-byte.
        assertEquals("study/paper-1", studyRoute("paper-1"))
        assertEquals("study/paper-1?leechesOnly=true", studyRoute("paper-1", leechesOnly = true))
    }

    @Test
    fun studyCarriesCategories() {
        val route = studyRoute("p1", listOf("c1", "c2"))
        assertEquals("study/p1?categories=c1,c2", route)
        // Each id is double-encoded, so a comma inside an id survives
        // Navigation's own decode without posing as the separator (D12).
        assertEquals(
            listOf("c1", "c2"),
            decodeCategoryList(Uri.decode(route.substringAfter("categories=")))
        )
    }

    @Test
    fun studyCarriesLeeches() {
        val route = studyRoute("p1", leechesOnly = true)
        assertEquals("study/p1?leechesOnly=true", route)
        assertFalse(route.contains("categories="))
        // Both, in the declared order.
        assertEquals(
            "study/p1?categories=c1&leechesOnly=true",
            studyRoute("p1", listOf("c1"), leechesOnly = true)
        )
    }

    @Test
    fun aScopedStudyRouteEncodesThePaperSegment() {
        val route = studyRoute(slashy, listOf("c1"))
        assertEquals("study/a%2Fb%3Fc%23d?categories=c1", route)
        // The scope must not reshape the paper segment into a query parameter.
        assertEquals(1, route.removePrefix("study/").substringBefore("?").count { it == '/' } + 1)
    }
}
