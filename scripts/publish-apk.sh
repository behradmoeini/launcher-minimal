#!/usr/bin/env bash
# Builds a signed release APK from the current main commit and publishes it on the "apk" branch,
# where installed copies look for updates (app/src/main/java/app/olauncher/update/AppUpdater.kt).
#
# Needs the signing key, which is never committed:
#   APK_KEYSTORE_FILE, APK_KEYSTORE_PASSWORD, APK_KEY_ALIAS, APK_KEY_PASSWORD
# The repository must be public: phones fetch the branch without a GitHub login.
set -euo pipefail
cd "$(dirname "$0")/.."

: "${APK_KEYSTORE_FILE:?set APK_KEYSTORE_FILE}" "${APK_KEYSTORE_PASSWORD:?}" "${APK_KEY_ALIAS:?}" "${APK_KEY_PASSWORD:?}"
[ -z "$(git status --porcelain --untracked-files=no)" ] || { echo "Commit your changes first" >&2; exit 1; }

REPO=${GITHUB_REPOSITORY:-$(git remote get-url origin | sed -E 's#.*github.com[:/]##; s#\.git$##')}
SHA=$(git rev-parse HEAD)
git push origin HEAD:main

VERSION_CODE=$((1000 + $(git rev-list --count HEAD))) UPDATE_COMMIT=$SHA GITHUB_REPOSITORY=$REPO ./gradlew --no-daemon -q assembleRelease
APK=app/build/outputs/apk/release/app-release.apk
[ -f "$APK" ] || { echo "No signed APK was built" >&2; exit 1; }

WORK=$(mktemp -d)
cp "$APK" "$WORK/olauncher.apk"
SIZE=$(stat -c %s "$WORK/olauncher.apk")
printf '{"commit":"%s","size":%s}\n' "$SHA" "$SIZE" > "$WORK/version.json"
cat > "$WORK/README.md" <<MD
Published builds of Olauncher+. Download: https://github.com/$REPO/raw/apk/olauncher.apk
Built from $SHA.
MD

# One commit only: the branch carries the newest build, not a history of APKs
git -C "$WORK" init -q -b apk
git -C "$WORK" add -A
git -C "$WORK" -c user.name="${GIT_AUTHOR_NAME:-publisher}" -c user.email="${GIT_AUTHOR_EMAIL:-publisher@localhost}" \
    commit -q -m "Build ${SHA:0:7}"
git -C "$WORK" push -q --force "$(git remote get-url origin)" apk:apk
rm -rf "$WORK"
echo "Published ${SHA:0:7}: https://github.com/$REPO/raw/apk/olauncher.apk"
