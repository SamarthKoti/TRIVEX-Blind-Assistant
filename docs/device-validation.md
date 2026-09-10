# realme 13 Pro 5G validation — pending

No phone results have been recorded yet. Passing decoder tests or a desktop model smoke test is not a phone accuracy benchmark.

## Functional checks

- Deny camera permission; verify the explanation and Settings recovery.
- Start, pause and resume; verify camera privacy indicator and no speech after pausing.
- Background/lock the app; verify detection stops and resumes only when explicitly started.
- Remove or disable offline English voice; verify visible error and speech settings action.
- Enable airplane mode; verify all core functions with the bundled model and installed offline voice.
- Enable TalkBack and large text; navigate every control and check for clipped labels.
- Mute automatic alerts; Describe and Repeat should still respond to explicit requests.
- Repeat should describe fresh observations rather than replay an old obstacle.
- Interrupt the camera or overload processing; stale observations should disappear and analysis failure should be reported.

## Detection evaluation

Use separate supervised recordings with different lighting, walking motion, clutter, camera positions and supported COCO classes. Record missed objects, false alerts, time from observation to speech, duplicate announcements and user feedback. Include stairs/doors/transparent barriers as known coverage gaps, not successful detections.

Run sustained sessions and record analysis rate, battery use and thermal slowdown. Compare model variants on the actual phone before choosing a daily-use configuration.

No uncontrolled walking or road-crossing trials should depend solely on this prototype.
# Offline text reader (0.3.0)

- In airplane mode, open **Read text offline**, allow camera access, point at printed English text and tap **Capture and read**. Check displayed and spoken text against the original, including numbers.
- Test blank paper, low light, blur, glare and long paragraphs; confirm no-text failures and explicit truncation rather than invented content.
- Tap **Stop speaking** while capture/OCR is pending; there must be no delayed speech. Go Back, background the app, rotate and reopen during capture; previous readings must not speak later.
- Returning to object detection must leave it paused until Start is tapped. OCR does not provide live movement warnings.
- Verify the installed offline voice. Latin-only OCR does not claim support for Kannada script.



## TRIVEX 0.5.0 device acceptance (not yet executed)

- Realme 13 Pro 5G / 8 GB: cold start, offline model unpack, camera + Vosk sustained thermals/battery/frame age for 20 minutes, permissions denied and revoked, foreground/background/recreation.
- TalkBack focus/double tap, enlarged text, camera-only double-tap target, Settings/SOS reachability and large controls.
- English control phrases with local accents: camera, reading mode, settings, language, speeds, mute/unmute, contact digits. TTS must not trigger commands itself. Listening pauses during speech; Stop remains available by touch.
- Printed text samples in all five languages. Install each offline TTS voice; test missing voice and download-denied cases. Native-speaker review of the object vocabulary is outstanding. UI and some status messages remain English.
- Reading transitions: no stale result after Stop, repeat same page suppressed, new page read, timeouts, large-page limit, cancellation, return to detection without camera-use-case conflicts.
- Only with the owner's explicit real-test authorization: known consenting SOS recipient, call permission, SMS permission, default SIM, no SIM/no service, indoor GPS failure, approximate location, location disabled, cancellation, stale fix rejection, success vs failure SMS callbacks. Do not infer delivered from sent.
- This is object awareness, not route planning or obstacle-free path detection. COCO does not cover stairs/curbs/holes/glass. No running/road-crossing safety claim.
