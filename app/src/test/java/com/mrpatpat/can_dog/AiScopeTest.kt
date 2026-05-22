package com.mrpatpat.can_dog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiScopeTest {
    @Test
    fun parsesValidAiScopeResult() {
        val result = parseAiScopeSuggestion(
            """
            Explanation text.
            CAN_DOG_SCOPE_RESULT_V1
            can_id=621
            match_bytes=02 02 -- -- -- -- -- --
            value_offset=2
            value_length=2
            signed=false
            endian=big
            scale=0.25
            add=0
            confidence=0.72
            label=probable_rpm
            END_CAN_DOG_SCOPE_RESULT_V1
            """.trimIndent(),
        )

        val suggestion = result.suggestion
        assertNotNull(suggestion)
        requireNotNull(suggestion)
        assertNull(result.error)
        assertEquals("621", suggestion.canIdText)
        assertEquals(listOf("02", "02", "", "", "", "", "", ""), suggestion.matchBytes)
        assertEquals("2", suggestion.valueOffsetText)
        assertEquals("2", suggestion.valueLengthText)
        assertEquals(false, suggestion.signed)
        assertEquals(false, suggestion.littleEndian)
        assertEquals("0.25", suggestion.scaleText)
        assertEquals("0", suggestion.addText)
        assertEquals("probable_rpm", suggestion.label)
    }

    @Test
    fun rejectsMalformedAiScopeResult() {
        val result = parseAiScopeSuggestion(
            """
            CAN_DOG_SCOPE_RESULT_V1
            can_id=621
            match_bytes=02 02 --
            value_offset=7
            value_length=2
            signed=false
            endian=big
            scale=1
            add=0
            END_CAN_DOG_SCOPE_RESULT_V1
            """.trimIndent(),
        )

        assertNull(result.suggestion)
        assertNotNull(result.error)
    }

    @Test
    fun parsesSpaceSeparatedAiScopeResult() {
        val result = parseAiScopeSuggestion(
            "CAN_DOG_SCOPE_RESULT_V1 can_id=621 match_bytes=02 02 -- -- -- -- -- -- value_offset=2 value_length=2 signed=false endian=big scale=0.25 add=0 confidence=0.72 label=probable_rpm END_CAN_DOG_SCOPE_RESULT_V1",
        )

        val suggestion = result.suggestion
        assertNotNull(suggestion)
        requireNotNull(suggestion)
        assertEquals("621", suggestion.canIdText)
        assertEquals(listOf("02", "02", "", "", "", "", "", ""), suggestion.matchBytes)
        assertEquals("2", suggestion.valueOffsetText)
        assertEquals("2", suggestion.valueLengthText)
    }

    @Test
    fun promptContainsResultFormatAndContext() {
        val prompt = buildAiScopePrompt(
            userIdea = "I suspect RPM while pressing the pedal.",
            listFilterText = "621",
            selectedBitrateLabel = "500 kbit/s",
            currentScope = AiScopeSettings(
                canIdText = "621",
                matchBytes = listOf("02", "02", "", "", "", "", "", ""),
                valueOffsetText = "2",
                valueLengthText = "2",
                signed = false,
                littleEndian = false,
                scaleText = "1",
                addText = "0",
            ),
            aggregateFrames = emptyList(),
            frames = emptyList(),
        )

        assertTrue(prompt.contains("CAN_DOG_SCOPE_RESULT_V1"))
        assertTrue(prompt.contains("END_CAN_DOG_SCOPE_RESULT_V1"))
        assertTrue(prompt.contains("Do not omit the END_CAN_DOG_SCOPE_RESULT_V1 line"))
        assertTrue(prompt.contains("Answer in exactly two separate messages"))
        assertTrue(prompt.contains("Message 1: only the machine-readable result block"))
        assertTrue(prompt.contains("spaces between fields are acceptable"))
        assertTrue(prompt.contains("Message 2: the human-readable explanation"))
        assertTrue(prompt.contains("I suspect RPM"))
        assertTrue(prompt.contains("scope_match_bytes=02 02 -- -- -- -- -- --"))
    }
}
