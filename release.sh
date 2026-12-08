#!/usr/bin/env bash
#
# Builds a universal app, packages it as a DMG, and publishes a GitHub release.
#
#   ./release.sh mac-v2.0.0
#   ./release.sh mac-v2.0.0 --dmg-only    build the DMG without publishing
#
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_NAME="Grabby"
REPO="maqbool-dev/grabby"

TAG="${1:-}"
[[ -n "$TAG" ]] || { echo "usage: ./release.sh <tag> [--dmg-only]" >&2; exit 2; }
DMG_ONLY=0
[[ "${2:-}" == "--dmg-only" ]] && DMG_ONLY=1

VERSION="${TAG##*v}"
DIST="$ROOT/dist"
DMG="$DIST/Grabby-$VERSION.dmg"

step() { printf "\033[1;34m==>\033[0m %s\n" "$*"; }

# --- build -------------------------------------------------------------------

step "Building universal app"
"$ROOT/build.sh" --universal >/dev/null
APP="$ROOT/build/$APP_NAME.app"
[[ -d "$APP" ]] || { echo "build failed" >&2; exit 1; }

ARCHS="$(lipo -archs "$APP/Contents/MacOS/Grabby")"
step "Architectures: $ARCHS"

# --- package -----------------------------------------------------------------

step "Packaging $DMG"
rm -rf "$DIST"
mkdir -p "$DIST/stage"
cp -R "$APP" "$DIST/stage/"
# The Applications symlink is what makes the window a drag-to-install target.
ln -s /Applications "$DIST/stage/Applications"

hdiutil create \
  -volname "$APP_NAME" \
  -srcfolder "$DIST/stage" \
  -ov -format UDZO \
  "$DMG" >/dev/null
rm -rf "$DIST/stage"

step "DMG is $(du -h "$DMG" | cut -f1)"

if [[ "$DMG_ONLY" -eq 1 ]]; then
  echo "$DMG"
  exit 0
fi

# --- publish -----------------------------------------------------------------

step "Publishing release $TAG"
NOTES="$(cat <<NOTE
Grabby $VERSION for Mac — universal build for Apple silicon and Intel ($ARCHS).

Grabby 2 is the Mac app redesigned to match the Android app: the Darkroom look,
watch clipboard, a format sheet that always offers the true best (2K, 4K, 8K)
ranked by resolution then bitrate, pause and resume, a Library, and a layered
icon that stays visible in the dark and tinted macOS icon styles. It replaces
Media Downloader (1.x); your settings carry over.

## Recommended install

\`\`\`bash
git clone https://github.com/$REPO && cd grabby && ./install.sh
\`\`\`

This installs \`yt-dlp\` and \`ffmpeg\` if they are missing, builds the app on
your machine, puts it in /Applications and removes the old Media Downloader.

## Using the DMG instead

The app is ad-hoc signed rather than notarized, so macOS quarantines the
downloaded copy and will report it as "damaged". After dragging it to
Applications, clear the flag:

\`\`\`bash
xattr -dr com.apple.quarantine "/Applications/$APP_NAME.app"
\`\`\`

The DMG route also needs \`brew install yt-dlp ffmpeg\`.
NOTE
)"

if gh release view "$TAG" --repo "$REPO" >/dev/null 2>&1; then
  step "Release exists — replacing the DMG"
  gh release upload "$TAG" "$DMG" --repo "$REPO" --clobber
else
  gh release create "$TAG" "$DMG" \
    --repo "$REPO" \
    --title "$APP_NAME $VERSION" \
    --notes "$NOTES"
fi

step "Done: https://github.com/$REPO/releases/tag/$TAG"
