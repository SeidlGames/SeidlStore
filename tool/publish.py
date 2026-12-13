#!/usr/bin/env python3
"""Publishes one Seidl app to the Seidl Store: build, sign, verify, upload, catalogue.

    python3 -I tool/publish.py <id> [--notes-en TEXT] [--notes-de TEXT] [--dry-run] [--apk FILE]
                                    [--skip-build] [--no-push] [--force]

<id> names catalog/apps/<id>.json, which says where the app's repository is and how it builds.
The steps, each checked before the next:

  1. build       the release APK in the app's repository (Gradle or Flutter), unless --apk or
                 --skip-build
  2. inspect     aapt2 dump badging: package, versionCode, versionName, minSdk (the APK is the
                 source of truth, not the build file)
  3. sign        an unsigned APK is zipaligned and signed with the Seidl key; the password comes
                 from $SEIDL_KS_PASS, else from keystore.properties in this repository or in the
                 app's (android/key.properties for Flutter), else apksigner asks; a signed APK is
                 left as it is
  4. verify      apksigner verify; the certificate's SHA-256 must equal catalog/signer.txt (the
                 first publish writes that file); versionCode must be above the catalogue's
  5. upload      gh release create <id>-v<versionName> in the Store repository, the APK attached
  6. catalogue   catalog/apps.json gets the entry (name, summary from the app's json, version,
                 size, sha256, url, date, notes); committed and pushed to main

--dry-run does 1 to 4 and prints the entry it would write (nothing is uploaded or committed).
Standard library only; needs gh (logged in), the Android build-tools and the app's toolchain.
WORKFLOW.md describes the whole workflow for people and agents.
"""

from __future__ import annotations

import argparse
import datetime as dt
import glob
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CATALOG = ROOT / "catalog" / "apps.json"
APPS = ROOT / "catalog" / "apps"
SIGNER_FILE = ROOT / "catalog" / "signer.txt"
DIST = ROOT / "dist"

# The one GitHub repository: the store's source, the catalogue on main, every app's APKs as
# release assets. Public, so the phone can download without a token. The same value is in
# app/build.gradle.kts (storeRepo).
GITHUB_REPO = "SeidlGames/SeidlStore"
KEYSTORE = Path.home() / "keys" / "seidlgames-upload.jks"
KEY_ALIAS = "upload"

SDK = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or Path.home() / "Android" / "Sdk")


def die(msg: str) -> None:
    print(f"ERROR: {msg}", file=sys.stderr)
    sys.exit(1)


def run(cmd: list[str], cwd: Path | None = None, capture: bool = False, env: dict | None = None) -> str:
    print("$", " ".join(str(c) for c in cmd), flush=True)
    result = subprocess.run(cmd, cwd=cwd, text=True, capture_output=capture, env=env)
    if result.returncode != 0:
        if capture:
            print(result.stdout, result.stderr, file=sys.stderr)
        die(f"command failed ({result.returncode}): {cmd[0]}")
    return result.stdout if capture else ""


def build_tool(name: str) -> Path:
    versions = sorted((SDK / "build-tools").glob("*"), key=lambda p: [int(x) if x.isdigit() else 0 for x in p.name.split(".")])
    for v in reversed(versions):
        tool = v / name
        if tool.exists():
            return tool
    die(f"{name} not found under {SDK / 'build-tools'}")
    raise AssertionError


def load_app(app_id: str) -> dict:
    path = APPS / f"{app_id}.json"
    if not path.exists():
        die(f"{path} does not exist. Known apps: {', '.join(sorted(p.stem for p in APPS.glob('*.json')))}")
    app = json.loads(path.read_text(encoding="utf-8"))
    for key in ("id", "package", "name", "repo", "build"):
        if key not in app:
            die(f"{path}: '{key}' is missing")
    if app["id"] != app_id:
        die(f"{path}: id is {app['id']!r}, expected {app_id!r}")
    return app


def load_catalog() -> dict:
    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    if catalog.get("schema") != 1:
        die(f"{CATALOG}: schema {catalog.get('schema')} is not 1")
    return catalog


