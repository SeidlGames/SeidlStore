# Seidl Store: how an app reaches the people

This is the publishing workflow for every Seidl app (Seidl Games, Habits, Health, Clock, and the
Store itself). It is written for people **and for the agents (Claude sessions) that work in the
app repositories**: an agent that has finished a version of an app reads this file and publishes
it with one command. Nothing here needs Google Play.

## The short version, for an app session

Paste this to the session of an app (Habits, Health, Clock, Games) when it should publish:

> **Publishing to the Seidl Store (read once, then follow).** The Seidl apps reach the owner's
> phones through our own store, not Google Play. Everything about publishing lives in the Store
> repository, `/home/thomas/Desktop/Private Repos/SeidlStore` (its WORKFLOW.md has the long
> version; this is enough).
>
> **Where the key comes from: you never handle one.** One signing key serves every Seidl app,
> `~/keys/seidlgames-upload.jks`, alias `upload`. Its password is in
> `SeidlStore/keystore.properties`, which only `tool/publish.py` and the Store's Gradle read; the
> script signs your APK itself and needs no input. Rules: never read, print, grep, copy or paste
> `keystore.properties`, `key.properties`, the `.jks` or any password, not into chat, the hub, a
> commit, a document, a log or your memory; never ask the owner for the password; never create
> a key or copy one into your repository; never sign with another key (the Store rejects a
> different certificate, and the phones would refuse the update). Seidl Games differs only in
> mechanics: its Flutter build signs itself through the existing `android/key.properties`, which
> also stays untouched and uncommitted.
>
> **How to publish, and how to update later (the same steps every time):**
>
> 1. In your repository raise `versionCode` by 1 and set the new `versionName` (Gradle:
>    `app/build.gradle.kts`; Flutter: `pubspec.yaml`, `version: 1.3.0+13`). Commit.
> 2. One Gradle at a time on this machine: `pgrep -fa GradleDaemon` must show no busy build.
> 3. Dry run, then the real run:
>    `cd "/home/thomas/Desktop/Private Repos/SeidlStore" && python3 -I tool/publish.py <id> --dry-run`
>    `cd "/home/thomas/Desktop/Private Repos/SeidlStore" && python3 -I tool/publish.py <id> --notes-en "What changed, one or two sentences." --notes-de "Was sich geändert hat, ein oder zwei Sätze."`
>    `<id>` is `habits`, `health`, `clock` or `games`. The script builds your release APK in your
>    repository, signs it, checks the certificate against `catalog/signer.txt`, requires a
>    `versionCode` above the catalogue's, uploads the APK as the GitHub release `<id>-v<version>`
>    of `SeidlGames/SeidlStore`, and commits and pushes the catalogue.
> 4. Done when it prints `Published.` and the release URL, and
>    `python3 -I tool/check_catalog.py` passes. Report the version, the release URL and the SHA-256.
> 5. If it stops, read its message. "not above the catalogue's": raise `versionCode`. Anything
>    about signing, the certificate or a password: do not work around it, report the exact
>    message to the owner. Never run apksigner, keytool or `gh release` yourself, never edit
>    `catalog/apps.json` by hand, never reuse a release tag.
>
> **After publishing:** phones see the new version within about five minutes; the Store installs
> it at its next six-hourly check or when opened, without a dialog for apps the Store installed.
> A debug build on the phone (`eu.seidl.<app>.debug`) is a different app the Store cannot update.
>
> **Yours in the Store repository:** only `catalog/apps/<id>.json` (name, summary, build recipe).
> Do not change the Store's code, `tool/publish.py` or anything else there. Optional: the startup
> update banner, a drop-in from `SeidlStore/sdk/` (`android/SeidlStoreUpdate.kt` or
> `flutter/seidl_store_update.dart`).

## How it fits together

```
 app repository ──(1) raise version──▶ tool/publish.py ──(2) build, sign, verify──▶ release APK
                                              │
                                              ├──(3) gh release create ──▶ github.com/SeidlGames/SeidlStore/releases/<id>-v<version>
                                              │
                                              └──(4) catalog/apps.json ──▶ commit, push main
                                                                                 │
   phone: Seidl Store ◀──(5) reads raw.githubusercontent.com/SeidlGames/SeidlStore/main/catalog/apps.json
          │
          ├── every 6 h in the background, and when opened
          ├── downloads the APK, checks SHA-256, package, version and the Seidl signing certificate
          └── PackageInstaller: updates without a dialog (apps the Store installed), else asks once
```

