# GPT Wake 1.9 — experimental Android prototype

Android 12+, on-device speech recognition, ChatGPT selected as default digital assistant, and Shizuku (v11+ service, preferably current release). The user verified `adb shell input keyevent 219` opens ChatGPT on their OxygenOS phone; direct voiceinteraction commands and earlier activity/overlay attempts did not work.

## Setup
1. Install Shizuku from its official store or GitHub release and start it with wireless debugging.
2. Install GPT Wake and tap Authorize Shizuku. Approve the request in Shizuku.
3. Confirm Authorized (UID 2000 for ADB mode). Select ChatGPT as Android's default assistant.
4. Test assistant launch, then start listening and speak the configured phrase after minimizing GPT Wake.

No Accessibility Service or overlay permission. The Shizuku UserService exposes only the fixed assistant key command, no arbitrary command input. Shizuku authorization is explicit and revocable. The app does not store audio/transcripts. The recognition provider is separate. Shizuku normally needs restarting after reboot in non-root mode.

## Behavior
Repeated on-device recognition sessions, microphone release and 750 ms delay before key dispatch, bounded UserService bind/command timeouts, 30-second voice grace period on successful dispatch, error backoff and notification fallback on errors or locked/off screen. Exit code zero verifies command completion, not actual assistant UI. Locked screen is not bypassed. Fallback opens the regular ChatGPT app on tap. Microphone contention handling is heuristic. No automatic boot start.

## Build
JDK 17, Android SDK 35/build tools 35.0.0, Gradle 8.9. Run `gradle assembleDebug` or download GPTWake-debug artifact from GitHub Actions. Shizuku API/provider 13.1.5, AIDL enabled. Debug APK is for testing; different signing keys may require uninstall/reinstall.

## Device acceptance checklist
Verify install with Play Protect enabled, Shizuku stopped/denied/granted/revoked, manual assistant test, background wake phrase, repeated wakes, microphone contention, locked/off screen fallback, Shizuku disconnection, stop during pending launch, and battery usage. v1.5 core wake-to-assistant path confirmed by user on 2026-11-30. v1.6 device validation pending.

## v1.6
Android recognition remains the default. Optional experimental Vosk English grammar-based continuous recognition uses the bundled English model and falls back to Android recognition on initialization/runtime errors. This is restricted-vocabulary ASR, not a DSP hotword detector; arbitrary names may be outside its vocabulary. No measured battery improvement yet. Battery saver is opt-in: pauses on screen-off, polls every five seconds, uses longer Android recognition restart intervals. Wake detection gaps are expected. Adjustable voice cooldown (10–180 seconds), status UI, Shizuku reconnect monitoring and polling without requiring a service restart. Shizuku must be restarted manually after reboot or termination; authorization cannot be granted silently. No change to fixed assistant key invocation. Settings apply on Start listening. Model and libraries increase APK size.

## v1.7
Two mutually exclusive APK variants (same application ID): Lite uses the device-validated Android recognition path with no Vosk native library or model; Offline (arm64-v8a) includes the English model, uses full-vocabulary recognition rather than a forced wake grammar, and retains Android fallback. Unknown words still cannot be guaranteed. Battery saver uses longer restart gaps; separate optional screen-off pause is off by default. Screen-off/locked assistant requests still produce a notification, never bypass the lock screen. Session statistics report approximate recognition-ready time, wakes, key dispatches, errors and device-wide net charge-counter discharge when available; this is not app-attributed energy. Compare similar unplugged sessions with different settings. Shizuku recovery requires the manager to be running and authorized; start/re-authorize manually after reboot if necessary. CI runs lint for both variants and checks packaged model/native assets. Native assistant key service unchanged. Device acceptance and battery benchmark pending.

## v1.8
Optional alternative spellings for custom wake names, Android recognition locale (for example en-IN), and final-result-only matching. Offline model remains English and does not learn new words. After the configured voice cooldown, defer capture while Android reports active unsilenced recordings, bounded to five additional minutes; other-app recording visibility is restricted and this is best effort, not proof of ChatGPT session state. Lite excludes model dependency as well as native libraries. Copyable session statistics and automated phrase matcher tests for both variants. Hardware DSP hotword recognition, unattended Shizuku startup after reboot and secure-lock assistant launch remain platform constraints. Device measurements and acceptance testing required. No new permissions.

## v1.9 — silent mode
Wake-event notifications default to off, including when updating from earlier versions. Start listening only requires microphone permission, not POST_NOTIFICATIONS. Test detections and errors are reflected in the app status and local diagnostics. A user may explicitly enable failure-only fallback notifications in the app; permission is requested only when opting in, and denial does not affect recognition. Turning fallback off cancels its existing notice. Android's required microphone foreground-service notification remains, on the existing low-importance channel with a Stop action; its content is static to avoid frequent updates. Existing Android notification/channel preferences are respected. On Android 13+ a user may deny notification permission or disable app notifications to hide the notice from the drawer; Active apps and microphone privacy indicators are not suppressed. Android 12 users can control channels in system settings subject to OS behavior. No stealth service, lock-screen bypass or new permissions. See https://developer.android.com/develop/ui/compose/notifications/notification-permission.

Acceptance: fresh install deny notifications, grant microphone, start listening and trigger in background; verify no event notifications including test and locked-screen cases, system indicators remain, Stop works in app; enable fallback and grant/deny permission, verify failed launch notice only when enabled and allowed; disable fallback and confirm cancellation; revoke permission during session and verify listening continues. Repeat both variants. CI is not physical-device validation.
