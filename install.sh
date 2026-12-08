#!/usr/bin/env bash
#
# One-shot installer for Grabby.
#
#   ./install.sh
#
# Installs the yt-dlp and ffmpeg dependencies if they are missing, builds a
# universal app for this Mac, and puts it in /Applications.
#
# Building locally is deliberate: an app compiled on the machine it runs on
# carries no quarantine flag, so macOS opens it without the Gatekeeper warning
# you get from a downloaded, unsigned app.
#
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_NAME="Grabby"
DEST="/Applications/$APP_NAME.app"
# Grabby 1.x was called Media Downloader; replace it rather than leave two.
OLD_DEST="/Applications/Media Downloader.app"

bold()  { printf "\033[1m%s\033[0m\n" "$*"; }
step()  { printf "\033[1;34m==>\033[0m %s\n" "$*"; }
warn()  { printf "\033[1;33mwarning:\033[0m %s\n" "$*" >&2; }
fail()  { printf "\033[1;31merror:\033[0m %s\n" "$*" >&2; exit 1; }

[[ "$(uname -s)" == "Darwin" ]] || fail "This app is macOS only."

# --- 1. Command Line Tools ---------------------------------------------------

if ! xcode-select -p >/dev/null 2>&1; then
  bold "The Xcode Command Line Tools are required to build the app."
  echo "Run this, let it finish, then run ./install.sh again:"
  echo
  echo "    xcode-select --install"
  echo
  exit 1
fi

# --- 2. Homebrew -------------------------------------------------------------

if ! command -v brew >/dev/null 2>&1; then
  # Homebrew may be installed but absent from a non-login shell's PATH.
  for candidate in /opt/homebrew/bin/brew /usr/local/bin/brew; do
    [[ -x "$candidate" ]] && eval "$("$candidate" shellenv)" && break
  done
fi

if ! command -v brew >/dev/null 2>&1; then
  bold "Homebrew is required to install yt-dlp and ffmpeg."
  echo "Install it from https://brew.sh, then run ./install.sh again:"
  echo
  echo '    /bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"'
  echo
  exit 1
fi

# --- 3. Dependencies ---------------------------------------------------------

missing=()
command -v yt-dlp >/dev/null 2>&1 || missing+=("yt-dlp")
command -v ffmpeg >/dev/null 2>&1 || missing+=("ffmpeg")

if [[ ${#missing[@]} -gt 0 ]]; then
  step "Installing ${missing[*]} with Homebrew"
  brew install "${missing[@]}"
else
  step "yt-dlp $(yt-dlp --version 2>/dev/null || echo '') and ffmpeg already installed"
fi

# --- 4. Build ----------------------------------------------------------------

step "Building $APP_NAME (universal)"
"$ROOT/build.sh" --universal >/dev/null

BUILT="$ROOT/build/$APP_NAME.app"
[[ -d "$BUILT" ]] || fail "build failed — run ./build.sh on its own to see why"

# --- 5. Install --------------------------------------------------------------

if [[ -d "$DEST" ]]; then
  step "Replacing the existing copy in /Applications"
  # Close it first, or the running binary is replaced underneath itself.
  osascript -e "quit app \"$APP_NAME\"" >/dev/null 2>&1 || true
  sleep 1
  rm -rf "$DEST"
else
  step "Installing to /Applications"
fi

if [[ -d "$OLD_DEST" ]]; then
  step "Removing the old Media Downloader app (your settings carry over)"
  osascript -e 'quit app "Media Downloader"' >/dev/null 2>&1 || true
  rm -rf "$OLD_DEST"
fi

cp -R "$BUILT" "$DEST"

# Locally built apps are not quarantined, but strip it anyway in case this copy
# came from a downloaded archive.
xattr -dr com.apple.quarantine "$DEST" 2>/dev/null || true

# --- Done --------------------------------------------------------------------

echo
bold "$APP_NAME is installed."
echo "Open it from Spotlight (⌘-Space) or run:"
echo
echo "    open -a \"$APP_NAME\""
echo

if [[ "${1:-}" != "--no-open" ]]; then
  open -a "$APP_NAME" 2>/dev/null || true
fi
