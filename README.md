# Media Downloader

A native macOS app for downloading video and audio from YouTube, Vimeo, X, TikTok,
Twitch, SoundCloud and the [~1800 other sites yt-dlp supports](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md).

Paste a link, pick a quality, download. It wraps the
[yt-dlp](https://github.com/yt-dlp/yt-dlp) command line tool in a SwiftUI interface —
no Python environment, no Electron, no bundled runtime.

## Install on another Mac

```bash
git clone https://github.com/maqbool-dev/grabby && cd grabby && ./install.sh
```

That installs `yt-dlp` and `ffmpeg` if they're missing, builds a universal
(Apple silicon + Intel) app, puts it in `/Applications`, and opens it.

Building on the machine it will run on is deliberate. This app is ad-hoc signed
rather than notarized, so a *downloaded* copy gets quarantined by macOS and
refuses to open with "damaged and can't be opened". A locally built copy is never
quarantined, so it just works. See [Releases](#releases) if you'd rather not build.

The only prerequisites are the Xcode Command Line Tools (`xcode-select --install`)
and [Homebrew](https://brew.sh) — `install.sh` checks for both and tells you what
to do if either is missing. Full Xcode is *not* required.

## Requirements

- **yt-dlp** does the downloading.
- **ffmpeg** merges separate video and audio streams and handles audio conversion.
  Without it you are limited to whatever single stream a site offers.

Both are installed for you by `install.sh`, or by hand with
`brew install yt-dlp ffmpeg`.

## Build

```bash
./build.sh --run
```

That compiles the sources, generates the app icon, assembles
`build/Media Downloader.app`, ad-hoc signs it, and launches it.

| Flag | Effect |
| --- | --- |
| `--run` | Launch the app after building |
| `--install` | Copy the app into `/Applications` |
| `--universal` | Build a universal arm64 + x86_64 binary |

## Releases

Each macOS release ships a universal `Media Downloader.dmg` on the
[releases page](https://github.com/maqbool-dev/grabby/releases) (tags `v*`; the
`android-v*` releases are the Android app).

Open the DMG, drag the app to Applications, then clear the quarantine flag macOS
puts on anything downloaded — without this the app will refuse to open:

```bash
xattr -dr com.apple.quarantine "/Applications/Media Downloader.app"
```

You still need `brew install yt-dlp ffmpeg` for the DMG route. `install.sh`
handles all of this for you, which is why it's the recommended path.

## What it does

**Highest quality.** "Best available" asks yt-dlp for the best video stream and the
best audio stream separately, then merges them — which is how you get 4K and 8K.
Sites hand those out as separate streams, so anything that grabs a single
pre-merged file is capped around 720p.

**Video → audio.** Switch to *Audio only* to extract MP3, M4A, Opus, FLAC or WAV,
with cover art and tags written into the file.

**Specific resolutions.** The quality menu lists the resolutions the link actually
offers, with rough file sizes, rather than a fixed guess.

**Playlists and channels.** Paste a playlist or channel URL and it offers to fetch
every item, filing them into a folder named after the playlist, numbered in order.
One progress bar tracks the whole set.

**A real queue.** Downloads run in the background (two at a time by default,
adjustable to five) with live speed and ETA, cancel, retry, and Show in Finder.

### About the container

"Best available" saves as MP4 when the winning streams fit in one, and MKV when they
don't — YouTube's top-quality streams are often VP9 or AV1 with Opus audio, which MP4
can't always hold. MKV plays fine in VLC and IINA but not QuickTime.

If you want files QuickTime always opens, turn on **Prefer MP4 / H.264**. That
restricts the download to H.264 video and AAC audio, which on some sites caps you at
1080p — the tradeoff is compatibility for resolution.

### Private and age-restricted videos

Settings → General → *Sign in with cookies from* lets yt-dlp reuse a logged-in
browser session for content you already have access to. Safari requires granting
full disk access to the app; the Chrome and Firefox options generally work without
extra setup.

## Layout

```
build.sh                    Compiles and assembles the .app bundle
Tools/makeicon.swift        Draws the app icon at every required size
Sources/
  App.swift                 Entry point, window and Settings scenes
  Models.swift              yt-dlp JSON decoding and download options
  YTDLP.swift               Builds yt-dlp commands, parses its output
  Runner.swift              Subprocess plumbing, tool discovery, formatting
  DownloadManager.swift     Download queue and per-job state
  Prefs.swift               Settings, persisted to UserDefaults
  Views/
    ContentView.swift       Link entry, media card, quality options
    QueueSection.swift      Download list and per-row controls
    SettingsView.swift      Preferences window
```

### How it talks to yt-dlp

Rather than scraping human-readable log lines, the app injects its own markers into
yt-dlp's output templates:

```
--progress-template  'download:@P@%(progress.status)s|%(progress.downloaded_bytes)s|…'
--print              'after_move:@DONE@%(filepath)s'
```

so progress, post-processing stages and the final file path arrive as structured,
delimited records. The template also carries the current stream's `vcodec`/`acodec`,
which is what lets a single progress bar move forward smoothly across the separate
video and audio downloads instead of resetting to zero halfway through.

Because an app bundle launched from Finder doesn't inherit your shell's `PATH`,
`Runner.swift` looks for `yt-dlp` and `ffmpeg` in the usual install locations and
falls back to asking a login shell. Settings → Tools shows what it found and lets you
point at a specific binary.

## Troubleshooting

### "HTTP Error 403: Forbidden"

YouTube hands out media URLs and then intermittently refuses them. This is not
specific to a video, a format or a resolution — the *identical* command with the
*identical* format succeeds roughly 3 times out of 5.

yt-dlp's own `--retries` cannot fix it, because it re-requests the same rejected
URL. Only a fresh extraction produces usable URLs. So the app re-runs yt-dlp from
scratch up to 4 times, backing off 5s, 20s and 60s, and the queue row shows
"Refused by the server — retrying in 5s" while it waits.

Failures that are genuinely permanent — "Video unavailable", "Private video",
"Sign in to confirm your age" — are not retried, and fail immediately.

### Large files stopping partway with a 403

A download that runs to some tens of MB and then dies with 403 is a different
problem from a random one, and needs two things:

1. **Turn on cookies.** Settings → General → *Sign in with cookies from* → the
   browser you're signed into YouTube with. Anonymous requests get URLs that stop
   serving partway through a large file.
2. Nothing else — the app already passes
   `--extractor-args youtube:player_client=default,web_embedded`. YouTube's
   default client stops offering the 1440p and 2160p streams once a signed-in
   session is in play, and the embedded-player client puts them back. Without it,
   enabling cookies silently caps you at 1080p.

If downloads are slow rather than failing, the site is rate-limiting your
connection. That lapses on its own; retrying hard makes it worse, which is why
the backoff widens to 5s, 20s and 60s.

## Notes

- The app is ad-hoc signed, not notarized. It runs on your own Mac; macOS will
  warn if you copy it to another machine.
- Sites change their internals constantly. If a download starts failing, update
  yt-dlp first: `brew upgrade yt-dlp`.
- yt-dlp's own config file is deliberately ignored (`--ignore-config`) so the app's
  settings are the only thing deciding how a download behaves.
- Downloading is subject to each site's terms of service and to copyright law. Use
  it for content you own, content licensed for reuse, or content you have permission
  to download.
