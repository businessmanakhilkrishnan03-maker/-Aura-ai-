# AURA — personal AI assistant for Android

Kotlin + Jetpack Compose, Room, WorkManager, OkHttp. minSdk 29 (Android 10), target/compile SDK 35.

## STATUS — read this first
This source was written in an environment with no Android SDK and no access to Google/Gradle repositories,
so it has **never been compiled, installed or run**. Expect to fix a few compile errors on first build.
No feature is verified (voice, wake word, tools, API connectivity, install).

## Build the APK

### Option A — GitHub Actions (no local setup)
1. Create a new GitHub repository and push this folder.
2. Open the repo's **Actions** tab, run **Build AURA APK** (it also runs on every push).
3. Download the `AURA-debug-apk` artifact, unzip it to get `app-debug.apk`.

### Option B — Android Studio
1. Install Android Studio (current stable). Open this folder as a project and let Gradle sync.
2. **Build > Build APK(s)**. Output: `app/build/outputs/apk/debug/app-debug.apk`.

### Option C — command line
Install JDK 17 and the Android SDK (platform 35, build-tools), set `ANDROID_HOME`, then:
`./gradlew assembleDebug`

## Install on your phone
1. Copy `app-debug.apk` to the phone (USB, Drive, etc.).
2. Open it; allow "Install unknown apps" for the app you opened it from when asked.
3. Launch AURA, go to **Settings**, paste your Anthropic API key, tap **Test connection**.

## What is implemented (all untested)
- Chat UI, animated orb, waveform, task dashboard, settings/permissions screen, dark navy/blue/violet theme
- AI agent loop with tool use (up to 8 steps), conversation history in Room
- Tools: tasks (create/list/complete), reminders (WorkManager), alarm and timer (clock app), open app,
  web search and navigation (hand off to browser/maps), calendar event form, SMS draft, read notifications, remember preference
- Confirmation dialog before: drafting a message, reading notifications, saving a memory
- Speech-to-text (system SpeechRecognizer), text-to-speech, optional continuous voice conversation
- Optional wake-word foreground service with persistent notification (experimental, see below)
- API key in EncryptedSharedPreferences; delete-history button; list/forget memories

## Limits
- Alarm, calendar, SMS, maps and search only hand off to other apps; the user completes them there.
- Wake word: Android offers no always-on hotword API to normal apps. This uses repeated system speech recognition in a visible
  foreground service; it is battery-hungry, may be throttled, and when heard it posts a notification to tap (Android blocks
  background launches of the app).
- The API key is entered by the user and stored on the device. For a shared/public app, put a backend proxy in front of the API instead.
- Model name defaults to `claude-sonnet-5-5`; change it in Settings.
