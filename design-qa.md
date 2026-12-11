# Veylo beta verification

The approved concept is Veylo with the folded V, a six-tile glass dock, lifted focus ring and cinematic preview. The ocean wallpaper is a separate generated image. Previews and app artwork vary with the installed apps and catalog availability. The concept image is not a runtime screenshot.

The Windows build compiled with JDK 17 and Android SDK 34. APK inspection confirmed com.harsh.veylo, API 26 minimum, API 34 target, the Leanback launch activity and v2/v3 signing. The installer tests use simulated ADB responses.

Physical TV testing was deferred by request. Remote navigation, visual matching at 720p/1080p/4K, runtime logs, playback, accessibility, device-specific installation, frame pacing and rollback on a real TV remain unverified. Do not use older TV Home results as evidence for this beta.

final result: blocked
