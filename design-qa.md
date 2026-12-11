# Veylo beta verification

The approved concept is Veylo with the folded V, a six-tile glass dock, lifted focus ring and cinematic preview. The ocean wallpaper is a separate generated image. Previews and app artwork vary with the installed apps and catalog availability. The concept image is not a runtime screenshot.

The Windows build compiled with JDK 17 and Android SDK 34. APK inspection confirmed com.harsh.veylo, API 26 minimum, API 34 target, the Leanback launch activity and v2/v3 signing. The installer tests use simulated ADB responses.

Physical TV testing was deferred by request. Remote navigation, visual matching at 720p/1080p/4K, runtime logs, playback, accessibility, device-specific installation, frame pacing and rollback on a real TV remain unverified. Do not use older TV Home results as evidence for this beta.

## Beta 2 attribution

The About page uses the public brush-H and signature 09 in light and dark variants. The existing two-pane layout keeps the creator credit and the original developer visible together. Open Source contains the license texts. The Home screen is unchanged.

Checked the signed APK for the maker strings, four drawable resources, identical Apache license and attribution files, the Nayuki MIT notice and the Inter license. Inspected both 720p desktop reference renders, with text-fit checks at 720p, 1080p and 2160p. These are layout simulations. Actual TV rendering, remote scrolling, TalkBack and focus restoration remain pending.

final result: blocked
