package com.mcqapp

import com.mcqapp.data.anki.payloadFromField
import com.mcqapp.data.anki.payloadOf
import com.mcqapp.data.anki.toField
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The hidden `mcqapp` field is JSON, not the CSV string the other tag readers
 * parse, so its entries are not trimmed by them: a hand-edited or older-build
 * payload carrying "Biology " handed every consumer of `payload.tags` an
 * untrimmed tag. `payloadFromField` trims and drops blanks, so a parsed payload
 * holds the same clean labels a stored CSV yields.
 *
 * Pure JVM (kotlinx.serialization only), so this runs on the ARM64 host.
 */
class AnkiPayloadTagsTest {

    @Test
    fun aPayloadTagEntryIsTrimmedAndBlanksAreDropped() {
        // The shape `payloadFromField` requires: `options` and `correct` must
        // be arrays for the field to be read as one of our payloads at all.
        val field = """
            {"options":[],"correct":[],"tags":["Biology ", "", "   ", "Botany"]}
        """.trimIndent()

        val payload = payloadFromField(field)

        assertEquals(listOf("Biology", "Botany"), payload!!.tags)
    }

    @Test
    fun aWrittenPayloadReadsBackClean() {
        // The writer keeps what the question carries (trailing space and all);
        // it is the reader that normalises, so only one side had to move.
        val question = Question(
            id = "q1",
            categoryId = "c1",
            elements = listOf(ContentElement.TextElement("Q?")),
            options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
            correctOptionIds = setOf("a"),
            tags = listOf("Biology ")
        )
        val written = payloadOf(question)
        assertEquals(listOf("Biology "), written.tags)
        assertEquals(listOf("Biology"), payloadFromField(written.toField())!!.tags)
    }
}
