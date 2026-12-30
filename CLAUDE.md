# Seidl Store: notes for Claude

The fifth Seidl app and the way the others reach the owner's phones: an Android store
(`eu.seidl.store`) that installs the Seidl apps from a catalogue on GitHub and keeps them current,
outside Google Play. **The publishing workflow is in [WORKFLOW.md](WORKFLOW.md); read it before
publishing anything, and send agents in the app repositories there.**

## Status

- **13 December 2026:** built in one session from the owner's wish for "a more practical way to
  update my apps … Seidl Store with update init". The app compiles (debug and release), the
  catalogue parser has unit tests, `tool/publish.py store --dry-run` builds and inspects the
  release APK. Checked on the emulator `store-fold` (API 37, inner and cover screen, light and
  dark, English and German): Home with the catalogue error, Settings, About with the wordmark;
  the R8 release build opens too (signed with the debug key for that test only). Against a local
  test catalogue (see below) with the Habits debug APK: the list, the "allow installing first"
  hint, a first install (the system's confirmation opened from the store, and once from the
  notification), Open, an update of an app the store installed (no dialog), and a failed
  download. Two bugs found that way are fixed: a start-up crash with a cached catalogue
  (initialisation order in `StoreRepository`) and the confirmation not opening (the package
  installer needs a `<queries>` entry).
  **Not checked yet:** a real update with a higher versionCode (the test re-installed the same
  build announced as newer), the store updating itself, the background worker's own run, a
  phone. The public repository `SeidlGames/SeidlStore` exists since 13 December 2026, and the
  Store's own first release (0.1.0, release `store-v0.1.0`) is published; `catalog/signer.txt`
  holds the Seidl key's certificate since then. The other apps are not published yet.
- **13 December 2026, later:** the mark redrawn, first in the family's ring, then as the grid
  from the owner's reference icon (see Decisions; seven versions, `tiles` built), and the
  version raised to 0.1.1 (versionCode 2) for it. The owner published it themselves the same
  day at 12:23 (release `store-v0.1.1`, catalogue commit e2c9524). Whether an installed 0.1.0
  updated itself to it (the "not checked yet" item above) has not been reported back.
