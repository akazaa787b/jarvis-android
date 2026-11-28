# JARVIS third-party software and model notices

This inventory records upstream sources reviewed for the JARVIS Android project. Each dependency/model has its own licence; a repository licence does not automatically cover separately published model weights.

## Included software

| Component | Upstream | Licence | Use / notes |
|---|---|---|---|
| openWakeWord Android Kotlin runtime | https://github.com/Re-MENTIA/openwakeword-android-kt | Apache-2.0 (upstream repository metadata and project notice) | Android wake-word runtime |
| openWakeWord framework / feature assets | https://github.com/dscripka/openWakeWord | Apache-2.0 for framework source | Framework source is distinct from pretrained model licences |
| Hey-Jarvis ONNX model and associated embedding/mel assets | https://github.com/dscripka/openWakeWord/releases/tag/v0.5.1 | CC BY-NC-SA 4.0 (as identified by upstream model release) | Non-commercial use only; do not use for commercial distribution without separate permission |
| Sherpa-ONNX | https://github.com/k2-fsa/sherpa-onnx | Apache-2.0 | Evaluated as a candidate; not yet linked into this app |
| llama.cpp | https://github.com/ggml-org/llama.cpp | MIT | Evaluated as a candidate runtime; not yet linked into this app. Any downloaded LLM model has a separate licence |
| Tesseract tessdata_best | https://github.com/tesseract-ocr/tessdata_best | Apache-2.0 | Bengali traineddata candidate; model data must retain upstream notices |
| ML Kit Text Recognition | https://developers.google.com/ml-kit/vision/text-recognition/v2/android | Google terms / proprietary SDK | Latin OCR dependency already used; not an open-source Apache/MIT component |
| CameraX / AndroidX / Compose | https://developer.android.com/jetpack/androidx | Apache-2.0 (AndroidX libraries) | Android UI, camera and lifecycle components |
| OkHttp | https://github.com/square/okhttp | Apache-2.0 | HTTP client |

## Integration policy

- Only pin reviewed versions; do not download arbitrary binaries or APKs from third-party repositories.
- Keep upstream licence and attribution notices with redistributed components.
- Check model licences independently from runtime licences before bundling model weights.
- The Hey-Jarvis wake-word model currently bundled by the build is non-commercial CC BY-NC-SA 4.0. This restriction applies even though the Android runtime library is Apache-2.0.
- Sherpa-ONNX and llama.cpp are candidates only; no unreviewed native libraries or model weights are bundled in this release.
- This inventory is an engineering review, not legal advice. Re-check licences and notices before public/commercial distribution.

| Tesseract4Android | https://github.com/adaptech-cz/Tesseract4Android | Apache-2.0 | Android JNI binding; Tesseract 5.5.1, Leptonica 1.85.0, libjpeg, libpng have separate notices; see upstream dependency list |
| Tesseract Bengali and English fast models | https://github.com/tesseract-ocr/tessdata_fast | Apache-2.0 | Downloaded on first Bengali OCR use from a pinned upstream commit; Git blob SHA-1 and exact file size are verified before use |
