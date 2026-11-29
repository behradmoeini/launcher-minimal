# Olauncher+ (fork of tanujnotes/Olauncher)

Installs beside the store version as `app.olauncher.plus`, named "Olauncher+".

## Updates
CI (`.github/workflows/build.yml`) builds a signed release APK on every push and, on `main`,
replaces the `latest` release, targeted at the pushed commit. Each main build carries its commit
(`BuildConfig.UPDATE_COMMIT`); when the launcher returns to the home screen it asks GitHub (at most
every 30 minutes) for that release and, when the commit differs, shows an update dialog that
downloads `olauncher.apk` (resuming a dropped download) and opens the system installer.
Settings → Check for updates asks at once.

It asks rather than locks: a launcher that blocks itself while GitHub is unreachable or an install
fails leaves the phone with no home screen. The dialog comes back every time home does until the
update is installed.

Needs: a public repository, and four secrets so every build is signed with the same key:
`APK_KEYSTORE_BASE64`, `APK_KEYSTORE_PASSWORD`, `APK_KEY_ALIAS`, `APK_KEY_PASSWORD`. Without them
CI builds a debug APK and publishes nothing.

## Default launcher
First open asks for the Home role; while it is not the default, it asks again at most once a day.

## Fixes over upstream 6.11.5
- #794: hiding an app drew other apps twice. The adapter edited the list ListAdapter was diffing;
  lists are now immutable once submitted and rows are bound from `currentList`.
- #654: the search query survived into the next drawer visit. It is cleared on launch, on stop and
  on start.
- #410: renaming an app near the end of the list put the text box under the keyboard. The row is
  scrolled to the top of the list, with room added below the last row, while renaming.
- Empty search with an empty list no longer counts the bottom padding row as an app.

## Performance
- The app list (a LauncherApps walk of every profile) was rebuilt on every resume and every
  drawer open. It is now cached and rebuilt on package add/remove/change events, when the
  hidden-app filter changes, after 15 minutes, or when an edit forces it. Concurrent reloads are
  coalesced.
- Release builds shrink resources as well as code (about 2 MB).

## Additions
- Typing a letter or digit on a hardware keyboard on the home screen opens the app list with that
  letter searched; Menu and Search keys open it (#472, #567, #736).
- `app.olauncher.action.OPEN_APP_DRAWER` intent and an "App list" app shortcut (#712).
- Settings → Private Space entry: hide the Private Space row (#790, Android 15+).
- The review / rate / share / Pro prompts, which pointed at upstream's store pages, are gone.

## Not fixed
- #793 (light theme text turning white on HyperOS with a custom theme): not reproducible without
  the device; `forceDarkAllowed` is already off.

## Signing key
The key is never in the repository: it lives only in the four Actions secrets and in the owner's
own backup. Without it nobody can build an APK Android accepts as an update to this one. The
updater also refuses a release file that is not under this repository's own release URL, and
deletes any download not signed with the installed copy's key before the installer sees it.
