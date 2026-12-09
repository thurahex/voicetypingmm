# VoiceTypeMM

An Android input method for offline Burmese dictation, powered by [Myanmar ASR](https://huggingface.co/freococo/myanmar_asr).

## Install and use

1. Open the [VoiceTypeMM v0.8.0 GitHub release](https://github.com/thurahex/voicetypingmm/releases/tag/v0.8.0). Under **Assets**, download the ARM64 APK and install it on a 64-bit ARM phone running Android 8 or later.
2. Open **Local Voice Keyboard** and allow microphone access. The Burmese speech model is bundled in the APK.
3. Tap **Enable keyboard in Android settings**, then use **Choose keyboard** to select it.
4. In a text field, tap **Speak**. The preview updates as phrases are recognized. 
5. Tap **Stop recording** to edit the draft, then **Insert text**. Use the Android navigation buttons or **⋯ → Hide composer** and **⋯ → Choose keyboard** to close or switch keyboards.

Drag **↗** at the top-right of the live preview to resize it. Drag sideways for width or upward for more height. Open **⋯ → Settings → Appearance** to resize a sample with its **↘** handle, reset the preview size, or pick a theme. Width is saved relative to the available screen width, and height is limited to leave room above the keyboard.

In draft mode, tap the transcript to place the cursor or touch and hold to select text. Use **Edit by voice** to dictate at the cursor or replace the selection. **⌫** deletes at the cursor or removes the selection, and **Undo** restores the previous edit. Outside the draft, **⌫** edits the active field at the app's cursor or selection.

Enable **Type directly into the active field** to insert each recognized phrase at the current cursor as it appears. In a messaging app, the transcript goes into the draft and you send it yourself.

Myanmar ASR Lite uses a 31.35 MB mixed-precision ONNX graph based on freococo’s model. The Conformer matrices use INT8 where supported by the conversion, with preprocessing and the CTC projection retained in floating point. Android uses one CPU inference thread and no GPU provider. The engine is released after eight seconds idle.

The decoder joins Burmese syllables into continuous text and leaves spaces between recognized phrases. The app keeps recorded audio and the pending transcript in memory and discards the pending text when you leave the field. Dictation is disabled in password fields.

Recordings are capped at 60 seconds. The preview is generated at pauses or after up to five seconds of continuous audio, plus the time the device takes to run recognition. 

## Build on Windows

Install an Android SDK platform API 35 or newer, Android build tools 36 or newer, a JDK, and Python 3. Set `ANDROID_HOME` and `JAVA_HOME` if your SDK and JDK are outside the standard Android Studio locations.

Run `powershell -ExecutionPolicy Bypass -File .\build.ps1` from the project directory. The script downloads and verifies the ONNX Runtime AAR on the first build, then builds, aligns, signs, and verifies the APK. The APK is written to `dist`. Use `-Abi x86_64` for an x86-64 emulator or `-Abi universal` for both architectures.

The Myanmar ASR and ONNX Runtime notices are bundled in the app and available from setup.

