# JARVIS Android 0.5.0

An Android personal-assistant prototype for the Samsung Galaxy A35 and Android 16.

## Included in this build
- Tap-to-speak voice input with English and Bangla language selection (speech recognition availability/accuracy depends on the installed Android speech provider).
- Spoken responses through Android Text-to-Speech.
- Saved-contact lookup for calls and WhatsApp message preparation.
- Direct phone calls after an explicit in-app confirmation and Android Phone permission.
- Optional on-device “Hey JARVIS” wake-word detection using OpenWakeWord. It uses a foreground microphone service and a persistent notification; wake-word detection is local.
- Brightness and media-volume controls, flashlight, Do Not Disturb mode (after special access is granted), and shortcuts to Android settings.
- Optional screen text capture through an explicitly user-enabled Accessibility service.
- Optional AI chat using the user's own OpenAI API key. The key is stored in the app's private preferences; API usage may incur charges. No API key is bundled in the APK.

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
