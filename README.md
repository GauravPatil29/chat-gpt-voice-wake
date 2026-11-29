# GPT Wake — experimental Android prototype

Requires Android 12+, installed on-device speech recognition and ChatGPT. Default phrase: Hey Jarvis. No network permission or API key in this app. Android's recognition provider is separate. Uses repeated speech recognition sessions, not a dedicated low-power hotword engine; battery use and detection gaps are expected. Android can block background activity starts; tap the detection notification in that case. Voice-mode launch is not guaranteed: the app tries a package-scoped voice command and falls back to opening ChatGPT. No lock-screen bypass, boot restart, or automatic resumption after a match. Android 17 compatibility is untested.

## Build
Install JDK 17, Android SDK platform 35/build tools 35.0.0 and Gradle 8.9. Set ANDROID_HOME and run `gradle assembleDebug`. Output: `app/build/outputs/apk/debug/app-debug.apk`. Alternatively upload this directory to a GitHub repository and run the included Build Android APK workflow, then download its artifact. Debug APK is for testing, not production distribution.

## Manual test checklist
Grant microphone and notifications, test a phrase, verify nonmatching speech does not trigger, test stop, deny permissions, test with ChatGPT absent, test screen off and locked, test battery consumption, test notification fallback, and test repeated start/stop. None of these device tests or compilation have been performed in the authoring environment.
