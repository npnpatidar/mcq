package com.mcqapp

import com.mcqapp.data.local.TagPaperCount
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.ui.tags.TagActionRoutes
import com.mcqapp.ui.tags.TagPaperScope
import com.mcqapp.ui.tags.canStartTest
import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM guards for the three Tags row actions. The route builders take an
 * injected encoder, so the exact URL a row emits is observable here without
 * Robolectric or SQLite — these run on the ARM64 host as well as CI.
 */
class TagActionRouteTest {

    private val scope = TagPaperScope("paper-1", TagNormalizer.fold("  CAFÉ & Co  "))

    @Test
    fun everyRowActionCarriesTheChosenPaperAndTheFoldedTag() {
        assertEquals("café & co", scope.foldedTag)
        assertEquals(
            "study/paper-1?tag=caf%C3%A9%20%26%20co",
            TagActionRoutes.study(scope)
        )
        assertEquals(
            "test?paperId=paper-1&categories=&mistakes=false&drillCount=0" +
                "&drillMinutes=0&minutes=-1&type=TAG&count=20&exclusion=&breadth=" +
                "&variant=caf%C3%A9%20%26%20co",
            TagActionRoutes.test(scope)
        )
        // Browse's tag is escaped once, exactly as the study/test routes are: the
    // framework decodes a query argument once, so one decode lands the folded
    // identity.
        assertEquals(
            "browse/paper-1?tag=caf%C3%A9%20%26%20co",
            TagActionRoutes.browse(scope)
        )
    }

    @Test
    fun everyRouteDecodesBackToTheExactPaperAndTag() {
        val routes = listOf(
            TagActionRoutes.study(scope),
            TagActionRoutes.test(scope),
            TagActionRoutes.browse(scope)
        )
        routes.forEach { route ->
            val paper = route.substringAfter("paperId=").substringBefore("&")
                .takeIf { route.contains("paperId=") }
                ?: route.substringAfter('/').substringBefore('?')
            assertEquals("paper-1", paper)
        }
        assertEquals(
            "café & co",
            URLDecoder.decode(
                TagActionRoutes.study(scope).substringAfter("tag="), "UTF-8"
            )
        )
        assertEquals(
            "café & co",
            URLDecoder.decode(
                TagActionRoutes.test(scope).substringAfter("variant="), "UTF-8"
            )
        )
        // Browse decodes once, like study/test: one decode yields the identity.
        assertEquals(
            "café & co",
            URLDecoder.decode(
                TagActionRoutes.browse(scope).substringAfter("tag="), "UTF-8"
            )
        )
    }

    @Test
    fun aHostilePaperIdCannotSmuggleAnotherParameter() {
        val hostile = TagPaperScope("x&paperId=other&tag=wrong", "algebra")
        val study = TagActionRoutes.study(hostile)
        val test = TagActionRoutes.test(hostile)
        val browse = TagActionRoutes.browse(hostile)
        listOf(study, test, browse).forEach { route ->
            assertTrue(route, "x%26paperId%3Dother%26tag%3Dwrong" in route)
            assertFalse(route, "&paperId=other" in route)
            assertFalse(route, "&tag=wrong" in route)
        }
        assertEquals(1, test.substringAfter("?").split("&").count { it.startsWith("paperId=") })
        assertEquals(1, study.substringAfter("?").split("&").count { it.startsWith("tag=") })
        assertEquals(1, browse.substringAfter("?").split("&").count { it.startsWith("tag=") })
        assertEquals(1, test.substringAfter("?").split("&").count { it.startsWith("variant=") })
        assertEquals("study/x%26paperId%3Dother%26tag%3Dwrong?tag=algebra", study)
        assertEquals("browse/x%26paperId%3Dother%26tag%3Dwrong?tag=algebra", browse)
    }

    @Test
    fun theTestRouteUsesAStartableTagSelectorNotALegacyLink() {
        val test = TagActionRoutes.test(scope)
        assertTrue(test, "type=TAG" in test)
        assertEquals("20", test.substringAfter("&count=").substringBefore("&"))
        assertEquals("TAG", test.substringAfter("&type=").substringBefore("&"))
        assertEquals("false", test.substringAfter("&mistakes=").substringBefore("&"))
    }

    @Test
    fun aFlashcardOnlyPaperCannotStartATestButCanStillBeStudiedOrBrowsed() {
        val flashcardsOnly = TagPaperCount("flash-paper", "Flashcards", 4, 0)
        val mixed = TagPaperCount("mixed-paper", "Mixed", 4, 1)
        assertFalse(flashcardsOnly.canStartTest)
        assertTrue(mixed.canStartTest)
        // Disabling the button keeps the other two row actions intact.
        val stillScoped = TagPaperScope(flashcardsOnly.paperId, scope.foldedTag)
        assertTrue(TagActionRoutes.study(stillScoped).startsWith("study/flash-paper?"))
        assertTrue(TagActionRoutes.browse(stillScoped).startsWith("browse/flash-paper?"))
    }
}
