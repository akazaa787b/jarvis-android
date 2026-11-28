# JARVIS Android release roadmap — 1.2 test candidate

This roadmap is scoped to the Android app. Windows and Android–Windows integration are intentionally excluded.

## 0.7 — Stability and security foundation
- [x] Encrypt API credentials with Android Keystore AES-GCM and migrate the old app-private key on first launch.
- [x] Preserve confirmation before calls and WhatsApp launch.
- [x] Keep activity history and clear controls.
- [x] Add third-party licence inventory and model licence warnings.
- [x] Add Dependabot for Gradle and GitHub Actions updates.

## 0.8 — Bengali and local vision
- [x] Add Bengali + English OCR using Tesseract4Android.
- [x] Download official tessdata_fast files from a pinned upstream commit.
- [x] Verify exact file size and GitHub Git-blob SHA-1 before installing model data.
- [x] Keep OCR local; selected images are not uploaded by the OCR feature.

## 0.9 — Personal assistant workspace
- [x] Local notes, reminders, reboot restoration, task planner, personal notes, and task progress.
- [x] Local daily briefing for reminders, open tasks, and recent notes.
- [x] Installed-app launcher and basic voice app-launch command.

## 1.0 — Visual intelligence
- [x] CameraX live preview with visible active indicator and manual stop.
- [x] Capture photo and optionally start online visual research with web search when the user's API key is configured.
- [x] Gallery OCR for Latin and Bengali scripts.
- [ ] Full real-time video understanding and automated screenshot interpretation are not included.

## 1.1 — Offline capability
- [x] Offline device commands, local notes/reminders, wake-word inference, and local OCR.
- [x] Request offline Android speech recognition when the installed recognition provider supports it.
- [ ] A bundled offline general-purpose LLM is not included. The official llama.cpp Android path requires an NDK/native build and a separately licensed model; no model was bundled without device validation and a verified model licence.
- [ ] Fully offline English/Bengali speech-to-text is not included yet. Sherpa-ONNX is Apache-2.0 and is a strong candidate, but the actual recognition models need separate licence review, size/performance testing, and Galaxy A35 validation.

## 1.2 — Advanced JARVIS test candidate
- [x] Persistent conversation history and personal task context.
- [x] Task/activity history, reminder recovery, app launching, device commands, and explicit action confirmations.
- [x] Secure API-key storage and privacy-conscious OCR.
- [x] Documented known limitations and a manual device test plan.
- [ ] Unrestricted cross-app automation is intentionally not included. Accessibility remains opt-in and read-only; sending, calling, purchases, deletion, and sharing must not happen without explicit approval.

## Important release status

1.2 is a **feature-complete test candidate**, not a production-certified assistant. Compile success does not validate camera, microphone, Samsung background execution, reminder delivery, OCR quality, or API compatibility on a physical Galaxy A35. Those require your device test. A 1.2.1 patch should follow only if those tests find defects.
