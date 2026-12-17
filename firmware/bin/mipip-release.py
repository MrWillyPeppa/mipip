"""Lay out local Mipip builds as a release the Mipip flasher can list and flash.

The flasher reads a release the way it reads an official one: firmware-<version>.json lists the boards, and each board
has its firmware-<board>-<version>.mt.json describing the files and the partition table. Board metadata (name, picture,
hardware model) and the ESP32 OTA loader are not built here, so they come from the official release this build is based
on. A board whose partition table differs from the official one is refused, so the flasher never writes Mipip at
offsets the official layout does not use.

Usage: python bin/mipip-release.py --official 2.7.26.54e0d8d --out <dir> [env ...]
With no env, every board under .pio/build that has a manifest is taken.
"""
import argparse
import hashlib
import json
import shutil
import sys
import urllib.request
from pathlib import Path

MIRROR = "https://meshtastic.github.io"
REGISTRY_FIELDS = (
    "hwModel", "hwModelSlug", "architecture", "activelySupported", "displayName", "supportLevel", "images", "tags",
    "requiresDfu", "partitionScheme",
)
# Files the flasher never downloads
SKIPPED_SUFFIXES = (".elf", ".map", ".hex")


def fetch(url):
    with urllib.request.urlopen(url, timeout=60) as response:
        return response.read()


def md5(data):
    return hashlib.md5(data).hexdigest()


def release(build_dir, envs, official, out_root, notes):
    official_release = json.loads(fetch(f"{MIRROR}/firmware-{official}/firmware-{official}.json"))
    platforms = {t["board"]: t["platform"] for t in official_release["targets"]}

    version = None
    targets = []
    refused = []
    for env in envs:
        manifests = list((build_dir / env).glob(f"firmware-{env}-*.mt.json"))
        if len(manifests) != 1:
            refused.append((env, "no build manifest"))
            continue
        local = json.loads(manifests[0].read_text())
        if version is None:
            version = local["version"]
        elif local["version"] != version:
            refused.append((env, f"built as {local['version']}, not {version}"))
            continue
        if env not in platforms:
            refused.append((env, f"not in the official {official} release"))
            continue

        reference = json.loads(fetch(f"{MIRROR}/firmware-{official}/firmware-{env}-{official}.mt.json"))
        if local.get("part") != reference.get("part"):
            refused.append((env, "partition table differs from the official one"))
            continue

        out = out_root / f"firmware-{version}"
        out.mkdir(parents=True, exist_ok=True)
        files = []
        for entry in local["files"]:
            if entry["name"].endswith(SKIPPED_SUFFIXES):
                continue
            source = build_dir / env / entry["name"]
            if not source.exists() and entry["name"].endswith("-ota.zip"):
                # The build names it .zip; the release (and the manifest) call it -ota.zip
                source = source.with_name(entry["name"].removesuffix("-ota.zip") + ".zip")
            data = source.read_bytes()
            if md5(data) != entry["md5"] or len(data) != entry["bytes"]:
                raise SystemExit(f"{env}: {entry['name']} does not match its build manifest")
            shutil.copyfile(source, out / entry["name"])
            files.append(entry)
        # The OTA loader is its own project, shipped unchanged by every release
        for entry in reference["files"]:
            if entry.get("part_name") == "app1":
                data = fetch(f"{MIRROR}/firmware-{official}/{entry['name']}")
                if md5(data) != entry["md5"]:
                    raise SystemExit(f"{env}: downloaded {entry['name']} does not match the official manifest")
                (out / entry["name"]).write_bytes(data)
                files.append(entry)

        manifest = {key: local[key] for key in ("version", "build_epoch", "platformioTarget", "mcu", "has_mui", "has_inkhud", "part") if key in local}
        manifest["repo"] = "mipip"
        manifest["files"] = files
        manifest.update({key: reference[key] for key in REGISTRY_FIELDS if key in reference})
        (out / f"firmware-{env}-{version}.mt.json").write_text(json.dumps(manifest, indent=2) + "\n")
        targets.append({"board": env, "platform": platforms[env]})
        print(f"ok      {env}")

    for env, reason in refused:
        print(f"refused {env}: {reason}")
    if not targets:
        raise SystemExit("no board to release")

    out = out_root / f"firmware-{version}"
    (out / f"firmware-{version}.json").write_text(json.dumps({"version": version, "targets": targets}, indent=2) + "\n")
    if notes:
        shutil.copyfile(notes, out / "release_notes.md")

    index_path = out_root / "index.json"
    index = json.loads(index_path.read_text()) if index_path.exists() else {"releases": []}
    entry = {"id": f"v{version}", "title": f"Mipip {version} Alfa"}
    index["releases"] = [entry] + [r for r in index["releases"] if r["id"] != entry["id"]]
    index_path.write_text(json.dumps(index, indent=2) + "\n")
    return refused


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--official", required=True, help="official release this build is based on, e.g. 2.7.26.54e0d8d")
    parser.add_argument("--out", required=True, type=Path, help="folder the flasher serves as /mipip-firmware")
    parser.add_argument("--notes", type=Path, help="release notes in Markdown")
    parser.add_argument("--build-dir", type=Path, default=Path(".pio/build"))
    parser.add_argument("envs", nargs="*")
    args = parser.parse_args()

    envs = args.envs or sorted(p.parent.name for p in args.build_dir.glob("*/firmware-*.mt.json"))
    refused = release(args.build_dir, envs, args.official, args.out, args.notes)
    sys.exit(1 if refused else 0)


if __name__ == "__main__":
    main()