def build(app: dict, repo: Path) -> Path:
    spec = app["build"]
    kind = spec.get("type", "gradle")
    env = dict(os.environ)
    env.setdefault("JAVA_HOME", str(Path.home() / "development" / "jdk-17"))
    env.setdefault("ANDROID_HOME", str(SDK))
    if kind == "gradle":
        gradlew = repo / "gradlew"
        if not gradlew.exists():
            die(f"{gradlew} not found")
        run([str(gradlew), spec.get("task", "assembleRelease"), "--console=plain"], cwd=repo, env=env)
    elif kind == "flutter":
        flutter = shutil.which("flutter", path=env.get("PATH")) or str(Path.home() / "development" / "flutter" / "bin" / "flutter")
        run([flutter, "build", "apk", *spec.get("args", ["--release"])], cwd=repo, env=env)
    else:
        die(f"unknown build type {kind!r} (gradle or flutter)")
    return find_apk(repo, spec)


def find_apk(repo: Path, spec: dict) -> Path:
    pattern = str(repo / spec.get("apk", "app/build/outputs/apk/release/*.apk"))
    matches = [Path(p) for p in glob.glob(pattern) if not p.endswith(".idsig")]
    if not matches:
        die(f"no APK matches {pattern}")
    if len(matches) > 1:
        die(f"more than one APK matches {pattern}: {', '.join(m.name for m in matches)}")
    return matches[0]


def badging(apk: Path) -> dict:
    out = run([str(build_tool("aapt2")), "dump", "badging", str(apk)], capture=True)
    m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'", out)
    if not m:
        die("aapt2 did not report the package line")
    sdk = re.search(r"minSdkVersion:'(\d+)'", out)
    label = re.search(r"application-label(?:-en)?:'([^']*)'", out)
    return {
        "package": m.group(1),
        "versionCode": int(m.group(2)),
        "versionName": m.group(3),
        "minSdk": int(sdk.group(1)) if sdk else 0,
        "label": label.group(1) if label else "",
    }


def signer_of(apk: Path) -> str | None:
    """Hex SHA-256 of the APK's signing certificate, or None when it is not signed."""
    result = subprocess.run(
        [str(build_tool("apksigner")), "verify", "--print-certs", str(apk)], text=True, capture_output=True,
    )
    if result.returncode != 0:
        return None
    # Older apksigner: "Signer #1 certificate SHA-256 digest: …"; build-tools 37:
    # "V3.0 Signer: certificate SHA-256 digest: …" (one line per scheme, same certificate).
    m = re.search(r"Signer(?: #1|:) certificate SHA-256 digest: ([0-9a-fA-F]{64})", result.stdout)
    return m.group(1).lower() if m else None


def unescape_property(value: str) -> str:
    """A java.util.Properties value: \\\\ is one backslash, \\uXXXX a character, \\n \\t \\r
    control characters, any other \\x just x. Gradle reads keystore.properties that way, so the
    same file must give apksigner the same password."""
    out: list[str] = []
    i = 0
    while i < len(value):
        c = value[i]
        if c == "\\" and i + 1 < len(value):
            n = value[i + 1]
            if n == "u" and i + 5 < len(value):
                try:
                    out.append(chr(int(value[i + 2:i + 6], 16)))
                    i += 6
                    continue
                except ValueError:
                    pass
            out.append({"n": "\n", "t": "\t", "r": "\r", "f": "\f"}.get(n, n))
            i += 2
        else:
            out.append(c)
            i += 1
    return "".join(out)


