package com.conzo.fieldcapture.voice

import com.conzo.fieldcapture.jobs.JobCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {
    @Test fun nameplateAcceptsSpellingAndPunctuationVariants() {
        listOf("capture nameplate", " Capture, NAME PLATE! ", "capture\nname-plate").forEach { text ->
            assertEquals(ParsedCommand.Ready(JobCommand.CaptureNameplate), CommandParser.parse(text))
        }
    }

    @Test fun damageSeparatesCommonSurfaceWithoutPunctuation() {
        assertEquals(
            ParsedCommand.Ready(JobCommand.CaptureDamage("upstairs bedroom", "north wall")),
            CommandParser.parse("capture damage upstairs bedroom\n north wall"),
        )
    }

    @Test fun damageUsesExplicitLocationBoundaries() {
        assertEquals(
            ParsedCommand.Ready(JobCommand.CaptureDamage("Kitchen", "behind the sink")),
            CommandParser.parse("CAPTURE DAMAGE, Kitchen, behind the sink."),
        )
        assertEquals(
            ParsedCommand.Ready(JobCommand.CaptureDamage("kitchen", "north wall")),
            CommandParser.parse("capture damage in the kitchen on the north wall"),
        )
    }

    @Test fun noteRetainsTranscriptContent() {
        val content = "Subfloor soft by the cabinet; reading 12.5.\nRecheck tomorrow."
        assertEquals(ParsedCommand.Ready(JobCommand.AddNote(content)), CommandParser.parse("NOTE: $content  "))
        assertEquals(
            ParsedCommand.Ready(JobCommand.AddNote("subfloor soft by the cabinet")),
            CommandParser.parse("note subfloor soft by the cabinet"),
        )
    }

    @Test fun asksForRoomSurfaceOrClarificationWithoutGuessing() {
        assertEquals(
            ParsedCommand.Clarify("Please repeat with the room name."), CommandParser.parse("capture damage north wall"),
        )
        assertEquals(
            ParsedCommand.Clarify("Please repeat with the surface."), CommandParser.parse("capture damage kitchen,"),
        )
        listOf(
            "capture damage", "capture damage kitchen", "capture damage kitchen or bathroom wall",
            "capture damage kitchen north wall ceiling", "capture damage kitchen, north wall, floor",
            "capture damage the north wall", "capture damage room north wall", "capture damage water stained wall", "note:",
        ).forEach { assertTrue(it, CommandParser.parse(it) is ParsedCommand.Clarify) }
    }

    // These are the phrases the technician said. The prior APK did not retain the ASR output.
    @Test fun reportedOfflinePhrasesParseWhenTranscribedAsSpoken() {
        listOf("kitchen" to "north wall", "kitchen" to "wall", "bedroom" to "ceiling", "kitchen" to "floor")
            .forEach { (room, surface) ->
                assertEquals(ParsedCommand.Ready(JobCommand.CaptureDamage(room, surface)),
                    CommandParser.parse("capture damage $room $surface"))
            }
        assertTrue(CommandParser.parse("capture damage") is ParsedCommand.Clarify)
        assertEquals(ParsedCommand.Ready(JobCommand.AddNote("subfloor soft by the cabinet")),
            CommandParser.parse("note subfloor soft by the cabinet"))
    }

    @Test fun acceptsNarrowNaturalVariationsAndCompoundArguments() {
        assertEquals(ParsedCommand.Ready(JobCommand.CaptureDamage("upstairs bedroom", "north east wall panel")),
            CommandParser.parse("Please capture the damage in the upstairs bedroom, on the north east wall panel."))
        assertEquals(ParsedCommand.Ready(JobCommand.CaptureDamage("kitchen", "floor")),
            CommandParser.parse("capture damaged kitchen floor please"))
        assertEquals(ParsedCommand.Ready(JobCommand.CaptureDamage("guest suite", "crown moulding")),
            CommandParser.parse("capture damage room guest suite surface crown moulding"))
        assertEquals(ParsedCommand.Ready(JobCommand.AddNote("sub floor, softened near the east cabinet. Please inspect.")),
            CommandParser.parse("take a note: sub floor, softened near the east cabinet. Please inspect."))
    }

    @Test fun rejectsUnrelatedSpeechNegationAndFeedback() {
        listOf("capture nameplate and damage", "this is a note", "image saved", "observation saved",
            "no subfloor soft by the cabinet", "not subfloor soft by the cabinet", "capture the image kitchen wall",
            "kitchen north wall", "do not capture damage kitchen wall", "do we need to capture nameplate")
            .forEach { assertEquals(it, ParsedCommand.Unrecognized, CommandParser.parse(it)) }
        assertTrue(CommandParser.parse("capture damage kitchen, not the north wall") is ParsedCommand.Clarify)
    }
}
