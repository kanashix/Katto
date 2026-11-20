#!/usr/bin/env python3
"""Obtain unmodified Satoshi files directly from the official Fontshare archive."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import urllib.request
import zipfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--android", action="store_true", help="Copy original static TTFs to Android res/font too")
    parser.add_argument("--cloud", action="store_true", help="Copy the original variable WOFF2 to the Connect gateway")
    options = parser.parse_args()
    directory = Path(__file__).resolve().parent
    manifest = json.loads((directory / "source.json").read_text())
    with urllib.request.urlopen(manifest["source"], timeout=30) as response:
        archive_bytes = response.read(10 * 1024 * 1024 + 1)
    if len(archive_bytes) > 10 * 1024 * 1024:
        raise SystemExit("Official archive exceeded the download limit; no files were installed.")
    archive = zipfile.ZipFile(io.BytesIO(archive_bytes))
    verified = {}
    for item in manifest["files"]:
        content = archive.read("Satoshi_Complete/Fonts/WEB/fonts/" + item["file"])
        if hashlib.sha256(content).hexdigest() != item["sha256"]:
            raise SystemExit("Official font changed: review license and manifest before updating assets.")
        verified[item["file"]] = content
    current_license = archive.read("Satoshi_Complete/License/FFL.txt")
    if current_license != (directory / "FONT-LICENSE.txt").read_bytes():
        raise SystemExit("Official license changed: review it before installing fonts.")
    for name, content in verified.items():
        (directory / name).write_bytes(content)
    if options.android:
        android = directory.parents[2] / "app/src/main/res/font"
        android.mkdir(parents=True, exist_ok=True)
        for name, content in verified.items():
            if name.endswith(".ttf"):
                (android / name.lower().replace("-", "_")).write_bytes(content)
    if options.cloud:
        cloud = directory.parents[2] / "cloud/public"
        cloud.mkdir(parents=True, exist_ok=True)
        (cloud / "Satoshi-Variable.woff2").write_bytes(verified["Satoshi-Variable.woff2"])
    print("Satoshi originals verified and installed locally. Font binaries must remain outside Git.")


if __name__ == "__main__":
    main()
