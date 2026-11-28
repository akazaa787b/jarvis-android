JARVIS ANDROID STARTER — Samsung Galaxy A35 / Android 16
=======================================================

WHAT THIS IS
------------
This is the first starter project for JARVIS. It is NOT a finished assistant.
It currently includes:
- A simple Android app interface
- Tap-to-speak speech recognition (English and Bangla selection)
- Basic voice command parsing for brightness, volume and flashlight
- Quick control buttons
- A GitHub Actions cloud workflow that builds a debug APK

NOT IMPLEMENTED YET
-------------------
- WhatsApp message sending
- Phone calls and contact lookup
- Screen reading / Accessibility navigation
- Silent-mode direct switching
- Wake word / always-listening
- AI conversations, cloud sync and personal memory
These need separate implementation, permissions and device testing.

CLOUD BUILD (NO ANDROID STUDIO)
------------------------------
1. Sign in to GitHub or create a free account.
2. Create a NEW repository named: jarvis-android
   Keep it private if you prefer.
3. Extract this ZIP on your computer.
4. Open the new GitHub repository in your browser.
5. Choose "Add file" > "Upload files".
6. Upload the CONTENTS of this folder (not the ZIP itself).
   Make sure the .github/workflows/android.yml file is included.
7. Commit the upload to the main branch.
8. Open the repository's "Actions" tab.
9. Select "Build JARVIS Android APK" and press "Run workflow"
   (or wait for the automatic build after uploading).
10. When the run finishes successfully, open it and download the
    "JARVIS-Android-debug" artifact.
11. Extract the downloaded artifact ZIP. It contains app-debug.apk.
12. Transfer app-debug.apk to your Samsung Galaxy A35 and install it.
    Android may ask you to allow installation from that source.

IMPORTANT PERMISSIONS
---------------------
- The app asks for microphone permission when you first use voice input.
- To control screen brightness, tap "Allow brightness control", then
  enable "Allow modifying system settings" for JARVIS.
- Flashlight uses the Android camera/torch service.
- Speech recognition availability and Bangla accuracy depend on the
  speech service installed on your phone and may require internet.

SAFETY / LIMITATIONS
--------------------
This is a debug prototype, not a production release. Do not use it for
sensitive tasks. The debug APK is not Play Store-ready. It has no cloud
AI service, no background wake-word, and no automatic updates.
Android 16 and Samsung One UI can restrict some system controls.
The app deliberately opens sound settings instead of silently changing
ringer mode because Android may require special Do Not Disturb access.

PROJECT SETTINGS
----------------
Application ID: com.jarvis.assistant
Version: 0.1.0
Minimum Android: 8.0 (API 26)
Compile SDK: 36 (Android 16)
Target SDK: 35
