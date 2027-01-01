#!/bin/bash

# Aircraft GitHub Release Creator (using GitHub CLI)
# Derives the version from app/build.gradle.kts and the release notes from ChangeLogs.md.
# Requires: gh (GitHub CLI) - Install: brew install gh

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT_DIR"

# Check if gh is installed
if ! command -v gh &> /dev/null; then
    echo "✗ GitHub CLI (gh) is not installed"
    echo ""
    echo "Install it with: brew install gh"
    echo "Then run: gh auth login"
    exit 1
fi

# Check if authenticated
if ! gh auth status &> /dev/null; then
    echo "✗ Not authenticated with GitHub"
    echo ""
    echo "Run: gh auth login"
    exit 1
fi

echo "✓ GitHub CLI is installed and authenticated"

# Read the version from app/build.gradle.kts
VERSION="$(sed -n 's/^[[:space:]]*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n 1)"
if [ -z "$VERSION" ]; then
    echo "✗ Could not read versionName from app/build.gradle.kts"
    exit 1
fi

echo "=========================================="
echo "Aircraft v$VERSION - GitHub Release Creator"
echo "=========================================="
echo ""

# Variables
TAG="V$VERSION"
TITLE="Aircraft v$VERSION"
APK_PATH="app/build/outputs/apk/release/app-release.apk"
CHANGELOG="ChangeLogs.md"

# Verify files exist
if [ ! -f "$APK_PATH" ]; then
    echo "✗ APK not found: $APK_PATH"
    echo "  Run ./gradlew assembleRelease first."
    exit 1
fi

APK_SIZE=$(du -h "$APK_PATH" | cut -f1)
echo "✓ APK found: $APK_SIZE"

# The release build rewrites app-update.json; make sure it exists and matches this version
if [ ! -f app-update.json ]; then
    echo "✗ app-update.json not found"
    echo "  Run ./gradlew :app:generateRepoUpdateConfig first."
    exit 1
fi
if ! grep -q "\"latest_version\": \"$VERSION\"" app-update.json; then
    echo "✗ app-update.json latest_version does not match $VERSION"
    echo "  Run ./gradlew :app:generateRepoUpdateConfig first."
    exit 1
fi

# Extract the changelog section for this version
NOTES_FILE="$(mktemp -t aircraft-release-notes)"
trap 'rm -f "$NOTES_FILE"' EXIT
awk -v ver="$VERSION" '
    $0 ~ "^## \\[" ver "\\]" { found = 1; next }
    found && /^## \[/ { exit }
    found { print }
' "$CHANGELOG" > "$NOTES_FILE"
if [ ! -s "$NOTES_FILE" ]; then
    echo "✗ No [$VERSION] section found in $CHANGELOG"
    exit 1
fi
echo "✓ Release notes extracted from $CHANGELOG"
echo ""

# Push code and tag
BRANCH="$(git rev-parse --abbrev-ref HEAD)"
if [ "$BRANCH" = "HEAD" ]; then
    echo "✗ Detached HEAD; check out the release branch first"
    exit 1
fi

echo "Pushing $BRANCH to GitHub..."
git push origin "$BRANCH"

if git rev-parse -q --verify "refs/tags/$TAG" >/dev/null; then
    echo "Tag $TAG already exists locally"
else
    git tag "$TAG"
fi

echo "Pushing tag $TAG to GitHub..."
git push origin "$TAG"

echo ""
echo "Creating GitHub release..."

# Create release with GitHub CLI
gh release create "$TAG" \
    --title "$TITLE" \
    --notes-file "$NOTES_FILE" \
    "$APK_PATH#app-release.apk (Android APK)" \
    --target "$BRANCH"

echo ""
echo "=========================================="
echo "✓ Release created successfully!"
echo "=========================================="
echo ""
echo "View release at:"
echo "https://github.com/tobecrazy/Aircraft/releases/tag/$TAG"
echo ""
