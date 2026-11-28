# JARVIS Android 0.2.0

An Android personal-assistant prototype for the Samsung Galaxy A35 and Android 16.

## Included in this build
- Tap-to-speak voice input with English and Bangla language selection (speech recognition availability/accuracy depends on the installed Android speech provider).
- Spoken responses through Android Text-to-Speech.
- Saved-contact lookup for calls and WhatsApp message preparation.
- Confirmation dialog before opening a call or WhatsApp conversation. Android's dialer still requires you to tap Call; WhatsApp still requires you to tap Send.
- Brightness and media-volume controls, flashlight, Do Not Disturb mode (after special access is granted), and shortcuts to Android settings.
- Optional screen text capture through an explicitly user-enabled Accessibility service.
- Optional AI chat using the user's own OpenAI API key. The key is stored in the app's private preferences; API usage may incur charges. No API key is bundled in the APK.

## First-run setup
1. Install the APK on your Android phone.
2. Allow microphone access when prompted.
3. Allow Contacts when you first ask JARVIS to call or prepare a WhatsApp message.
4. For brightness control, use the brightness control once and grant JARVIS permission to modify system settings.
5. For silent mode, grant JARVIS Do Not Disturb access in Android's special access screen.
6. For screen awareness, open Accessibility settings from JARVIS and manually enable **JARVIS Screen Awareness**. This service can read visible UI text while enabled. Do not enable it if you do not want that access.
7. To use AI conversation, open **Set up AI conversation**, enter your own OpenAI API key, and save it. Keep the key private. Usage is billed by the API provider according to your account.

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
- Speech input is tap-to-speak; always-on wake word is not included.
- Phone calls and WhatsApp sending deliberately stop for user review and final confirmation inside Android's dialer / WhatsApp.
- Screen awareness is opt-in and limited to text exposed by Android's Accessibility framework; it is not a full screenshot/OCR or unrestricted control of every app.
- AI chat needs internet and a valid API key. The app calls the OpenAI API directly from the phone; for production use, a secure backend is preferable to storing API credentials on-device.
- Some settings and controls vary by Android version and Samsung One UI.
