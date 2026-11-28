package com.conzo.fieldcapture.voice

import com.conzo.fieldcapture.jobs.JobCommand

internal sealed interface ParsedCommand {
    data class Ready(val command: JobCommand) : ParsedCommand
    data class Clarify(val prompt: String) : ParsedCommand
    data object Unrecognized : ParsedCommand
}

internal object CommandParser {
    private val nameplate = Regex("capture[\\s,;:]+(?:the\\s+)?name[\\s-]*plate", RegexOption.IGNORE_CASE)
    private val damage = Regex("^(?:capture[\\s,;:]+(?:the\\s+)?damage[ds]?|damage\\s+photo)\\b", RegexOption.IGNORE_CASE)
    private val note = Regex("^(?:(?:take|make|add)\\s+a\\s+)?note\\b\\s*[:;,]?\\s*", RegexOption.IGNORE_CASE)
    private val punctuationBoundary = Regex("[,;:]")
    private val spokenBoundary = Regex("\\s+(?:on|surface)\\s+", RegexOption.IGNORE_CASE)
    private val trailingPlease = Regex("[\\s,]+please$", RegexOption.IGNORE_CASE)
    private val leadingPlease = Regex("^please[\\s,]+", RegexOption.IGNORE_CASE)
    private val leadingFiller = Regex("^(?:(?:in|on|at|to)(?:\\s+the)?|the)(?:\\s+|$)", RegexOption.IGNORE_CASE)
    private val roomLabel = Regex("^room(?:\\s+|$)", RegexOption.IGNORE_CASE)
    private val surfaceLabel = Regex("^surface(?:\\s+|$)", RegexOption.IGNORE_CASE)
    private val placeholder = Regex("(?:the|a|an|my)", RegexOption.IGNORE_CASE)
    private val ambiguous = Regex("\\b(?:or|and|then|not|instead of|capture)\\b|/", RegexOption.IGNORE_CASE)
    private val roomSuffix = Regex(
        "\\b(?:rooms?|kitchen|bathroom|bedroom|basement|attic|hall|hallway|closet|garage|office|lobby|foyer|laundry|pantry)\$",
        RegexOption.IGNORE_CASE,
    )
    private val surfaceSuffix = Regex(
        "\\b(?:(?:north[ -]?east|north[ -]?west|south[ -]?east|south[ -]?west|north|south|east|west|left|right|front|back|rear)\\s+)?" +
            "(?:dry[ -]?wall|walls?(?:\\s+panels?)?|ceilings?|floors?|sub[ -]?floors?|base[ -]?boards?|" +
            "cabinets?|counter[ -]?tops?|doors?|windows?(?:\\s+sills?)?|trim|roof)\$",
        RegexOption.IGNORE_CASE,
    )

    fun parse(transcript: String): ParsedCommand {
        val text = transcript.trim().replaceFirst(leadingPlease, "")
        val captureText = text.trimEnd('.', '!', '?').replaceFirst(trailingPlease, "").trimEnd()
        if (nameplate.matches(captureText.trimEnd(',', ';', ':'))) return ParsedCommand.Ready(JobCommand.CaptureNameplate)
        damage.find(captureText)?.let { return parseDamage(captureText.substring(it.range.last + 1)) }
        note.find(text)?.let { prefix ->
            val content = text.substring(prefix.range.last + 1).trim()
            if (content.any(Char::isLetterOrDigit)) return ParsedCommand.Ready(JobCommand.AddNote(content))
            return ParsedCommand.Clarify("Say note, followed by your observation.")
        }
        return ParsedCommand.Unrecognized
    }

    fun damageArguments(transcript: String): String? {
        val text = transcript.trim().replaceFirst(leadingPlease, "")
        return damage.find(text)?.let { text.substring(it.range.last + 1) }
    }

    fun knownRoomAtStart(arguments: String, rooms: List<String>): String? {
        val location = arguments.trim().trimStart(',', ';', ':', ' ').replaceFirst(leadingFiller, "")
            .replaceFirst(roomLabel, "").lowercase()
        if (Regex("\\b(?:and|or|instead of)\\b").containsMatchIn(location)) return null
        return rooms.sortedByDescending(String::length).firstOrNull {
            location == it || location.startsWith("$it ") || location.startsWith("$it,")
        }
    }

    private fun parseDamage(arguments: String): ParsedCommand {
        // A colon or comma directly after the command is usually a dictated pause.
        val body = arguments.trim().trimStart(',', ';', ':', ' ').trimEnd('.', '!', '?').trim()
        val punctuated = punctuationBoundary.split(body)
        val explicit = if (punctuated.size > 1) punctuated else spokenBoundary.split(body)
        when (explicit.size) {
            2 -> return location(explicit[0], explicit[1])
            1 -> Unit
            else -> return askForLocation()
        }
        if (body.isBlank()) return askForLocation()
        val surface = surfaceSuffix.find(body) ?: return if (roomSuffix.containsMatchIn(body)) {
            ParsedCommand.Clarify("Please repeat with the surface.")
        } else {
            askForLocation()
        }
        val room = body.substring(0, surface.range.first).trimEnd()
        if (surfaceSuffix.containsMatchIn(room)) return askForLocation()
        if (room.isNotBlank() && !roomSuffix.containsMatchIn(room)) {
            if (room.replaceFirst(leadingFiller, "").isBlank() || placeholder.matches(room)) {
                return location("", surface.value)
            }
            return ParsedCommand.Clarify("Please repeat with the room, then say on, then the surface.")
        }
        return location(room, surface.value)
    }

    private fun location(roomText: String, surfaceText: String): ParsedCommand {
        val room = roomText.trim().replaceFirst(leadingFiller, "").replaceFirst(roomLabel, "").trim()
        val surface = surfaceText.trim().replaceFirst(leadingFiller, "").replaceFirst(surfaceLabel, "").trim()
        val missingRoom = room.isBlank() || placeholder.matches(room)
        val missingSurface = surface.isBlank() || placeholder.matches(surface)
        if (missingRoom && missingSurface) return askForLocation()
        if (missingRoom) return ParsedCommand.Clarify("Please repeat with the room name.")
        if (missingSurface) return ParsedCommand.Clarify("Please repeat with the surface.")
        if (ambiguous.containsMatchIn(room) || ambiguous.containsMatchIn(surface)) return askForLocation()
        return ParsedCommand.Ready(JobCommand.CaptureDamage(room, surface))
    }

    private fun askForLocation() = ParsedCommand.Clarify("Please repeat with one room and one surface.")
}
