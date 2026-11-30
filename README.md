# GPT Wake — experimental Android prototype

Requires Android 12+, installed on-device speech recognition and ChatGPT. Default phrase: Hey Jarvis. No network permission or API key in this app. Android's recognition provider is separate. Uses repeated speech recognition sessions, not a dedicated low-power hotword engine; battery use and detection gaps are expected. Android can block background activity starts; tap the detection notification in that case. Voice-mode launch is not guaranteed: the app tries a package-scoped voice command and falls back to opening ChatGPT. v1.1: persistent listening, optional display-over-other-apps permission for background launch eligibility, notification fallback, 30-second microphone grace period after launch, 5-second test cooldown, retry backoff and local diagnostic events (no audio or transcripts). Grant overlay access explicitly in the app settings. Launch requests may still be blocked by Android or OxygenOS; lock-screen bypass and boot restart are not implemented. Android 17 v1.0 foreground and background detection were reported working; v1.1 device testing is pending.

## Build
Install JDK 17, Android SDK platform 35/build tools 35.0.0 and Gradle 8.9. Set ANDROID_HOME and run `gradle assembleDebug`. Output: `app/build/outputs/apk/debug/app-debug.apk`. Alternatively upload this directory to a GitHub repository and run the included Build Android APK workflow, then download its artifact. Debug APK is for testing, not production distribution.

## Manual test checklist
Grant microphone and notifications, test a phrase, verify nonmatching speech does not trigger, test stop, deny permissions, test with ChatGPT absent, test screen off and locked, test battery consumption, test notification fallback, and test repeated start/stop. For v1.1 also test two or more background wake detections, overlay permission denied/granted, voice sessions longer than 30 seconds, and stop during cooldown. Microphone contention handling is heuristic, not a guarantee of exclusive microphone access.

## v1.2
When unlocked and overlay access is granted, show a temporary visible, tappable overlay before requesting ChatGPT launch. Resolve exported VOICE_COMMAND or ASSIST activities, otherwise use the launcher. Keep notification fallback because Android may silently deny activity starts. No private ChatGPT entry points or lock-screen bypass. Device validation pending.

## v1.3
Optional accessibility service launches the resolved ChatGPT activity from an Android system-bound service. Enable manually in Accessibility settings. No screen retrieval or gesture injection. Locked screens retain notification fallback. This is not a privileged invocation of VoiceInteractionService; voice mode and background behavior require device testing.

## v1.4
Prefer the public package-scoped ASSIST activity from the optional accessibility launcher. Fall back to the resolved voice command or launcher if unavailable or an exception occurs. Delay notification fallback by four seconds on accepted accessibility launch requests. Test launch stops recognition to release the microphone. Android does not expose privileged voice session invocation to ordinary third-party apps; actual voice mode and background launch remain device-dependent.
