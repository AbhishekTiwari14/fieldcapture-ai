package com.conzo.fieldcapture.jobs

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JobRecordTest {
    @Test
    fun roundTripPreservesTypesAndUnevaluatedValues() {
        val time = "2026-11-27T01:02:03.000Z"
        val evidence = ImageEvidence("evidence/test.png", "test-hash", 100, 480, 640, ImageSource.MOCK, 1234)
        val record = JobRecord(
            JOB_SCHEMA_VERSION, "test-job", "Serialization fixture", time, time,
            listOf(
                CaptureRecord("plate", time, Observation.Nameplate(), evidence, CaptureQuality()),
                CaptureRecord("damage", time, Observation.Damage("Kitchen", "North wall"), evidence, CaptureQuality()),
                CaptureRecord("note", time, Observation.Note("Line one\n\"Line two\""), null, null),
            ),
            JobSync(3, 3),
        )
        val encoded = jobJson.encodeToString(record)
        val json = jobJson.parseToJsonElement(encoded).jsonObject
        val captures = json.getValue("captures").jsonArray.map { it.jsonObject }
        val observations = captures.map { it.getValue("observation").jsonObject }
        assertEquals("1.0", json.getValue("schema_version").jsonPrimitive.content)
        assertEquals(listOf("nameplate", "damage", "note"), observations.map { it.getValue("type").jsonPrimitive.content })
        assertEquals(JsonNull, observations[0].getValue("fields").jsonObject.getValue("serial_number"))
        assertEquals(JsonNull, observations[1].getValue("fields").jsonObject.getValue("rough_size"))
        assertEquals(JsonNull, captures[2].getValue("evidence"))
        assertEquals("NOT_ASSESSED", captures[0].getValue("quality").jsonObject.getValue("status").jsonPrimitive.content)
        assertEquals(record, jobJson.decodeFromString<JobRecord>(encoded))
    }

    @Test
    fun assessedFieldConfidenceMustBeInRange() {
        assertThrows(IllegalArgumentException::class.java) {
            ExtractedField("fixture", 1.1, "test", emptyList(), true)
        }
        val field = ExtractedField(null as String?, null, "test", emptyList(), true)
        assertEquals(field, jobJson.decodeFromString<ExtractedField<String>>(jobJson.encodeToString(field)))
    }
}
