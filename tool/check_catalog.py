#!/usr/bin/env python3
"""Checks catalog/apps.json and catalog/apps/*.json: run before a commit, and in CI.

    python3 -I tool/check_catalog.py

Fails (exit 1) on: a schema other than 1, a missing field, a versionCode that is not a positive
integer, a sha256 that is not 64 hex digits, a URL that is not a release asset of the Store
repository, two entries for one package, an entry whose id has no catalog/apps/<id>.json, or a
signer that is not 64 hex digits. Standard library only.
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CATALOG = ROOT / "catalog" / "apps.json"
APPS = ROOT / "catalog" / "apps"
GITHUB_REPO = "SeidlGames/SeidlStore"

REQUIRED = ("id", "package", "name", "versionName", "versionCode", "sha256", "url")
HEX64 = re.compile(r"^[0-9a-f]{64}$")
PACKAGE = re.compile(r"^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$")


def main() -> int:
    problems: list[str] = []
    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    if catalog.get("schema") != 1:
        problems.append(f"schema is {catalog.get('schema')!r}, expected 1")
    signer = catalog.get("signer", "")
    if signer and not HEX64.match(signer):
        problems.append("signer is not 64 hex digits")
    metas = {p.stem: json.loads(p.read_text(encoding="utf-8")) for p in APPS.glob("*.json")}
    for app_id, meta in metas.items():
        for key in ("id", "package", "name", "repo", "build"):
            if key not in meta:
                problems.append(f"apps/{app_id}.json: '{key}' is missing")
        if meta.get("id") != app_id:
            problems.append(f"apps/{app_id}.json: id {meta.get('id')!r} differs from the file name")
        if not PACKAGE.match(meta.get("package", "")):
            problems.append(f"apps/{app_id}.json: package {meta.get('package')!r} is not a package name")
    seen: set[str] = set()
    for entry in catalog.get("apps", []):
        label = entry.get("id") or entry.get("package") or "?"
        for key in REQUIRED:
            if key not in entry:
                problems.append(f"{label}: '{key}' is missing")
        if entry.get("id") not in metas:
            problems.append(f"{label}: no catalog/apps/{entry.get('id')}.json")
        elif metas[entry["id"]].get("package") != entry.get("package"):
            problems.append(f"{label}: package differs from catalog/apps/{entry['id']}.json")
        code = entry.get("versionCode")
        if not isinstance(code, int) or code < 1:
            problems.append(f"{label}: versionCode {code!r} is not a positive integer")
        if not HEX64.match(str(entry.get("sha256", ""))):
            problems.append(f"{label}: sha256 is not 64 hex digits")
        url = str(entry.get("url", ""))
        if not url.startswith(f"https://github.com/{GITHUB_REPO}/releases/download/"):
            problems.append(f"{label}: url is not a release asset of {GITHUB_REPO}")
        if signer and entry.get("sha256") and not signer:
            pass
        pkg = entry.get("package", "")
        if pkg in seen:
            problems.append(f"{label}: package {pkg} appears twice")
        seen.add(pkg)
        for field in ("summary", "changelog"):
            value = entry.get(field, {})
            if not isinstance(value, dict) or any(not isinstance(v, str) for v in value.values()):
                problems.append(f"{label}: {field} must map language codes to strings")
    for p in problems:
        print("PROBLEM:", p)
    if not problems:
        print(f"catalogue OK: {len(catalog.get('apps', []))} published, {len(metas)} known apps")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
