#!/usr/bin/env bash
#
# Builds a universal app, packages it as a DMG, and publishes a GitHub release.
#
#   ./release.sh v1.0.0
#   ./release.sh v1.0.0 --dmg-only    build the DMG without publishing
#
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_NAME="Media Downloader"
REPO="maqbool-dev/grabby"

TAG="${1:-}"
[[ -n "$TAG" ]] || { echo "usage: ./release.sh <tag> [--dmg-only]" >&2; exit 2; }
DMG_ONLY=0
[[ "${2:-}" == "--dmg-only" ]] && DMG_ONLY=1

VERSION="${TAG#v}"
DIST="$ROOT/dist"
DMG="$DIST/Media-Downloader-$VERSION.dmg"

step() { printf "\033[1;34m==>\033[0m %s\n" "$*"; }

# --- build -------------------------------------------------------------------

step "Building universal app"
"$ROOT/build.sh" --universal >/dev/null
APP="$ROOT/build/$APP_NAME.app"
[[ -d "$APP" ]] || { echo "build failed" >&2; exit 1; }

ARCHS="$(lipo -archs "$APP/Contents/MacOS/MediaDownloader")"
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
Universal build for Apple silicon and Intel Macs ($ARCHS).

## Recommended install

\`\`\`bash
gh repo clone $REPO && cd grabby && ./install.sh
\`\`\`

This installs \`yt-dlp\` and \`ffmpeg\` if they are missing, builds the app on
your machine, and puts it in /Applications.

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