- **13 December 2026, Samsung:** the owner's phone is a Samsung with the Automatische Sperre
  (Auto Blocker) on; it blocks every installer but the Galaxy Store and Google Play, this store
  included, with no exception list (see Decisions). The store now recognises a blocked install
  (`InstallFailure`, `StoreError.BLOCKED`): the row says so, a banner on Home names the setting
  with a button to One UI's "Security and privacy" page and a "Try again", Settings has a line
  about the Sperre on Samsung phones, and the background check stops installing (it would
  download and fail every six hours) and notifies instead, until an install works again or "Try
  again" is tapped. Checked on the emulator through the debug extras (below), English and German,
  light and dark. **Not checked on a real Samsung phone:** which status and message One UI's
  block delivers (the match is broad: `STATUS_FAILURE_BLOCKED`, or "verification" / "blocked" /
  "restrict" in the message; an unmatched block shows as the ordinary install error and the
  worker keeps trying), and whether `ACTION_SECURITY_SETTINGS` lands on the page with the Sperre.
  `tool/publish.py` now takes the key password from `keystore.properties` (the Store's or the
  app's) as well, so a publish can run without a person once the owner creates that file.
  Published as 0.1.2 (versionCode 3) the same day at 12:58 (release `store-v0.1.2`, catalogue
  commit 483d954). The Store repository has no `keystore.properties` (the owner meant to create
  one; it was not there), so that publish took the password from SeidlGames'
  `android/key.properties` through `$SEIDL_KS_PASS`, with the owner's permission for that one
  run. Since 13:05 the file exists at the project root (mode 600); the owner filled in the
  password at 13:19 and a dry run signed with it (certificate = `catalog/signer.txt`), so
  publishes now run without a person. A file still holding the placeholders would count as
  absent for Gradle and `publish.py`. Leak guards from the same hour: `tool/check_secrets.sh` as the
  pre-commit hook of this clone (`core.hooksPath tool/hooks`) and the first step of the
  Catalogue workflow; the rules are in WORKFLOW.md, "Secrets".
- **30 December 2026, audit, version 0.1.3 (versionCode 4):** the installer checks package,
  version, certificate and the checksum over the bytes it hands to Android, and trusts only the
  store's own certificate in release builds; one install per package at a time; a refresh leaves
  running downloads alone; an unanswered confirmation no longer locks the row, and a new try
  abandons the old session (`InstallEvents.supersede`; the dialog is started with `CLEAR_TASK`,
  else the old session's dialog comes back); "Update all" does the store last; downloads go once
  installed. `notifications_asked` and `install_blocked_at` live in `store_device`, which the
  backup leaves out. Checked on `store-fold` with the signed APK over the published 0.1.2: first
  install, and the background worker updating an app silently (release and debug). Not checked:
  0.1.2 updating itself to 0.1.3, a Samsung phone.
- Debug builds take a test catalogue. Serve a folder holding an `apps.json` and the APKs
  (`python3 -m http.server 8765`), run `adb reverse tcp:8765 tcp:8765`, then
  `adb shell am start -n eu.seidl.store.debug/eu.seidl.store.MainActivity --es catalog_url http://127.0.0.1:8765/apps.json`
  with the APK URLs inside the catalogue written the same way. An empty value goes back to the
  real catalogue; the value is kept and used from the next refresh on (restart the app after
  setting it). With an empty `signer` the debug Store checks only the SHA-256. Plain HTTP works
  only towards 127.0.0.1, localhost and 10.0.2.2, and only in debug builds
  (`app/src/debug/res/xml/network_security_config.xml`). On this machine the emulator could not
  reach the host through 10.0.2.2 (connect timeout); the reverse port works. Two more debug
  extras: `--ez debug_samsung true` shows the Samsung texts and buttons (kept until set to false),
  `--es debug_block <package>` puts that row and Home into the state after a blocked install.

## Decisions (owner, 13 December 2026, and this session's defaults)

- Owner: an own store for Android (iOS is not possible for a personal store; TestFlight would be
  the way), minimalistic, in the Seidl theme; a startup update check in the apps ("update init").
- One public repository for the Store's source, the catalogue and every app's APKs (private app
  repositories cannot serve downloads without a token, and a token inside the APK is not
  private). The owner confirmed on 13 December 2026 that it stays public; the app repositories
  stay private. Making it private breaks every installed Store at once. Change the name in
  `app/build.gradle.kts` (`storeRepo`), `tool/publish.py`, `tool/check_catalog.py`, `sdk/*`.
- One signing key for all apps: `~/keys/seidlgames-upload.jks`, alias `upload`. The Store trusts
  only its own certificate (release) and the catalogue's `signer`.
- The catalogue is `catalog/apps.json` on `main`, read through `raw.githubusercontent.com` (about
  five minutes of CDN cache; acceptable). Schema 1, see WORKFLOW.md.
- Updates without a dialog (Android 12+ `USER_ACTION_NOT_REQUIRED`) for apps the Store installed;
  the first install asks once. Background check every six hours; "install by themselves" is on by
  default, a setting turns it off (then a notification).
- The debug Store (`eu.seidl.store.debug`) shows itself as "This build" and never self-updates.
- **Samsung's Automatische Sperre** (the owner's question, 13 December 2026: they wanted a store so
  that the protection can stay on). It cannot: One UI's Automatische Sperre (Auto Blocker, on by
  default since One UI 6.1.1) lets only the Galaxy Store and Google Play install apps; every
  other installer is blocked, installs and updates alike, and there is no per-app exception. Its
  re-activation after 30 minutes is an optional sub-switch (One UI 8.5). Samsung announced in
  February 2026 that compliant third-party stores will pass later in 2026; nothing has shipped
  and a private store is unlikely to qualify. Android's own "Install unknown apps" is a separate,
  per-app permission that the store gets once. Recommendation given to the owner: leave the
  Sperre off with its 30-minute switch off; otherwise open a 30-minute window and tap Update.
  The store's part is to recognise the block and say exactly that (Status above).
