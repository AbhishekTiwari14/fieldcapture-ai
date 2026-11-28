package com.conzo.fieldcapture.voice

import com.conzo.fieldcapture.jobs.JobCommand

internal class VoiceDialogue(private val nowNanos: () -> Long = System::nanoTime) {
    private sealed interface Pending {
        data object Room : Pending
        data object Dictation : Pending
        data class Surface(val room: String) : Pending
        data class Confirmation(val command: JobCommand, val replyPrompt: String) : Pending
        data class Retake(val command: JobCommand) : Pending
    }

    private companion object {
        val rooms = listOf("kitchen", "bedroom", "guest bedroom", "main bedroom", "upstairs bedroom",
            "bathroom", "living room", "dining room", "utility room", "laundry room", "hallway",
            "basement", "garage", "office", "attic", "closet", "pantry")
        // The bundled model has the words "sub" and "floor", but lacks the single token "subfloor".
        val surfaces = listOf("wall", "floor", "ceiling", "sub floor", "baseboard", "countertop", "door", "window",
            "cabinet", "drywall", "north wall", "south wall", "east wall", "west wall", "front wall", "back wall",
            "left wall", "right wall", "north east wall", "north west wall", "south east wall", "south west wall")
        const val REPLY_WINDOW_NANOS = 30_000_000_000L
        val pastTenseNameplate = Regex("captured (?:the )?name[ -]?plate")
        val nameplateRequests = setOf("capture nameplate", "capture name plate", "captured nameplate",
            "nameplate photo", "nameplate", "name plate")
        val damageRequests = setOf("capture damage", "damage photo", "damage")
        val noteRequests = setOf("note", "take a note")
        val damageWithLocation = rooms.flatMap { room -> surfaces.map { surface -> "capture damage $room $surface" } }.toSet()
        val commandPhrases = (nameplateRequests + damageRequests + noteRequests + damageWithLocation).toList()
        val negation = Regex("\\b(?:not|don't|never|cancel)\\b")
        val nameplateHint = Regex("\\b(?:captur(?:e|ed)|name[ -]?plate)\\b")
        val damageHint = Regex("\\b(?:captur(?:e|ed)|damage[ds]?)\\b")
        val noteHint = Regex("\\bnotes?\\b")
        const val DICTATION_PROMPT = "Say the observation now. Or say cancel."
    }

    private var pending: Pending? = null
    private var listeningSince: Long? = null
    private var unclearReplies = 0

    fun phrases(): List<String> = when (current()) {
        Pending.Room -> rooms
        is Pending.Surface -> surfaces
        null -> commandPhrases
        else -> emptyList()
    }

    fun onListening() {
        if (pending != null && listeningSince == null) listeningSince = nowNanos()
    }

    fun awaitRetake(command: JobCommand) = change(Pending.Retake(command))

    fun resolve(transcript: SpeechEvent.Transcript): ParsedCommand {
        val reply = clean(transcript.text)
        val context = current()
        if (context != null && reply == "cancel") {
            change(null)
            return ParsedCommand.Clarify("Cancelled.")
        }
        return when (context) {
            Pending.Room -> {
                val room = slot(transcript, rooms) ?: return ParsedCommand.Clarify("Room unclear. Say the room name or cancel.")
                askSurface(room)
            }
            is Pending.Surface -> {
                val surface = slot(transcript, surfaces)
                    ?: return ParsedCommand.Clarify("Surface unclear. Say just the surface or cancel.")
                val command = JobCommand.CaptureDamage(context.room, surface)
                confirm(command, "I heard ${context.room}, $surface.")
            }
            Pending.Dictation -> {
                if (reply in setOf("save", "save note", "repeat", "repeat note")) return ParsedCommand.Clarify(DICTATION_PROMPT)
                val note = (CommandParser.parse(transcript.text) as? ParsedCommand.Ready)?.command as? JobCommand.AddNote
                noteReadback(note?.text ?: transcript.text, transcript.text)
            }
            is Pending.Confirmation -> confirmReply(context, reply, transcript.text)
            is Pending.Retake -> {
                if (reply == "retake" || reply == "retry") {
                    change(null)
                    ParsedCommand.Ready(context.command)
                } else if (CommandParser.parse(transcript.text) != ParsedCommand.Unrecognized || pastTenseNameplate.matches(reply)) {
                    change(null)
                    newRequest(transcript.text)
                } else {
                    if (++unclearReplies < 2) ParsedCommand.Clarify("Say retake or cancel.")
                    else {
                        change(null)
                        ParsedCommand.Clarify("Retake cleared. Say a new command.")
                    }
                }
            }
            null -> newRequest(transcript.text, transcript.constrained)
        }
    }

