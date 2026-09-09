# Grabby for Android

The mobile build of Grabby, implemented from the Claude Design project
"Grabby media downloader UI". Kotlin + Jetpack Compose, with yt-dlp running
**on the device** — there is no server and no desktop dependency.

## What it is built on

| Piece | Choice |
| --- | --- |
| UI | Jetpack Compose, Material 3 |
| Download engine | `io.github.junkfood02.youtubedl-android` — bundles a Python runtime plus yt-dlp |
| Media processing | `ffmpeg` from the same project, for stream merging and MP3 extraction |
| Min / target SDK | 24 / 36 |

The APK is large (~158 MB debug) because it carries a Python interpreter and
ffmpeg for three ABIs. A release build with per-ABI splits cuts that sharply.

## Build

```bash
cd android
./gradlew assembleDebug          # or: gradle assembleDebug
```

Requires JDK 17 and the Android SDK. `local.properties` points at the SDK and is
deliberately not committed.

## Screens

Implemented from `Grabby.dc.html`, one composable per screen:

- **Onboarding** — first run only, then never again
- **Home** — paste a link, source chips, recent downloads
- **Search** — browse a source, recent links
- **Format sheet** — video/audio toggle and the resolutions the link actually offers
- **Downloads** — active progress, queued, failed with retry, completed
- **Library** — video/audio tabs over what is on disk
- **Player** — real playback of downloaded audio via `MediaPlayer`
- **Settings** — quality defaults, Wi-Fi only, cookies file, storage

The format list is built from the link's real formats rather than a fixed menu,
so a 4K source offers 2160p and a 480p source does not.

## Carried over from the desktop build

The two hard-won lessons from the macOS app are implemented here from the start:

**The embedded player client.** Every yt-dlp call passes
`--extractor-args youtube:player_client=default,web_embedded`. YouTube withdraws
the 1440p and 2160p streams once a signed-in session is in play, and the URLs its
default client issues for large files stop serving partway through with a 403.

**Retry that outlasts throttling.** A failed download is re-run from scratch up to
four times, waiting 5s, 20s then 60s. Short retries deepen a rate-limit rather than
clearing it. Permanent failures — video unavailable, private, age-gated — are not
retried.

**Cookies matter.** Settings → Cookies file accepts a `cookies.txt`. Anonymous
requests get URLs that stop serving partway through a large file; a signed-in
session raises the limit a lot. On the desktop app this was the difference between
4K working and failing.

## Storage

Finished downloads are published through MediaStore into **Movies/Grabby** or
**Music/Grabby**, so they appear in the gallery and in every other app, and
survive uninstalling Grabby. No storage permission is needed for this.

They are downloaded to the app's own folder first, because yt-dlp needs a real
filesystem path to write to, then moved. On Android 9 and older, which predates
this MediaStore API, files stay in the app folder and the Library still lists
them — they just will not show up in the gallery.

Video is remuxed to MP4 by default. MKV holds the higher-quality streams that
YouTube often serves, but almost nothing on Android will play it — turn off
**Prefer MP4 / H.264** in Settings if you would rather have the better stream
than a file the gallery can open.

## Distribution

Google Play prohibits apps that download YouTube content, so this is a sideloaded
APK. Install with `adb install app-debug.apk`, or copy the APK to the phone and
open it.