- Mark (13 December 2026, on the owner's wish that it "fit the icon scheme", then from a
  reference icon they sent: a two-by-two grid of three coloured squares and a download arrow):
  `tool/render_brand.py` draws seven versions from the Seidl palette, the owner picks.
  Grid family: `tiles` (sage, plum and terracotta tiles, the arrow and its tray in the text
  colour; the reference in Seidl colours; **picked by the owner on 13 December 2026**: "tiles are
  looking great"),
  `tiles-quiet` (tiles in the ring-track colour, sage arrow), `tiles-paper` (tiles in the text
  colour), `tiles-outline` (outlined tiles in the muted colour), `rings` (three small Seidl rings).
  Ring family: `arriving` (Health's and Habits' ring geometry, a sage piece three quarters round,
  a sage arrow inside) and `quiet` (the plain track). Geometry: cells of 20 units, 4 apart, radius
  4.5, in the 108 canvas; the ring as in Health (centre 54, radius 18.5, width 10.5). Colours are
  roles (track, sage, plum, terracotta, text, muted) with day / night values; the generator also
  writes `values{,-night}/mark_colors.xml`, so colors.xml holds no mark colours. On ink in the
  launcher, day / night in the app and the splash, not tinted; alpha-only layers fade the track to
  35 % and the muted colour to 55 %. Before that (0.1.0) the mark was an open ring with a 72° gap
  and a thick arrow. Wordmark "SEIDL STORE" from Health's generator (`tool/render_wordmark.py`).
- No library beyond AndroidX: `org.json`, `HttpURLConnection`, WorkManager. No icon library: the
  few icons are drawn in `SeidlIcons.kt`.

## Repository

See README.md. The app's architecture: `StoreRepository` is the one state holder (catalogue rows,
installed versions, download / install progress); the UI (`StoreViewModel`) and the background
`UpdateWorker` both go through it. `Installer` writes a `PackageInstaller` session; the system
answers through `InstallReceiver` → `InstallEvents` (a deferred per session, and a listener that
refreshes the repository, also after a process restart).

## Commands

```bash
. ~/development/android-env.sh
./gradlew assembleDebug testDebugUnitTest --console=plain
python3 -I tool/publish.py store --dry-run        # build, sign, verify the Store itself
python3 -I tool/check_catalog.py
```

## Other Seidl repos

`../SeidlMinimalisticHealth`, `../SeidlHabits`, `../SeidlGames`, `../SeidlClock`: read only, never
edit them from here; other sessions work there. Their sessions publish through `tool/publish.py`
and may add or edit their own `catalog/apps/<id>.json`.

## Machine rules (this 31 GB machine has crashed from running out of memory)

- Only one Gradle run at a time on the machine (check `pgrep -fa GradleDaemon` for a busy one);
  never `./gradlew --stop`. `tool/publish.py` runs the app's Gradle: the same rule.
- Emulators: at most 2 on the whole machine (`pgrep -fc qemu-system` < 2, at least 6 GB free),
  `-memory 3072 -no-window`, ports 5590–5594, AVD names starting with `store-`; kill it after each
  test pass; never touch other sessions' emulators.
- Never install on a physical phone unless the owner says so.
- The Seidl key's passwords (`keystore.properties`, SeidlGames' `android/key.properties`,
  `$SEIDL_KS_PASS`): never read, print, paste or copy them, not into chat, the hub, docs or
  memory. The tools read the file themselves; if a publish needs the password and the file is
  unfilled, stop and report the command for the owner.
- The owner follows through the hub chat: questions and file paths go into the final report.