- **One GitHub repository, `SeidlGames/SeidlStore`, public.** It holds the Store's source, the
  catalogue (`catalog/apps.json` on `main`), and every app's APKs as release assets. Public, so a
  phone can download without a token; the app repositories themselves stay private.
- **One key.** Every APK is signed with the Seidl key `~/keys/seidlgames-upload.jks` (alias
  `upload`, the same key Seidl Games uses). The Store installs nothing that carries another
  certificate, and Android refuses an update whose signature differs from the installed app.
  Back the key up: if it is lost, no installed app can ever be updated again.
- **One catalogue.** `catalog/apps.json` lists each published app with its version, size, SHA-256,
  download URL and notes. The Store compares its `versionCode` with what the phone has.

## Publishing a new version (the agent's checklist)

Done in the app's own repository first, then from the Store repository.

1. **Raise the version** in the app repository, both numbers, and commit:
   - Gradle apps (`app/build.gradle.kts`): `versionCode` **+1** (any higher integer), `versionName`
     to the new semantic version (`1.3.0`).
   - Flutter (Seidl Games, `pubspec.yaml`): `version: 1.3.0+13` (name + code).
   `publish.py` refuses an APK whose `versionCode` is not above the catalogue's.
2. **Make sure nothing else runs Gradle on this machine** (one Gradle run at a time, see the
   machine rules in each repository's CLAUDE.md). `publish.py` runs the app's own `./gradlew`
   (or `flutter build apk`).
3. **Publish**, from the Store repository:

   ```bash
   cd "/home/thomas/Desktop/Private Repos/SeidlStore"
   python3 -I tool/publish.py habits --notes-en "Two panes on the inner screen." --notes-de "Zwei Spalten auf dem Innendisplay."
   ```

   `habits` is the id: `catalog/apps/habits.json`. Ids today: `store`, `habits`, `health`,
   `clock`, `games`. The notes are "What's new" in the Store and the release text on GitHub; keep
   them to one or two sentences each, both languages.

   An APK that comes out of the build unsigned (every Gradle app without a `keystore.properties`;
   Seidl Games' Flutter build signs through `android/key.properties`) is signed by `publish.py`
   with the Seidl key. The password comes from `$SEIDL_KS_PASS`, else from `keystore.properties`
   in the Store repository (gitignored, prepared with placeholders, the owner fills in the
   passwords once; a file still holding the placeholders counts as absent), else from the app
   repository's `keystore.properties` or `android/key.properties`; with none of those
   **apksigner asks for it**, which an agent cannot answer: the run stops with a message, and the
   agent reports "ready to publish, please run: <the command>" in its final report (the hub
   relays it to the owner). The rules for the key and its passwords: "Secrets" below.
4. **Check the output.** The script prints the catalogue entry, `SHA-256` and `signer`, then
   `Published.` and the release URL. Within about five minutes (GitHub's raw-file cache) the
   phones see the new version; with "Install updates by themselves" on, the Store installs it at
   its next six-hourly check, otherwise it shows a notification. Opening the Store checks at once.
5. **Report**: the version, the release URL, and the SHA-256, in the final report (the hub relays).

Try it first with `--dry-run`: steps 1 to 4 of the script (build, inspect, sign, verify) and the
entry it would write, nothing uploaded or committed. `--skip-build` reuses the APK the last build
left; `--apk FILE` publishes a given file (it is still inspected, signed if needed, and verified).

### What `publish.py` does, and what to do when a step fails

| Step | Does | If it fails |
|---|---|---|
| build | `./gradlew assembleRelease` (or `flutter build apk --release --target-platform android-arm64`) in the app repository | fix the build there; `--skip-build` once it passed |
| inspect | `aapt2 dump badging`: package, versionCode, versionName, minSdk | "the APK is X, the entry says Y": the `package` in `catalog/apps/<id>.json` or the app's `applicationId` is wrong |
| sign | unsigned APK → `zipalign`, `apksigner sign` with the Seidl key; signed APK → kept | wrong password: run again; "key not found": restore `~/keys/seidlgames-upload.jks` |
| verify | certificate SHA-256 == `catalog/signer.txt`; versionCode above the catalogue's | "signed with A, the Seidl key is B": the app's `keystore.properties` names another key. Never publish it: phones could not update. "versionCode N is not above": raise it (step 1) |
| upload | checks that GitHub's `main` has nothing this checkout lacks, then `gh release create <id>-v<versionName>` with the APK | "main has commits this checkout does not": `git pull --rebase` first, nothing was uploaded yet. "release exists": raise the version. `--force` only replaces the asset of the same tag (avoid: phones that already downloaded it keep the old file) |
| catalogue | upserts the entry, sets `updated` and `signer`, `git commit`, `git push origin HEAD:main` | push rejected: the release and the local catalogue commit are done, so only `git pull --rebase && git push origin HEAD:main` in the Store repository is left. Stopped between upload and commit: the same command with `--apk dist/<the file>` goes on where it stopped |

After every publish, `python3 -I tool/check_catalog.py` passes (CI runs it on each push).

## A new app

1. Give it a package `eu.seidl.<name>`, `minSdk 33`, Compose, the Seidl look (copy the theme
   from Seidl Health or this repository: `ui/theme/`). Sign releases with the Seidl key.
2. In this repository, add `catalog/apps/<id>.json`:

   ```json
   {
     "id": "clock",
     "package": "eu.seidl.clock",
     "name": "Seidl Clock",
     "summary": {"en": "One line, English.", "de": "Eine Zeile, Deutsch."},
     "repo": "../SeidlClock",
     "build": {"type": "gradle", "task": "assembleRelease", "apk": "app/build/outputs/apk/release/*.apk"}
   }
   ```

   `repo` is relative to this repository. Flutter: `"build": {"type": "flutter", "args": [...],
   "apk": "build/app/outputs/flutter-apk/app-release.apk"}`. An optional `"icon"` is a URL to a
   PNG (192 px) the Store shows before the app is installed (after that it shows the real icon).
3. Publish the app (checklist above). The first install on a phone asks the user once (the
   Android install dialog); every later update goes through without a dialog. The Store needs no
   change: it sees every app with a launcher icon (its manifest's `<queries>`); naming the new
   package there as well is tidy, not required.
4. Optional: the update banner inside the app (below).

## The catalogue (schema 1)

`catalog/apps.json`, written by `publish.py`, read by the Store and by the apps' update banners.

```json
{
  "schema": 1,
  "updated": "2026-12-13T12:00:00Z",
  "signer": "<SHA-256 of the Seidl signing certificate, 64 hex digits>",
  "apps": [
    {
      "id": "habits",
      "package": "eu.seidl.habits",
      "name": "Seidl Habits",
      "summary": {"en": "...", "de": "..."},
      "versionName": "1.3.0",
      "versionCode": 13,
      "minSdk": 33,
      "size": 4202606,
      "sha256": "<SHA-256 of the APK, 64 hex digits>",
      "url": "https://github.com/SeidlGames/SeidlStore/releases/download/habits-v1.3.0/SeidlHabits-1.3.0-13.apk",
      "released": "2026-12-13",
      "changelog": {"en": "...", "de": "..."},
      "icon": "optional URL"
    }
  ]
}
```

Rules: `versionCode` strictly increases per package; the release tag is `<id>-v<versionName>`
and is never reused for another file; the asset is `<Name>-<versionName>-<versionCode>.apk`;
`url` always points at a release asset of this repository; `summary` and `changelog` map
language codes to one or two sentences. A change of the schema raises `schema` and the Store's
parser together (the Store refuses a schema it does not know, so old Stores do not misread it).

## The Store on the phone

- **First install:** download `SeidlStore-<version>-<code>.apk` from
  https://github.com/SeidlGames/SeidlStore/releases (tag `store-v…`) and open it. Android asks to
  allow installs from the browser once, then the Store asks for "Install unknown apps" for itself
  (Settings in the Store has the button) and, once, for notifications.
- **Samsung phones:** One UI's Automatische Sperre (Auto Blocker) lets only the Galaxy Store and
  Google Play install apps and blocks the Store too, installs and updates alike; there is no
  exception list. The owner's phone is one. The Store recognises the block, says so (banner, row,
  notification, a Settings line) and stops trying in the background until an install works
  again. For silent updates the Sperre has to be off, with its 30-minute re-activation off.
- **Updates:** every six hours on a network (WorkManager) and whenever the Store is opened. With
  **Install updates by themselves** (default on) the Store installs what is new without a dialog;
  that works for apps the Store installed itself (Android's rule). An install Android wants
  confirmed comes as a notification; a tap finishes it.
- **The Store updates itself** the same way; its process ends when the update lands.
- **Apps installed another way** (a debug build over adb, Google Play) have another signature or
  package name. The Store cannot update those; Android refuses. Uninstall them, then install from
  the Store. The debug builds have their own ids (`eu.seidl.health.debug`, `eu.seidl.clock.debug`,
  `dev.seidl.seidlhabbits`), so both can live side by side while data is carried over.

## The update banner in an app ("update init")

Each app can show one quiet line at startup when the catalogue has a newer version, which opens
its page in the Store (`seidlstore://app/<package>`), or the Store's release page when the Store
is not installed. Drop-in files, no dependency beyond what the apps already have:

- Android / Compose: `sdk/android/SeidlStoreUpdate.kt` (copy into the app, change the package
  line; call `SeidlStoreUpdate.check(context)` once at start and show `SeidlStoreUpdateBanner`).
  It reads the catalogue at most every six hours and caches the answer.
- Flutter: `sdk/flutter/seidl_store_update.dart` (`SeidlStoreUpdate.check(package:, installedVersionCode:)`;
  open `update.storeUri`, falling back to `update.releasesUri`, with `url_launcher`).

The banner is optional: the Store finds updates on its own. It is for the moment someone opens
an app and should know there is a newer one.

## Google's developer verification (read before 2027)

Google is rolling out a rule that apps on certified Android phones must come from verified
developers, even outside Google Play (started in a few countries in September 2026, planned
globally for 2027). When it reaches Austria, the Seidl package names and the signing certificate
have to be registered in Google's Android Developer Console once; nothing in this workflow
changes. Check the current state before relying on new installs in 2027.

## Secrets: the key and its passwords

The Seidl key is the identity of every Seidl app on every phone: Android accepts an update only
from the same certificate. There is no second copy of it anywhere but the owner's backup.

- **Where they are, and nowhere else.** The key: `~/keys/seidlgames-upload.jks` (folder mode 700,
  file 600). Its passwords: `SeidlStore/keystore.properties` (mode 600) and, for the Flutter
  build, `SeidlGames/android/key.properties`. Not in any repository, chat, hub message, issue,
  document, log, screenshot, agent memory or build output.
- **What refuses a leak.** Every Seidl repository ignores `keystore.properties` and `*.jks`
  (checked 13 December 2026; Seidl Games ignores `android/key.properties`). In this repository
  `tool/check_secrets.sh` fails on a key-like file name (`keystore.properties`,
  `key.properties`, `.jks`, `.keystore`, `.p12`, `.pem`, …) and on a line that sets
  `storePassword`, `keyPassword` or `SEIDL_KS_PASS` outside a `*.example` template. It runs as
  the pre-commit hook of this clone (`git config core.hooksPath tool/hooks`, set once per clone)
  and as the first step of the Catalogue workflow on every push and pull request.
- **How the tools handle them.** `publish.py` adds only `catalog/apps.json` and
  `catalog/signer.txt` to git, never the whole tree. It hands the password to apksigner through
  the environment (`--ks-pass env:…`), never on the command line, and prints the file's path,
  never a value. Gradle reads `keystore.properties` and prints nothing. A file still holding the
  `THE_…` placeholders is treated as absent by both.
- **For agents.** Never `cat`, `grep` or open `keystore.properties`, `key.properties` or the
  key, never `echo` the environment variables, never copy them anywhere, never type a password
  into a prompt. When a publish needs the password and the file is not filled in, stop and
  report the command for the owner.
- **For the owner.** Keep an offline backup of `~/keys/seidlgames-upload.jks` and its passwords
  (an encrypted USB stick, a password manager), not in a repository or a synced folder. Losing
  the key means no more updates for the installed apps: each would have to be uninstalled and
  installed again from a new key. The password alone is useless without the key file; the key
  file alone is useless without the password.

## Who does what

| Where | Who | What |
|---|---|---|
| app repository | that app's session | the app, its version numbers, its `keystore.properties` |
| `catalog/apps/<id>.json` | the app's session (a small PR or commit here) | name, summary, build recipe |
| `tool/publish.py`, the Store app, `catalog/apps.json` | the Store session; `apps.json` only through `publish.py` | the Store and the machinery |
| GitHub repository, the signing key, the phones | the owner | creating the repository, keeping the key, allowing installs |

The owner follows everything through the hub chat: questions, APK paths and release links go into
the final report of the session that did the work.
