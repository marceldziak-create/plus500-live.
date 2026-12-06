# Marcel Trading LIVE – Android broadcaster

Native Android app for Marcel's existing LiveKit trading room. Android 8.0 or later, ARM64 or ARMv7.

The host enters the existing website host password. The app obtains a short-lived participant token from the website over HTTPS, asks Android for screen-sharing permission, and publishes the selected screen/app to the same LiveKit room. A stop action is available both in the app and in the foreground-service notification.

No LiveKit API secret or host password is bundled in this repository. Passwords and tokens are kept only in memory. Camera and microphone permissions are removed from the merged manifest. This version broadcasts screen video only. Languages: Slovak, German, Spanish and English.

## Build

JDK 17, Android SDK 36, Gradle 8.13. Run `gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. GitHub Actions creates `Marcel-Trading-LIVE-Android.apk`. This is a debug-signed test build for direct installation; it is not a Play Store release.

Live streaming must be tested on a physical Android device after installing. Some source apps prevent screen capture; Android cannot bypass that restriction. Use the existing host password, not a Plus500 account password.

Website: https://plus500-live-marcel.colorfulcocoa4.chatgpt.site

Independent app; not an official Plus500 product.
