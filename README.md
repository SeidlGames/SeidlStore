# Seidl Store

The store for the Seidl apps (Seidl Games, Habits, Health, Clock): an Android app that lists
them, installs them and keeps them current, outside Google Play. No account, no ads, no tracking.
Paper and ink, Figtree, the Seidl mark: the same look as the apps.

<img src="docs/brand/seidl_store_mark.svg" width="56" alt=""> <img src="docs/brand/wordmark/seidl_store_light.svg" height="18" alt="SEIDL STORE">

- **Catalogue:** [`catalog/apps.json`](catalog/apps.json), read by the phones from this
  repository's `main`.
- **APKs:** the [releases](../../releases) of this repository, one tag per app version
  (`habits-v1.3.0`).
- **Publishing:** `python3 -I tool/publish.py <id>`; the whole workflow, for people and agents,
  is in [WORKFLOW.md](WORKFLOW.md).
- **Update banner for the apps:** [`sdk/`](sdk/) (Android / Compose and Flutter).

## Install the Store on a phone

1. On the phone, open the [latest Store release](../../releases/latest) and download
   `SeidlStore-<version>-<code>.apk`. Android 13 or newer.
2. Open the download. Android asks once to allow the browser (or the Files app) to install
   unknown apps; allow it and install. Play Protect may warn about an unknown developer: "Install
   anyway" (the APK is signed with the Seidl key, see `catalog/signer.txt`).
3. Open Seidl Store and allow notifications when asked. In Settings, tap "Allow installing from
   Seidl Store" and turn it on in the Android page that opens. Installs from the Store now work;
   updates of apps the Store installed run without a dialog.
4. The list shows every app in the catalogue. An app appears there once its repository has
   published a release through [WORKFLOW.md](WORKFLOW.md).

Only the Store itself needs the browser; everything else, the Store's own updates included,
comes through the Store.

**Samsung phones:** the Automatische Sperre (Auto Blocker, Settings › Security and privacy) lets
only the Galaxy Store and Google Play install apps, so it blocks the Store too, and there is no
exception list. Turn it off, and if updates should run by themselves also its switching back on
after 30 minutes. The Store says so when an install was blocked and offers the way to the setting.

## Build

The same toolchain as Seidl Health: AGP 9.5, Kotlin 2.5, Compose BOM 2026.09, compileSdk 37,
minSdk 33, JDK 17 (`~/development/android-env.sh`).

```bash
./gradlew assembleDebug           # apk/<date>_SeidlStore_debug.apk (installable next to the store)
./gradlew testDebugUnitTest       # catalogue parser tests
./gradlew assembleRelease         # signed once keystore.properties is filled in, else unsigned (publish.py signs)
python3 -I tool/render_brand.py   # the mark (launcher, splash, in-app, notification, SVGs)
python3 -I tool/render_wordmark.py
python3 -I tool/check_catalog.py
sh tool/check_secrets.sh          # no key or password in git (also the pre-commit hook and a workflow step)
```

The Seidl key and its passwords stay out of git and out of every chat: `keystore.properties`
(gitignored, mode 600, prepared with placeholders for the owner to fill in) holds them for the
tools; once per clone, `git config core.hooksPath tool/hooks` turns on the pre-commit hook that
refuses them. The rules are in [WORKFLOW.md](WORKFLOW.md), "Secrets".

## Repository

```
app/                 the Store (eu.seidl.store): Compose, Material 3 in the Seidl tokens
  data/              Catalog (apps.json), CatalogSource, InstalledApps, Downloader, StoreRepository
  install/           Installer (PackageInstaller), InstallReceiver, InstallEvents
  work/              UpdateWorker (every 6 h), UpdateNotifier
  ui/                Home, Detail, Settings, About; ui/theme the Seidl look
catalog/apps.json    the catalogue (schema 1), written by tool/publish.py only
catalog/apps/*.json  each app: name, summary, repository, build recipe
catalog/signer.txt   SHA-256 of the Seidl signing certificate (written by the first publish)
sdk/                 drop-in update check for the apps (Kotlin, Dart)
tool/publish.py      build, sign, verify, upload, catalogue
tool/check_catalog.py
tool/check_secrets.sh, tool/hooks/   refuse the key and its passwords in git (hook, workflow)
tool/render_brand.py, tool/render_wordmark.py, tool/fonts/
keystore.properties.example          template for the (gitignored) key passwords file
docs/brand/          the mark and the wordmark as SVG
WORKFLOW.md          the publishing workflow
```
