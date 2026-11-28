# FieldCapture demo recording plan

**Target runtime** 4 minutes 40 seconds. Record one fresh walkthrough with the exact code revision and APK being submitted. This is a recording plan. No demo video has been captured for submission.

## Set up before recording

- Choose a permitted appliance label and a real visible surface condition. Confirm **Live camera → Inspection tools → Evaluation capture → Off**. Rehearse close focus, a retake, all three voice commands, mock reconnect and an offline-to-online upload. Have USB ADB and the localhost backend ready. Use a billing-disabled Gemini project and approve the specific demo media. Check quota before recording.
- Test the recording source for readable labels, technician speech and the app’s audible replies. Use a microphone-enabled system recorder or capture both phone screen and audio with another permitted device. Keep credentials, unrelated identifiers and people out of the recording.
- Match the Phase 8 layout when recording. Use **Live camera** and **Review** to switch views, and open **Inspection tools** only for setup and reconnect. [Handset layout checks](PROGRESS.md#phase-8--focused-handset-ux-29-november-2026-ist)
- Switch off Wi-Fi and mobile data and remove the backend reverse route. Capture a brief view of both settings and the terminal output from `adb reverse --list` and `adb shell dumpsys connectivity`. The room can still be rehearsed while offline.

## One walkthrough

| Time | Action | Suggested narration |
| --- | --- | --- |
| 0:00–0:30 | Show the ready job and the mock registration/device status. Start the live rear-camera preview through DAT and start voice. | “This is FieldCapture on Android. Meta’s MockDeviceKit feeds the phone’s camera through DAT. The network radios and backend tunnel are off.” |
| 0:30–1:20 | Aim poorly at the label or move during the first spoken **capture nameplate**. Record the actual retake prompt and unchanged Review count. Steady and center the label, then say **retake** when listening resumes. Show the new saved image. | “It caught the first attempt before adding it to the job. I’ll steady the camera, frame the whole label and ask for a retake.” |
| 1:20–2:10 | At the real surface, say **capture damage** with the actual room and surface. Use the spoken clarification if prompted. Say **note** followed by a real observation, then **save note** after hearing the readback. | “I can save the location and confirm a note without touching the phone. The app acknowledges after the record is saved locally.” |
| 2:10–2:50 | Show the pending count in **Review**, then return to **Live camera**. Open **Inspection tools → Camera setup → MockDeviceKit** and power off, then on. Show capture unavailable, then a fresh view. Use **Retry camera** if automatic recovery exhausts its attempts. | “That was the simulated wearable link. Capture is blocked until the app has a fresh frame. The job stayed on the phone.” |
| 2:50–3:35 | Restore the radios and backend tunnel. Show the actual transition from pending to synchronized and separate extraction state. If the wait extends beyond the segment, trim only elapsed waiting and label the elapsed time. | “The backend acknowledges storage first. Extraction has its own state, so a failed inference can be retried separately.” |
| 3:35–4:40 | In **Review**, tap a photo thumbnail to open the original, then expand **Extracted fields**. Show actual values, confidence, any unavailable field, and a real draft line if triggered. Tap **Export JSON** and show the matching ID and provenance. | “I can review the original alongside the extracted fields. This estimate item is a draft. The quantity is still unknown.” |

Rerecord if the failure and recovery, all three saved observations, or the upload transition are missing. Leave real recognition or service limitations visible where they affect the result. Check the final runtime is below 5:00. Save the recording privately, review it for consent and data exposure, then add the approved viewing link and matching revision to the handoff checklist.