def read_properties(path: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith(("#", "!")) and "=" in line:
            k, v = line.split("=", 1)
            props[k.strip()] = unescape_property(v.strip())
    return props


def keystore_password(repo: Path) -> tuple[str, str] | None:
    """(storePassword, keyPassword) for the Seidl key, from the first place that has it:
    $SEIDL_KS_PASS (and $SEIDL_KEY_PASS, else the same), this repository's keystore.properties
    (gitignored; template keystore.properties.example; the Store's own Gradle signs with it too),
    the app repository's keystore.properties, or its android/key.properties (Flutter, Seidl Games).
    A file still holding the template's THE_… placeholders is skipped with a note. None: nobody
    here knows it, apksigner has to ask a person. The values are never printed."""
    env = os.environ.get("SEIDL_KS_PASS")
    if env:
        return env, os.environ.get("SEIDL_KEY_PASS") or env
    places = (ROOT / "keystore.properties", repo / "keystore.properties", repo / "android" / "key.properties")
    for path in dict.fromkeys(p.resolve() for p in places):  # unique, in that order (the Store is its own repo)
        if not path.is_file():
            continue
        props = read_properties(path)
        store = props.get("storePassword", "")
        if not store:
            continue
        if store.startswith("THE_"):
            print(f"note: {path} still holds the template's placeholder passwords; fill it in")
            continue
        print(f"key password: from {path}")
        key = props.get("keyPassword", "")
        return store, (key if key and not key.startswith("THE_") else store)
    return None


def sign(apk: Path, out: Path, passwords: tuple[str, str] | None) -> None:
    if not KEYSTORE.exists():
        die(f"Seidl key not found: {KEYSTORE} (restore it from the backup)")
    aligned = out.with_suffix(".aligned.apk")
    run([str(build_tool("zipalign")), "-p", "-f", "4", str(apk), str(aligned)])
    cmd = [str(build_tool("apksigner")), "sign", "--ks", str(KEYSTORE), "--ks-key-alias", KEY_ALIAS,
           "--out", str(out)]
    env = None
    if passwords:
        # Through the environment of apksigner only: never on the command line (visible in ps).
        env = {**os.environ, "SEIDL_KS_PASS": passwords[0], "SEIDL_KEY_PASS": passwords[1]}
        cmd += ["--ks-pass", "env:SEIDL_KS_PASS", "--key-pass", "env:SEIDL_KEY_PASS"]
    cmd.append(str(aligned))
    run(cmd, env=env)
    aligned.unlink(missing_ok=True)
    Path(str(out) + ".idsig").unlink(missing_ok=True)


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def release_exists(tag: str) -> bool:
    result = subprocess.run(["gh", "release", "view", tag, "--repo", GITHUB_REPO], text=True, capture_output=True)
    return result.returncode == 0


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("id", help="the app: catalog/apps/<id>.json")
    parser.add_argument("--notes-en", default="", help="what's new, English (the release and the catalogue)")
    parser.add_argument("--notes-de", default="", help="what's new, German")
    parser.add_argument("--apk", type=Path, help="use this APK instead of building")
    parser.add_argument("--skip-build", action="store_true", help="use the APK the last build left")
    parser.add_argument("--dry-run", action="store_true", help="build, sign and verify; upload and commit nothing")
    parser.add_argument("--no-push", action="store_true", help="commit the catalogue but do not push")
    parser.add_argument("--force", action="store_true", help="replace an existing release of the same version")
    args = parser.parse_args()

    app = load_app(args.id)
    catalog = load_catalog()
    repo = (ROOT / app["repo"]).resolve()
    if not repo.is_dir():
        die(f"repository not found: {repo}")

    # 1. build
    if args.apk:
        built = args.apk.resolve()
        if not built.exists():
            die(f"{built} does not exist")
    elif args.skip_build:
        built = find_apk(repo, app["build"])
    else:
        built = build(app, repo)
    print(f"APK: {built}")

    # 2. inspect
    info = badging(built)
    if info["package"] != app["package"]:
        die(f"the APK is {info['package']}, the catalogue entry says {app['package']}")
    version, code = info["versionName"], info["versionCode"]
    print(f"{app['name']} {version} ({code}), minSdk {info['minSdk']}")

    # 3. sign (if needed), into dist/
    DIST.mkdir(exist_ok=True)
    asset = DIST / f"{app['name'].replace(' ', '')}-{version}-{code}.apk"
    cert = signer_of(built)
    unsigned_dry_run = False
    same_file = built.resolve() == asset.resolve()  # --apk pointing at an earlier dist/ file
    passwords = keystore_password(repo) if cert is None else None
    if cert is None and passwords is None and not sys.stdin.isatty():
        if not args.dry_run:
            die("unsigned APK and no key password here: put keystore.properties into the Store repository "
                "(template keystore.properties.example) or run this in a terminal, where apksigner asks")
        # Nobody can type the password here: the dry run goes on with the unsigned file.
        print("unsigned: a real run signs it with the Seidl key (apksigner asks for the password)")
        if not same_file:
            shutil.copyfile(built, asset)
        unsigned_dry_run = True
    elif cert is None:
        print("unsigned: signing with the Seidl key")
        sign(built, asset, passwords)
        cert = signer_of(asset)
        if cert is None:
            die("signing produced no verifiable signature")
    elif not same_file:
        shutil.copyfile(built, asset)

    # 4. verify
    if unsigned_dry_run:
        print("signer check skipped (unsigned dry run)")
    elif SIGNER_FILE.exists() and SIGNER_FILE.read_text().strip():
        expected = SIGNER_FILE.read_text().strip().lower()
        if cert != expected:
            die(f"the APK is signed with {cert}, the Seidl key is {expected} (catalog/signer.txt). Not the same key: the phone would refuse the update.")
    else:
        print(f"first publish: recording the signer {cert} in {SIGNER_FILE.relative_to(ROOT)}")
        if not args.dry_run:
            SIGNER_FILE.write_text(cert + "\n")
    previous = next((a for a in catalog["apps"] if a["package"] == app["package"]), None)
    if previous and code <= int(previous["versionCode"]) and not args.force:
        die(f"versionCode {code} is not above the catalogue's {previous['versionCode']}: raise it in the app's build file")

    digest = sha256(asset)
    size = asset.stat().st_size
    tag = f"{app['id']}-v{version}"
    url = f"https://github.com/{GITHUB_REPO}/releases/download/{tag}/{asset.name}"
    today = dt.date.today().isoformat()

    entry = {
        "id": app["id"],
        "package": app["package"],
        "name": app["name"],
        "summary": app.get("summary", {}),
        "versionName": version,
        "versionCode": code,
        "minSdk": info["minSdk"],
        "size": size,
        "sha256": digest,
        "url": url,
        "released": today,
        "changelog": {k: v for k, v in (("en", args.notes_en), ("de", args.notes_de)) if v},
    }
    if app.get("icon"):
        entry["icon"] = app["icon"]

    print(json.dumps(entry, indent=2, ensure_ascii=False))
    print(f"SHA-256 {digest}\nsigner  {cert}")
    if args.dry_run:
        print("dry run: nothing uploaded, nothing committed.")
        return

    # 5. upload
    notes = "\n\n".join(x for x in (args.notes_en, args.notes_de) if x) or f"{app['name']} {version} ({code})."
    notes += f"\n\nSHA-256 `{digest}`"
    if release_exists(tag):
        if not args.force:
            die(f"release {tag} exists already; raise the version, or --force to replace its APK")
        run(["gh", "release", "upload", tag, str(asset), "--repo", GITHUB_REPO, "--clobber"])
    else:
        run(["gh", "release", "create", tag, str(asset), "--repo", GITHUB_REPO,
             "--title", f"{app['name']} {version}", "--notes", notes, "--latest=false"])

    # 6. catalogue
    catalog["apps"] = [a for a in catalog["apps"] if a["package"] != app["package"]] + [entry]
    catalog["apps"].sort(key=lambda a: a["id"])
    catalog["updated"] = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    catalog["signer"] = cert
    CATALOG.write_text(json.dumps(catalog, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    run(["git", "add", str(CATALOG.relative_to(ROOT)), str(SIGNER_FILE.relative_to(ROOT))], cwd=ROOT)
    run(["git", "commit", "-m", f"Catalogue: {app['name']} {version} ({code})"], cwd=ROOT)
    if args.no_push:
        print("not pushed: the phones see the new version once main is pushed.")
    else:
        run(["git", "push", "origin", "HEAD:main"], cwd=ROOT)
        print(f"Published. Phones see {app['name']} {version} within a few minutes (GitHub's raw cache).")
    print(f"Release: https://github.com/{GITHUB_REPO}/releases/tag/{tag}")


if __name__ == "__main__":
    main()
