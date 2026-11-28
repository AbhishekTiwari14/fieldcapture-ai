package com.conzo.fieldcapture.jobs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ExtractionResultTest {
    private val note = CaptureRecord("note-1", "2026-11-28T10:00:00Z",
        Observation.Note("Subfloor soft.", originalTranscript = "note sub floor soft"), null, null)

    @Test fun appliesServerFieldsWithoutOverwritingTheNoteOrOutbox() {
        val payload = """
          {"capture_id":"note-1","processing":"NEEDS_REVIEW","extraction":{
            "fields":{"observation":{"value":"Subfloor soft.","confidence":1.0,"source":"reported",
            "evidence":[{"capture_id":"note-1"}],"requires_review":false}},
            "draft_line_items":[],"provider":"test_double","model":"fixture",
            "prompt_version":"fixture","catalog_version":"fixture","usage":{}}}
        """.trimIndent()
        val result = jobJson.decodeFromString<ExtractionResult>(payload)
        val saved = result.applyTo(note)
        val observation = saved.observation as Observation.Note
        assertEquals("note sub floor soft", observation.originalTranscript)
        assertEquals("Subfloor soft.", observation.fields.observation?.value)
        assertEquals(SyncStatus.PENDING, saved.sync)
        assertEquals(saved, jobJson.decodeFromString<CaptureRecord>(jobJson.encodeToString(saved)))
        assertThrows(IllegalArgumentException::class.java) {
            result.applyTo(note.copy(observation = Observation.Note("Other note.")))
        }
    }

    @Test fun failureKeepsTheOriginalAndMatchingDraftCodesMergeWithoutQuantity() {
        assertEquals(note.observation, ExtractionResult(note.id, ProcessingStatus.FAILED, error = "provider_timeout").applyTo(note).observation)
        val first = DraftLineItem("one", "FC-WALL-STAIN", null, "sq_ft", "Verify", listOf("a"), true)
        val second = first.copy(id = "two", captureIds = listOf("b"))
        val merged = combineDraftItems(listOf(first, second)).single()
        assertNull(merged.quantity)
        assertEquals(listOf("a", "b"), merged.captureIds)
    }
}
