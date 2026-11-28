package com.conzo.fieldcapture.voice

import com.conzo.fieldcapture.jobs.JobCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceDialogueTest {
    @Test fun retakeReusesLocationOnceAndExpiresOrCancels() {
        var now = 0L
        val voice = VoiceDialogue { now }
        val damage = JobCommand.CaptureDamage("kitchen", "north wall")
        assertEquals(ParsedCommand.Unrecognized, voice.hear("retake"))
        voice.awaitRetake(damage)
        assertFalse(voice.hear("do not retake", "retake") is ParsedCommand.Ready)
        assertEquals(ParsedCommand.Ready(damage), voice.hear("retake"))
        assertEquals(ParsedCommand.Unrecognized, voice.hear("retake"))
        voice.awaitRetake(damage)
        voice.onListening()
        now += 31_000_000_000
        assertEquals(ParsedCommand.Unrecognized, voice.hear("retake"))
        voice.awaitRetake(damage)
        voice.hear("cancel")
        assertEquals(ParsedCommand.Unrecognized, voice.hear("retry"))
    }

    @Test fun observedPastTenseNameplateRequiresASeparateConfirmation() {
        val voice = VoiceDialogue()
        assertEquals(ParsedCommand.Unrecognized, voice.hear("a german name plate"))
        assertEquals(ParsedCommand.Unrecognized, voice.hear("abdul nameplate"))
        assertTrue(voice.hear("captured nameplate") is ParsedCommand.Clarify)
        assertFalse(voice.hear("confirm damage") is ParsedCommand.Ready)
        assertEquals(ParsedCommand.Ready(JobCommand.CaptureNameplate), voice.hear("confirm photo"))
        assertEquals(ParsedCommand.Unrecognized, voice.hear("confirm photo"))
    }

    @Test fun observedDamageFailuresOnlyOpenDialogueWhenTheIntentWasHeard() {
        val voice = VoiceDialogue()
        listOf("jeb jeb image pigeon northward", "jeb jeb damaged goods you not on").forEach { final ->
            assertEquals(ParsedCommand.Unrecognized, voice.hear(final, "capture damage kitchen north wall"))
        }
        val result = voice.hear("capture damage kitchen not one")
        assertTrue(result is ParsedCommand.Clarify && result.prompt.contains("kitchen"))
        assertTrue("north wall" in voice.phrases())
        assertFalse(voice.hear("what time is it", "[unk] north wall") is ParsedCommand.Ready)
        assertFalse(voice.hear("northward", "north wall") is ParsedCommand.Ready)
        assertTrue(voice.phrases().isEmpty())
        assertFalse(voice.hear("can firm", "confirm damage") is ParsedCommand.Ready)
        assertEquals(ParsedCommand.Ready(JobCommand.CaptureDamage("kitchen", "north wall")), voice.hear("confirm damage"))
        assertEquals(ParsedCommand.Unrecognized, voice.hear("confirm damage"))
    }

    @Test fun locationRepairRequiresBothSlotsAndAnUnrestrictedConfirmation() {
        val voice = VoiceDialogue()
        assertFalse(voice.hear("damage photo") is ParsedCommand.Ready)
        assertTrue("guest bedroom" in voice.phrases())
        assertFalse(voice.hear("guest bed room", "guest bedroom") is ParsedCommand.Ready)
        assertFalse(voice.hear("north wall") is ParsedCommand.Ready)
        assertEquals(ParsedCommand.Ready(JobCommand.CaptureDamage("guest bedroom", "north wall")), voice.hear("confirm damage"))
    }

    @Test fun confirmedNoteKeepsVerbatimVoskTextAndCanBeReplacedBeforeSave() {
        val voice = VoiceDialogue()
        val actual = "note sub flowed solved by the cabinet"
        val draft = voice.hear(actual)
        assertTrue(draft is ParsedCommand.Clarify && draft.prompt.contains("sub flowed solved by the cabinet"))
        assertTrue(voice.phrases().isEmpty())
        assertFalse(voice.hear("repeat note") is ParsedCommand.Ready)
        assertFalse(voice.hear("save note") is ParsedCommand.Ready)
        val repeated = "note the cabinet floor feels soft"
        assertFalse(voice.hear(repeated) is ParsedCommand.Ready)
        assertEquals(ParsedCommand.Ready(JobCommand.AddNote("the cabinet floor feels soft", repeated)), voice.hear("save note"))
        assertFalse(voice.hear(actual) is ParsedCommand.Ready)
        assertEquals(ParsedCommand.Ready(JobCommand.AddNote("sub flowed solved by the cabinet", actual)), voice.hear("save note"))
    }

    @Test fun commandGrammarOnlyProposesCaptureWithAnOpenTranscriptAnchor() {
        val voice = VoiceDialogue()
        assertTrue("capture damage kitchen north wall" in voice.phrases())
        assertEquals(ParsedCommand.Unrecognized, voice.hear("how far is it", "capture nameplate"))
        assertEquals(ParsedCommand.Unrecognized, voice.hear("do not capture the image", "capture nameplate"))
        assertEquals(ParsedCommand.Unrecognized, voice.hear("captured", "[unk] capture nameplate"))
        assertTrue(voice.hear("captured", "capture nameplate") is ParsedCommand.Clarify)
        assertTrue(voice.phrases().isEmpty())
        assertEquals(ParsedCommand.Ready(JobCommand.CaptureNameplate), voice.hear("confirm"))
    }

    @Test fun noteDraftDoesNotTrapTheNextCommandAndRepeatStartsUnrestrictedDictation() {
        val voice = VoiceDialogue()
        assertFalse(voice.hear("note floor") is ParsedCommand.Ready)
        assertEquals(ParsedCommand.Ready(JobCommand.CaptureNameplate), voice.hear("capture nameplate"))
        assertFalse(voice.hear("note floor") is ParsedCommand.Ready)
        assertFalse(voice.hear("repeat") is ParsedCommand.Ready)
        assertTrue(voice.phrases().isEmpty())
        val observation = "the floor below the cabinet is soft"
        assertFalse(voice.hear(observation) is ParsedCommand.Ready)
        assertEquals(ParsedCommand.Ready(JobCommand.AddNote(observation, observation)), voice.hear("save"))
        assertFalse(voice.hear("note floor") is ParsedCommand.Ready)
        val first = voice.hear("flora soft by the cabinet") as ParsedCommand.Clarify
        assertFalse(first.prompt.contains("I heard"))
        assertEquals(ParsedCommand.Clarify("Draft cleared. Say a new command."), voice.hear("captured"))
        assertEquals(ParsedCommand.Unrecognized, voice.hear("save"))
    }

    @Test fun cancelledAndExpiredConfirmationsCannotCreateRecords() {
        var now = 0L
        val voice = VoiceDialogue { now }
        voice.hear("capture damage kitchen")
        voice.hear("north wall")
        voice.hear("cancel")
        assertEquals(ParsedCommand.Unrecognized, voice.hear("confirm damage"))
        voice.hear("note cabinets need a closer look")
        voice.onListening()
        now += 31_000_000_000L
        assertEquals(ParsedCommand.Unrecognized, voice.hear("save note"))
    }

    private fun VoiceDialogue.hear(text: String, constrained: String? = null) =
        resolve(SpeechEvent.Transcript(text, isFinal = true, constrained = constrained))
}
