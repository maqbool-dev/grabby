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

## Install

Download `Grabby-<version>-arm64.apk` from the newest `android-v*` release on the
[releases page](https://github.com/maqbool-dev/grabby/releases) and open it on
the phone (`universal` if unsure, or for an old 32-bit phone). That is the only
manual install: after it, Grabby updates itself.

## Updates

Grabby checks the repository's releases once a day and offers a newer version
on Home; Settings › App › App version checks on demand. Only `android-v*` tags
count, since this repository's releases also carry the macOS app.

- The first update asks you once to allow Grabby to install apps.
- After that, Android lets an app that is updating itself go through without a
  prompt — tested 2.1 → 2.1.1 with none.
- Android closes the app while it swaps in the new version; the new version
  posts a "Grabby updated" notification so that doesn't read as a crash.
- Before installing, the download must be Grabby and newer than what's
  installed; Android then refuses anything not signed with the release key.

GitHub caches the releases list for a minute, so a check in the first minute
after publishing may not see the new release yet.

## Build

```bash
cd android
./gradlew assembleDebug
```

Requires JDK 17 and the Android SDK. `local.properties` points at the SDK and is
deliberately not committed.

## Design

2.0 implements the "Darkroom" redesign from the Claude Design canvas *Grabby —
Redesign*: a dark ground, one switchable accent (Lime, Ember, Ice, Lilac), Space
Grotesk headings over Inter with JetBrains Mono for data, segmented progress
bars, a floating pill nav, the design's own film-grain texture, and the **Claw**
mark as the launcher icon. Fonts are bundled under the OFL (licences in
`app/src/main/assets/licenses/`).

- **Home** — the clipboard card, a manual link field, what is downloading now,
  and recent saves
- **Grab** — the format sheet over a blurred wash of the clip's own frame
- **Downloads** — live throughput graph, active downloads with pause/resume,
  and the queue
- **Library** — a cover grid filtered by kind or source, with search
- **Settings** — download defaults, automation, accent, and the engine controls

Every option on the Grab sheet comes from the link's real formats. With **Prefer
MP4** on, tiers that only exist as VP9/AV1 are left off rather than offered and
silently downgraded, and the sheet says what turning it off would unlock.

## Watch clipboard

Copy a link anywhere, open Grabby, and a ready-to-grab card is waiting. Android
10+ only lets an app read the clipboard while it has focus, and Android 12+ shows
a "pasted from your clipboard" notice on every read — so Grabby reads as little
as possible:

1. An unchanged clip is recognised by its timestamp alone and never re-read.
2. On Android 12+, the system's own link classifier rules out clips with no link
   in them, without reading them.
3. A new clip that might hold a link is read **once**, then probed in the
   background to fill the card in.

Turn it off in Settings › Automation.

## The queue

- **Parallel downloads** (1–5, default 3) — the rest wait in the queue.
- **Pause/resume** — yt-dlp cannot pause, so pausing stops it and keeps the
  partial file; resuming starts it again in the same folder and it carries on.
  Each job gets its own folder, so parallel downloads can never collide.
- **Wi-Fi only** holds the queue on mobile data and releases it when Wi-Fi
  returns.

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
**Music/Grabby** (or DCIM/Podcasts, chosen on the Grab sheet), so they appear in the gallery and in every other app, and
survive uninstalling Grabby. No storage permission is needed for this.

They are downloaded to the app's own folder first, because yt-dlp needs a real
filesystem path to write to, then moved. On Android 9 and older, which predates
this MediaStore API, files stay in the app folder and the Library still lists
them — they just will not show up in the gallery.

File names follow Settings › File names (`{title} – {uploader}` by default).
Audio can be MP3, or M4A/Opus when the source has that stream — those are
rewrapped, not re-encoded.

Video is remuxed to MP4 by default. MKV holds the higher-quality streams that
YouTube often serves, but almost nothing on Android will play it — turn off
**Prefer MP4 / H.264** in Settings if you would rather have the better stream
than a file the gallery can open.

## Releasing

```bash
./release.sh 2.2 release-notes/2.2.md
```

Sets the version, builds signed per-ABI APKs, checks every one carries the
Grabby certificate, and publishes `android-v2.2` with the notes — whose first
lines appear on the in-app update card. Commit the version bump afterwards.
The signing key (`grabby-release.jks`) and `keystore.properties` are gitignored;
keep them, because an APK signed with any other key cannot update an install.

## Distribution

Google Play prohibits apps that download YouTube content, so Grabby is
distributed as APKs on GitHub Releases and updates itself from there.
