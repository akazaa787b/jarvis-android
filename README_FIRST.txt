# JARVIS Android 0.6.0

An Android personal-assistant prototype for the Samsung Galaxy A35 and Android 16.

## Included in this build
- Tap-to-speak voice input with English and Bangla language selection (speech recognition availability/accuracy depends on the installed Android speech provider).
- Spoken responses through Android Text-to-Speech.
- Saved-contact lookup for calls and WhatsApp message preparation.
- Direct phone calls after an explicit in-app confirmation and Android Phone permission.
- Optional on-device “Hey JARVIS” wake-word detection using OpenWakeWord. It uses a foreground microphone service and a persistent notification; wake-word detection is local.
- Brightness and media-volume controls, flashlight, Do Not Disturb mode (after special access is granted), and shortcuts to Android settings.
- Optional screen text capture through an explicitly user-enabled Accessibility service.
- AI chat with a locally saved recent conversation history (clearable by the user), using the user's own OpenAI API key. Recent messages are sent as context to the API; API usage may incur charges. No API key is bundled in the APK.
- Personal task planner with locally saved task checklists and editable personal notes.
- Local notes and scheduled reminder notifications; pending reminders are restored after device reboot. Notification permission is required for visible alerts.
- Installed-app launcher and voice command support such as “open YouTube” where that app is installed.
- On-device OCR for selected gallery images using ML Kit Latin text recognition; Bengali OCR is not included in this build.
- Local activity history for voice command outcomes and AI chat requests.

## First-run setup
1. Install the APK on your Android phone.
2. Allow microphone access when prompted.
3. Allow Contacts when you first ask JARVIS to call or prepare a WhatsApp message. Allow Phone permission when you confirm a call.
4. To enable hands-free wake detection, tap **Start Hey JARVIS listening** while JARVIS is open. Keep the ongoing notification visible; tap Stop in the notification or the app to disable the microphone service.
5. For brightness control, use the brightness control once and grant JARVIS permission to modify system settings.
6. For silent mode, grant JARVIS Do Not Disturb access in Android's special access screen.
7. For screen awareness, open Accessibility settings from JARVIS and manually enable **JARVIS Screen Awareness**. This service can read visible UI text while enabled. Do not enable it if you do not want that access.
8. To use AI conversation, open **Set up AI conversation**, enter your own OpenAI API key, and save it. Keep the key private. Usage is billed by the API provider according to your account.

## Example commands
- "Call Alex"
- "WhatsApp Alex message I'll be there soon"
- "Increase brightness"
- "Decrease volume"
- "Flashlight on"
- "Silent mode"
- "Normal mode"
- "Open settings"
- "Read screen"

## Important limits
- This is a debug prototype. It is not a Play Store release and has not been physically tested on every device.
- Wake-word detection is an opt-in foreground service, not guaranteed always-on: Android/Samsung battery controls, microphone privacy settings, and OS policy can stop it. The current wake phrase model is English-only. When JARVIS is in the foreground, detection starts speech recognition; if Android blocks the background handoff, tap the JARVIS notification and then Speak.
- Calls are initiated only after the in-app confirmation and Android Phone permission. WhatsApp messages are prepared only; review and tap Send in WhatsApp.
- Screen awareness is opt-in and limited to text exposed by Android's Accessibility framework; it is not a full screenshot/OCR or unrestricted control of every app.
- AI chat needs internet and a valid API key. The app calls the OpenAI API directly from the phone; for production use, a secure backend is preferable to storing API credentials on-device.
- Some settings and controls vary by Android version and Samsung One UI.


## Wake-word model attribution and license
The Android wake-word runtime uses Re-MENTIA's openWakeWord Android library (Apache-2.0). The “Hey Jarvis” ONNX classifier and its OpenWakeWord embedding/mel-spectrogram assets are from the OpenWakeWord v0.5.1 release and are licensed CC BY-NC-SA 4.0. They are fetched from the pinned upstream release during the build; this model is for personal, non-commercial use only. See https://github.com/dscripka/openWakeWord and https://github.com/Re-MENTIA/openwakeword-android-kt for source and notices.


## Camera intelligence (0.4.0)
- CameraX live preview starts only after the user opens the camera panel and grants CAMERA permission. A visible LIVE CAMERA ACTIVE label and Stop camera control are shown while preview is active.
- With an API key already saved, capturing a photo automatically starts visual research and web search. If no key is saved, the photo remains on the phone until the user configures the key and taps Research this photo.
- Image research requires internet access and the user's own API key. Image input, model tokens, and web search may incur API charges. Do not photograph private, sensitive, or other people's information without permission.
- Live camera mode is a manual preview and capture mode, not continuous AI video understanding. Stop camera closes the preview.

