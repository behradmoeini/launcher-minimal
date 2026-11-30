# Plain (fork of tanujnotes/Olauncher)

Installs beside the store version as `app.olauncher.plus` (the id is permanent: changing it
would break updates of installed copies), named "Plain".

## Updates
Builds are signed outside CI, because the signing key is never in the repository, and published
on the `apk` branch by `scripts/publish-apk.sh` (signed `olauncher.apk` plus `version.json`
naming the source commit). Each published build carries its commit (`BuildConfig.UPDATE_COMMIT`);
when the launcher returns to the home screen it reads `version.json` from that branch (at most
every 30 minutes) and, when the commit differs, shows an update dialog that downloads the APK
(resuming a dropped download) and opens the system installer. Settings → Check for updates asks
at once.

Download link: https://github.com/behradmoeini/launcher-minimal/raw/apk/olauncher.apk

It asks rather than locks: a launcher that blocks itself while GitHub is unreachable or an install
fails leaves the phone with no home screen. The dialog comes back every time home does until the
update is installed.

CI (`.github/workflows/build.yml`) builds every push as a check. If the four `APK_*` secrets are
ever added it also signs and publishes a `latest` release, which the app does not read.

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
The key is never in the repository: it lives only with the owner (and in the session that
publishes a build). Without it nobody can build an APK Android accepts as an update to this one. The
updater only downloads from this repository's own `apk` branch, and
deletes any download not signed with the installed copy's key before the installer sees it.

## Features
State lives in `data/Extras.kt` (its own preference files, so launch counts never touch the main
one); the settings card is built in `ui/PlusSettings.kt`.
- **Persian date** beside the Gregorian one or instead of it, in Persian script or English
  letters (`helper/PersianDate.kt`, tested). Each script runs inside a Unicode directional
  isolate (U+2068…U+2069), so a Persian run inside an English line never reorders around it.
- **Next calendar event** under the date, from `CalendarContract.Instances` (asks READ_CALENDAR).
- **Now playing** line: tap plays/pauses, long press opens the player. Needs notification access
  for `listener/MediaListener`, which reads no notifications.
- **Smarter search** (`helper/AppSearchMatcher.kt`, tested): prefix > word prefix > substring >
  initials > one or two typos > typed in the other keyboard layout (Persian ↔ QWERTY); ties go
  to the most-launched app.
- **Mindful pause**: long press an app → Pause. Opening it shows a countdown before Open works.
  Checked in `MainViewModel.launchApp`, which every app launch passes through.
- **Groups**: long press → Group. Groups show on the home screen; `#name` in search lists one.
- **Focus mode**: during the chosen hours the app list shows only group `#focus`.
- **Text brightness** and **font** (default / serif / mono).
- Daily wallpaper is removed: its settings row is hidden, a job a previous version scheduled is
  cancelled on start (the wallpaper already set stays), and its suggestion dialog is skipped.
- **Back up / restore settings** as one JSON file (`helper/SettingsBackup.kt`).

## Trimmed menus
- The app list's long-press menu is two pages of five: Delete, Hide, Info, More, Close; More
  shows Rename, Pause, Group, Back.
- About/FAQ, the first-open About dialog and the footer links (privacy, share, rate, GitHub,
  X, upstream's other apps) are hidden.

## Battery
- Double-tap-to-lock's accessibility service runs in the launcher's own process instead of a
  second, always-alive `:serviceProcess`.
- No more full launcher restart (and cache wipe) every 4 hours; it restarts only when the theme
  check finds the colours wrong.
- Screen time reads the day's usage log at most every 5 minutes (was 1).
- The calendar line is cached for 2 minutes.
- The app list is cached and rebuilt on package events (see Performance).

## Look
- Coming back home, the clock and the apps rise into place (220 ms; skipped with animations off
  or on e-ink). The clock uses tabular digits so it does not shift as minutes change.
- Haptic tick on swipe up to the app list and on the long press that opens settings.
- Appearance → Dim wallpaper: 20/35/50 % black over the wallpaper, for readable text.

The notification shade and quick settings are drawn by Android (System UI); no launcher can
restyle them.

## Couplet of the day
`helper/Verses.kt` bundles 49 well-known classical couplets (Hafez, Saadi, Rumi, Khayyam,
Ferdowsi), so it works offline; the date picks one, cycling through all of them.
- Home screen → Persian couplet of the day: shown under the date; a tap shows the next one.
- Home screen → Couplet on the lock screen: a quiet, ongoing notification
  (`helper/VerseNotification.kt`), because no app can draw on the lock screen itself. It is
  posted when the home screen first appears each day, with no alarm or background work.

## Widgets (Settings → Widgets)
Every home-screen line is a widget with a placement — Top (under the clock), Bottom (under the
apps) or Off — and an order (`Extras.placement`, `Extras.widgetOrder`); `HomeFragment.arrangeWidgets`
moves the views into the two containers. Widgets: next event, now playing, couplet of the day,
note (one line, long press to edit), day and year progress, days to Nowruz, groups.
The couplet is set in Vazirmatn by default (Ganjoor's verse font), or IranNastaliq (Ganjoor's title font;
both SIL OFL, see `licenses/`,
shipped unmodified because of its reserved font name), switchable to the default font.

## Battery, second pass
- The accessibility service listened to clicks in `app.olauncher`, a package this fork does not
  have, so Android delivered every app's click events to it. It is scoped to this app's package.
- The media listener component is disabled while the now-playing widget is off, so the system
  does not keep it bound.
- The update check runs at most every 6 hours (was 30 minutes).
- Widgets are computed when the home screen appears; none runs a timer.
