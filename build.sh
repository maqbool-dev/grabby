#!/usr/bin/env bash
#
# Compiles the SwiftUI sources and assembles a runnable .app bundle.
# Needs only the Xcode Command Line Tools — no Xcode, no Swift package manifest.
#
#   ./build.sh              build for this Mac's architecture
#   ./build.sh --universal  build a universal (arm64 + x86_64) binary
#   ./build.sh --run        build, then launch the app
#   ./build.sh --install    build, then copy into /Applications
#
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

APP_NAME="Media Downloader"
EXEC_NAME="MediaDownloader"
BUNDLE_ID="dev.local.mediadownloader"
VERSION="1.0.0"
DEPLOYMENT_TARGET="14.0"

BUILD_DIR="$ROOT/build"
APP_DIR="$BUILD_DIR/$APP_NAME.app"
CONTENTS="$APP_DIR/Contents"

UNIVERSAL=0
RUN_AFTER=0
INSTALL_AFTER=0
for arg in "$@"; do
  case "$arg" in
    --universal) UNIVERSAL=1 ;;
    --run)       RUN_AFTER=1 ;;
    --install)   INSTALL_AFTER=1 ;;
    -h|--help)   sed -n '2,10p' "$0"; exit 0 ;;
    *) echo "unknown option: $arg" >&2; exit 2 ;;
  esac
done

# --- toolchain ---------------------------------------------------------------

if ! command -v swiftc >/dev/null 2>&1; then
  echo "error: swiftc not found. Install the Command Line Tools with: xcode-select --install" >&2
  exit 1
fi

SDK="$(xcrun --sdk macosx --show-sdk-path)"
if [[ ! -d "$SDK" ]]; then
  echo "error: could not locate the macOS SDK" >&2
  exit 1
fi

SOURCES=("$ROOT"/Sources/*.swift "$ROOT"/Sources/Views/*.swift)

# --- clean layout ------------------------------------------------------------

echo "==> Preparing $APP_NAME.app"
rm -rf "$APP_DIR"
mkdir -p "$CONTENTS/MacOS" "$CONTENTS/Resources"

# --- icon --------------------------------------------------------------------

echo "==> Generating icon"
ICON_TOOL="$BUILD_DIR/makeicon"
swiftc -O -sdk "$SDK" -target "$(uname -m)-apple-macos$DEPLOYMENT_TARGET" \
  "$ROOT/Tools/makeicon.swift" -o "$ICON_TOOL"
"$ICON_TOOL" "$BUILD_DIR/AppIcon.iconset" >/dev/null
iconutil -c icns "$BUILD_DIR/AppIcon.iconset" -o "$CONTENTS/Resources/AppIcon.icns"

# --- compile -----------------------------------------------------------------

compile_slice() {
  local arch="$1" output="$2"
  swiftc -O \
    -sdk "$SDK" \
    -target "${arch}-apple-macos${DEPLOYMENT_TARGET}" \
    -swift-version 5 \
    -parse-as-library \
    "${SOURCES[@]}" \
    -o "$output"
}

if [[ "$UNIVERSAL" -eq 1 ]]; then
  echo "==> Compiling (arm64 + x86_64)"
  compile_slice arm64 "$BUILD_DIR/$EXEC_NAME-arm64"
  compile_slice x86_64 "$BUILD_DIR/$EXEC_NAME-x86_64"
  lipo -create -output "$CONTENTS/MacOS/$EXEC_NAME" \
    "$BUILD_DIR/$EXEC_NAME-arm64" "$BUILD_DIR/$EXEC_NAME-x86_64"
  rm -f "$BUILD_DIR/$EXEC_NAME-arm64" "$BUILD_DIR/$EXEC_NAME-x86_64"
else
  echo "==> Compiling ($(uname -m))"
  compile_slice "$(uname -m)" "$CONTENTS/MacOS/$EXEC_NAME"
fi

# --- bundle metadata ---------------------------------------------------------

echo "==> Writing Info.plist"
cat > "$CONTENTS/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>CFBundleName</key>                  <string>$APP_NAME</string>
    <key>CFBundleDisplayName</key>           <string>$APP_NAME</string>
    <key>CFBundleIdentifier</key>            <string>$BUNDLE_ID</string>
    <key>CFBundleExecutable</key>            <string>$EXEC_NAME</string>
    <key>CFBundleIconFile</key>              <string>AppIcon</string>
    <key>CFBundlePackageType</key>           <string>APPL</string>
    <key>CFBundleShortVersionString</key>    <string>$VERSION</string>
    <key>CFBundleVersion</key>               <string>$VERSION</string>
    <key>CFBundleInfoDictionaryVersion</key> <string>6.0</string>
    <key>LSMinimumSystemVersion</key>        <string>$DEPLOYMENT_TARGET</string>
    <key>LSApplicationCategoryType</key>     <string>public.app-category.utilities</string>
    <key>NSHighResolutionCapable</key>       <true/>
    <key>NSSupportsAutomaticGraphicsSwitching</key> <true/>
    <key>NSDownloadsFolderUsageDescription</key>
    <string>Saves the videos and audio files you download.</string>
    <key>NSDocumentsFolderUsageDescription</key>
    <string>Saves the videos and audio files you download.</string>
    <key>NSDesktopFolderUsageDescription</key>
    <string>Saves the videos and audio files you download.</string>
</dict>
</plist>
PLIST

printf 'APPL????' > "$CONTENTS/PkgInfo"

# --- sign --------------------------------------------------------------------

# Ad-hoc signature: enough for the app to launch locally on Apple silicon.
echo "==> Signing (ad-hoc)"
codesign --force --sign - --timestamp=none "$APP_DIR" >/dev/null 2>&1 \
  || echo "warning: ad-hoc signing failed; the app may still run" >&2

# --- finish ------------------------------------------------------------------

echo "==> Built $APP_DIR"

if [[ "$INSTALL_AFTER" -eq 1 ]]; then
  echo "==> Installing to /Applications"
  rm -rf "/Applications/$APP_NAME.app"
  cp -R "$APP_DIR" "/Applications/$APP_NAME.app"
  APP_DIR="/Applications/$APP_NAME.app"
fi

if [[ "$RUN_AFTER" -eq 1 ]]; then
  open "$APP_DIR"
fi

if ! command -v yt-dlp >/dev/null 2>&1; then
  echo
  echo "note: yt-dlp is not on your PATH. Install it with: brew install yt-dlp ffmpeg"
fi