## Task planner and personal notes (0.5.0)
- Describe a goal and JARVIS creates a practical 3–8 step checklist using the configured AI API.
- Tasks and step completion are saved locally on the phone and remain after the app is closed.
- Optional personal memory notes are stored locally and sent to the AI only when you request a new plan. Do not store passwords, payment details, or highly sensitive information.
- This feature plans and tracks work; it does not claim to perform external actions. App automation is a later stage. Calls, messages, purchases, deletion, sharing, and other sensitive actions must continue to require explicit approval.
- Existing voice, camera, call, WhatsApp, device controls, wake-word, and screen-awareness features remain in the app.


## New Android workspace features (0.6.0)
- Conversation history: the most recent 12 chat messages are stored in app-private local preferences and reused as context in subsequent AI chats. Use **Clear conversation memory** to erase this history. Chat messages are sent to the configured AI API when you ask a question.
- Notes: create and delete notes stored locally on the phone.
- Reminders: schedule a notification after a chosen number of minutes; pending reminders are re-scheduled after reboot. Android notification permission and device battery policies can affect delivery. These are local notifications, not cloud/calendar sync.
- App launcher: browse and open installed apps; voice commands can use “open [app name]”. This opens the app only; it does not automate every action inside it.
- OCR: choose a screenshot/photo and extract Latin-script text on-device. The included model does not provide Bengali OCR.
- Activity history: view recent voice command outcomes and AI request summaries, and clear the history.
- Speech recognition requests prefer offline recognition where the installed Android speech provider supports it. This preference is not a guarantee of offline speech recognition.

## Still planned / limitations
- Full app automation across third-party apps is not implemented. Accessibility-based actions need a dedicated, user-controlled action system and careful per-action confirmation.
- Full offline AI chat is not implemented. The current general AI chat and task planner require internet and the user's API key. Offline command handling for built-in phone controls remains available.
- Wake-word background reliability still needs testing on the Galaxy A35, especially under Samsung battery optimization. The current wake-word model is English-only.
- Bengali OCR is not included. Bengali voice recognition depends on the speech provider installed on the phone.
- This is still a debug build and needs real-device testing before relying on reminders, camera, voice, or app launching.


## Security and third-party notices (0.7.0 baseline)
- The OpenAI API key is now encrypted using AES-256-GCM with a non-exportable Android Keystore key. Existing 0.6.x plaintext app-private API-key storage is migrated once on first launch; the legacy preference is removed after successful encryption.
- Clearing the API key removes both the encrypted value and any legacy preference.
- Third-party software and model licences are inventoried in THIRD_PARTY_NOTICES.md. In particular, the existing Hey-Jarvis ONNX model is CC BY-NC-SA 4.0 (non-commercial); the runtime library is Apache-2.0. Do not treat the model as commercially cleared.
- Candidate offline runtimes (Sherpa-ONNX and llama.cpp) are documented but not yet included in the APK; model licences and device performance must be evaluated separately before adding weights.


## Bengali OCR (0.8.0)
- The OCR panel offers English/Latin recognition with ML Kit and Bengali + English recognition with Tesseract4Android.
- Bengali and English Tesseract fast models are downloaded from a pinned official tessdata_fast commit on first use, then checked against GitHub's published Git blob SHA-1 and exact byte length before installation.
- OCR runs locally. The selected image is not uploaded by this OCR feature. The first Bengali OCR run requires internet to download about 5 MB of language data; later runs work offline.
- Tesseract4Android is Apache-2.0; its bundled native dependencies retain their own notices. Bengali/English traineddata is Apache-2.0. See THIRD_PARTY_NOTICES.md.


## Daily briefing (0.9.0)
- The home screen includes a local daily briefing with upcoming reminders, open task progress, and recent notes.
- Briefing data is read from app-private local storage only; it is not uploaded to the AI service.
- Refresh the briefing after changing tasks, reminders, or notes.


## JARVIS 1.2.0 test-candidate scope
See RELEASE_ROADMAP.md for the staged 0.7–1.2 checklist and explicit deferred items. This build is not production-certified. In particular, fully offline general AI, fully offline bilingual speech recognition, unrestricted cross-app automation, and live video AI are not included. Offline commands, local OCR, wake-word detection, reminders, task planning, app launching, camera capture/research, and confirmation controls are included as described above.
