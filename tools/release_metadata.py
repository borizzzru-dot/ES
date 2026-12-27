"""Stage the verified APK and the manifest used by the Android updater."""

import hashlib
import json
import re
import shutil
import sys
from pathlib import Path


MAX_APK_SIZE = 60 * 1024 * 1024


def validate_version(tag, name, code):
    if not isinstance(code, int) or code < 1 or not re.fullmatch(r"\d+\.\d+\.\d+", name) or tag != f"v{name}":
        raise ValueError("The tag and Android version must match")


def apk_details(apk):
    size = apk.stat().st_size
    if not 0 < size <= MAX_APK_SIZE:
        raise ValueError("APK size is outside the updater limit")
    with apk.open("rb") as binary:
        checksum = hashlib.file_digest(binary, "sha256").hexdigest()
    return size, checksum


def prepare_release(tag):
    build_dir = Path("app/build/outputs/apk/release")
    metadata = json.loads((build_dir / "output-metadata.json").read_text(encoding="utf-8"))
    [output] = metadata["elements"]
    name = output["versionName"]
    code = output["versionCode"]
    validate_version(tag, name, code)
    if metadata["applicationId"] != "ru.borizzzru.englishquest":
        raise ValueError("Unexpected Android package")
    release = Path("release")
    release.mkdir(exist_ok=True)
    apk = release / "english-quest.apk"
    shutil.copyfile(build_dir / output["outputFile"], apk)
    size, checksum = apk_details(apk)
    manifest = {"versionCode": code, "versionName": name, "sha256": checksum, "size": size}
    (release / "update.json").write_text(json.dumps(manifest) + "\n", encoding="utf-8")


def verify_staged_release(tag):
    folder = Path(".publish")
    manifest = json.loads((folder / "update.json").read_text(encoding="utf-8"))
    validate_version(tag, manifest["versionName"], manifest["versionCode"])
    size, checksum = apk_details(folder / "english-quest.apk")
    if manifest["size"] != size or manifest["sha256"] != checksum:
        raise ValueError("Staged APK does not match update.json")


if __name__ == "__main__":
    if sys.argv[2:] == ["--staged"]:
        verify_staged_release(sys.argv[1])
    else:
        prepare_release(sys.argv[1])
