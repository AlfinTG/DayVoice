# Dayvoice

A private, voice-first Android diary. You speak about your day. Dayvoice writes it
down, improves the writing when you ask, and keeps your original words.

No ads. No account. No tracking. Entries stay on your phone.

---

## What is in this project

- **Kotlin + Jetpack Compose**, Material 3, light and dark themes.
- **Clean architecture** in one module, split by layer and feature:
  `domain` (models, provider interfaces, rules), `data` (Room, DataStore,
  speech, AI, export, reminders), `ui` (screens and view models), `di`.
- **Room + SQLCipher**: the database file is encrypted. The passphrase is random,
  generated once, and wrapped with a key held by the Android Keystore.
- **Voice first**: the app opens on a large microphone button. Typing is optional.
- **AI is optional and pluggable**: any OpenAI-compatible chat endpoint works.
  Endpoint, model and key are entered in Settings. Nothing is hard-coded.
- **Original transcription is never replaced**. It is stored with every entry and
  can be shown next to the saved text.
- **Local fallback**: when AI is off or fails, a small on-device formatter fixes
  spacing, punctuation, capitalisation and repeated words.
- **Backup and export**: TXT, PDF, JSON, and a zip backup with recordings.

## Requirements

- Android 8.0 (API 26) or newer.
- Android Studio Ladybug or newer (Gradle 8.11.1, AGP 8.7.3, Kotlin 2.0.21, JDK 17).
- A device with a speech recognition service (Google app or an on-device
  recogniser). Most phones have one.

## Build

```bash
./gradlew :app:assembleDebug          # debug APK
./gradlew :app:testDebugUnitTest      # unit tests
./gradlew :app:assembleRelease        # unsigned release APK
```

A signed release APK is included at `dist/dayvoice-1.0.0.apk`.

The release key is at `signing/dayvoice-release.jks` (alias `dayvoice`, store and
key password `dayvoice`). Keep this file: Android needs the same key for every
future update of the installed app. Change the password before you publish
anything.

## Install on your phone

1. Copy `dist/dayvoice-1.0.0.apk` to the phone (USB, or send it to yourself).
2. Open the file on the phone.
3. Allow "Install unknown apps" for the app you used to open the file, if asked.
4. Install, then open Dayvoice.
5. Allow the microphone when Dayvoice asks.

If you install over an older copy with a different signing key, Android refuses.
Uninstall the old copy first. That deletes its data, so export a backup first.

## First run

1. Tap the big microphone.
2. Speak. Tap the stop square when you are done.
3. Dayvoice shows the transcription. With AI off, it is only formatted locally.
4. Choose a writing mode, then Save. The original transcription is kept.

To use the AI assistant: Settings → AI writing assistant. Add an `https://`
OpenAI-compatible endpoint, a model name and your API key. Dayvoice asks for
consent before it sends the first entry's text. You can turn consent off again.

## Privacy facts (as implemented)

- The diary database is encrypted with SQLCipher; the key is wrapped by the
  Android Keystore and never leaves the device.
- Android cloud backup and device transfer are disabled for this app.
- No advertising, analytics or crash-reporting SDK is included.
- The only network permission is `INTERNET`, used only when you enable and
  consent to the AI service. Speech recognition is done by your phone's speech
  service; Dayvoice never receives the audio.
- The APK also shows `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`,
  `ACCESS_NETWORK_STATE` and `USE_FINGERPRINT`. These come from WorkManager
  (for the optional daily reminder) and the AndroidX biometric library. They
  are not used for tracking.
- App lock uses the device's own biometric or screen-lock authentication. There is
  no separate Dayvoice PIN.
- Exported files and backups are **not encrypted**. The app warns you before each
  export.

## Known limits in this release

- There is no on-device AI model. Without a configured endpoint, only the local
  formatter runs.
- Voice recording while dictating uses the same microphone as speech recognition.
  Many phones cannot share it. When this fails, the app says so and keeps the text.
  The setting is off by default.
- Speech recognition is one session at a time, not endless dictation. Very long
  entries may need two takes.
- Search matches text with simple `LIKE` queries, not ranked full-text search.
- Restoring a backup adds entries to the journal; it does not merge by identity.
- No AI chat over your past entries yet. The provider interface is ready for it.
- Unit tests cover the formatter, prompts, backup format, tags and grouping.
  The app was built and unit-tested in this environment; it was **not** run on a
  physical phone or emulator here, so the voice flow, biometric lock and reminder
  notifications still need a real-device check.

## Where to extend

- `domain/voice/SpeechProvider.kt` – swap or add a speech recogniser.
- `domain/ai/AiWritingProvider.kt` – swap or add a writing provider.
- `data/export/ExportManager.kt` – backup format versioning.
- `domain/model/WritingMode.kt` and `domain/ai/PromptBuilder.kt` – writing modes
  and prompt rules (covered by tests).

The app name and package are `Dayvoice` / `com.dayvoice`. Change
`applicationId` in `app/build.gradle.kts`, the `namespace`, the package folders
and `strings.xml` to rename it.