    private fun newRequest(text: String, constrained: String? = null): ParsedCommand = when (val result = CommandParser.parse(text)) {
        is ParsedCommand.Ready -> when (val command = result.command) {
            is JobCommand.AddNote -> noteReadback(command.text, text)
            else -> result
        }
        is ParsedCommand.Clarify -> {
            val arguments = CommandParser.damageArguments(text)
            val room = arguments?.let { CommandParser.knownRoomAtStart(it, rooms) }
            if (arguments == null) beginDictation() else if (room != null) askSurface(room) else askRoom()
        }
        ParsedCommand.Unrecognized -> if (pastTenseNameplate.matches(clean(text))) {
            confirm(JobCommand.CaptureNameplate, "I heard nameplate.")
        } else proposeCommand(text, constrained)
    }

    private fun confirmReply(context: Pending.Confirmation, reply: String, raw: String): ParsedCommand {
        val note = context.command is JobCommand.AddNote
        val confirmation = when (context.command) {
            JobCommand.CaptureNameplate -> "confirm photo"
            is JobCommand.CaptureDamage -> "confirm damage"
            is JobCommand.AddNote -> "save note"
        }
        val shortConfirmation = if (note) "save" else "confirm"
        if (reply == confirmation || reply == shortConfirmation) {
            change(null)
            return ParsedCommand.Ready(context.command)
        }
        if (note && (reply == "repeat note" || reply == "repeat")) {
            return beginDictation()
        }
        if (CommandParser.parse(raw) != ParsedCommand.Unrecognized || pastTenseNameplate.matches(reply)) {
            change(null)
            return newRequest(raw)
        }
        if (++unclearReplies >= 2) {
            change(null)
            return ParsedCommand.Clarify("Draft cleared. Say a new command.")
        }
        return ParsedCommand.Clarify(context.replyPrompt)
    }

    private fun proposeCommand(text: String, constrained: String?): ParsedCommand {
        val open = clean(text)
        if (negation.containsMatchIn(open)) return ParsedCommand.Unrecognized
        val suggestion = constrained?.let(::clean) ?: return ParsedCommand.Unrecognized
        return when {
            suggestion in nameplateRequests && nameplateHint.containsMatchIn(open) ->
                confirm(JobCommand.CaptureNameplate, "I heard nameplate.")
            suggestion in damageRequests && damageHint.containsMatchIn(open) -> askRoom()
            suggestion in damageWithLocation && damageHint.containsMatchIn(open) -> {
                val command = (CommandParser.parse(suggestion) as? ParsedCommand.Ready)?.command as? JobCommand.CaptureDamage
                    ?: return ParsedCommand.Unrecognized
                confirm(command, "I heard ${command.room}, ${command.surface}.")
            }
            suggestion in noteRequests && noteHint.containsMatchIn(open) -> beginDictation()
            else -> ParsedCommand.Unrecognized
        }
    }

    private fun beginDictation(): ParsedCommand {
        change(Pending.Dictation)
        return ParsedCommand.Clarify(DICTATION_PROMPT)
    }

    private fun noteReadback(note: String, transcript: String): ParsedCommand =
        confirm(JobCommand.AddNote(note, transcript), "I heard. $note.")

    private fun askRoom(): ParsedCommand {
        change(Pending.Room)
        return ParsedCommand.Clarify("Say just the room name, for example, kitchen. Or say cancel.")
    }

    private fun askSurface(room: String): ParsedCommand {
        change(Pending.Surface(room))
        return ParsedCommand.Clarify("Room $room. Say just the surface, for example, north wall. Or say cancel.")
    }

    private fun confirm(command: JobCommand, readback: String): ParsedCommand {
        val replyPrompt = when (command) {
            JobCommand.CaptureNameplate -> "Say confirm photo or cancel."
            is JobCommand.CaptureDamage -> "Say confirm damage or cancel."
            is JobCommand.AddNote -> "Say save note, repeat note, or cancel."
        }
        change(Pending.Confirmation(command, replyPrompt))
        return ParsedCommand.Clarify("$readback $replyPrompt")
    }

    private fun slot(transcript: SpeechEvent.Transcript, vocabulary: List<String>): String? =
        clean(transcript.text).takeIf { it in vocabulary }
            ?: transcript.constrained?.let(::clean)?.takeIf { it in vocabulary }

    private fun clean(text: String) = text.trim().trimEnd('.', '!', '?').lowercase()

    private fun current(): Pending? {
        val since = listeningSince
        if (since != null && nowNanos() - since >= REPLY_WINDOW_NANOS) change(null)
        return pending
    }

    private fun change(value: Pending?) {
        pending = value
        listeningSince = null
        unclearReplies = 0
    }
}
