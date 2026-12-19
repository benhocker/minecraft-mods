#!/usr/bin/env python3
"""Install third-party Fabric mods from Modrinth into a Minecraft mods folder.

    python3 tools/modrinth.py MODS_DIR MC_VERSION LIST_FILE

For each project slug in LIST_FILE, picks the newest release (never beta/alpha) built for
MC_VERSION and Fabric, downloads its primary jar from Modrinth's CDN, checks the SHA-512 that
Modrinth lists, and replaces any copy this script installed before. Standard library only,
so it runs on the system python3 of macOS and Ubuntu.
"""
from __future__ import annotations

import hashlib
import json
import sys
import urllib.parse
import urllib.request
from pathlib import Path

API = "https://api.modrinth.com/v2"
USER_AGENT = "minecraft-mods-install/1.0 (github.com/benhocker/minecraft-mods)"
ALLOWED_HOSTS = ("cdn.modrinth.com",)


def _get(url: str, opener=None) -> bytes:
    opener = opener or (lambda u: urllib.request.urlopen(
        urllib.request.Request(u, headers={"User-Agent": USER_AGENT}), timeout=60))
    with opener(url) as r:
        return r.read()


def read_list(path: Path) -> list[str]:
    slugs = []
    for line in path.read_text().splitlines():
        line = line.split("#", 1)[0].strip()
        if line:
            slugs.append(line)
    return slugs


def pick_version(slug: str, mc_version: str, opener=None) -> dict:
    q = urllib.parse.urlencode({"game_versions": json.dumps([mc_version]),
                                "loaders": json.dumps(["fabric"])})
    versions = json.loads(_get(f"{API}/project/{slug}/version?{q}", opener))
    releases = [v for v in versions if v.get("version_type") == "release"]
    if not releases:
        raise RuntimeError(f"{slug}: no release for Minecraft {mc_version} on Fabric yet")
    releases.sort(key=lambda v: v.get("date_published", ""), reverse=True)
    return releases[0]


def primary_file(version: dict) -> dict:
    files = version.get("files", [])
    f = next((f for f in files if f.get("primary")), files[0] if files else None)
    if not f:
        raise RuntimeError(f"{version.get('name')}: no files")
    host = urllib.parse.urlparse(f["url"]).hostname
    if host not in ALLOWED_HOSTS or "/" in f["filename"] or not f["filename"].endswith(".jar"):
        raise RuntimeError(f"unexpected download {f['url']!r} / {f['filename']!r}")
    return f


def install(slug: str, mods: Path, mc_version: str, opener=None, log=print) -> Path:
    version = pick_version(slug, mc_version, opener)
    f = primary_file(version)
    dest = mods / f["filename"]
    marker = mods / f".modrinth-{slug}"  # remembers which file we installed, to replace it later
    want = f["hashes"]["sha512"]
    if dest.is_file() and hashlib.sha512(dest.read_bytes()).hexdigest() == want:
        log(f"{slug}: {f['filename']} already installed")
    else:
        log(f"{slug}: downloading {f['filename']} ({version.get('version_number')})")
        data = _get(f["url"], opener)
        if hashlib.sha512(data).hexdigest() != want:
            raise RuntimeError(f"{slug}: {f['filename']} failed its SHA-512 check; not installed")
        tmp = dest.with_name(dest.name + ".part")
        tmp.write_bytes(data)
        tmp.replace(dest)
    if marker.is_file():
        old = marker.read_text().strip()
        if old and old != dest.name and "/" not in old and (mods / old).is_file():
            (mods / old).unlink()
            log(f"{slug}: removed old {old}")
    marker.write_text(dest.name + "\n")
    return dest


def main(argv: list[str]) -> int:
    if len(argv) != 4:
        print(__doc__, file=sys.stderr)
        return 2
    mods, mc_version, list_file = Path(argv[1]), argv[2], Path(argv[3])
    mods.mkdir(parents=True, exist_ok=True)
    failed = 0
    for slug in read_list(list_file):
        try:
            install(slug, mods, mc_version)
        except Exception as e:  # keep going so one missing mod doesn't block the rest
            print(f"Warning: {e}", file=sys.stderr)
            failed += 1
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
