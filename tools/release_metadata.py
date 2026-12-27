"""Stage the verified APK and the manifest used by the Android updater."""

import hashlib
import json
import re
import shutil
import sys
from pathlib import Path


def prepare_release(tag):
    build_dir = Path("app/build/outputs/apk/release")
    metadata = json.loads((build_dir / "output-metadata.json").read_text(encoding="utf-8"))
    [output] = metadata["elements"]
    name = output["versionName"]
    code = output["versionCode"]
    if not re.fullmatch(r"\d+\.\d+\.\d+", name) or tag != f"v{name}" or code < 1:
        raise ValueError("The tag and Android version must match")
    if metadata["applicationId"] != "ru.borizzzru.englishquest":
        raise ValueError("Unexpected Android package")
    release = Path("release")
    release.mkdir(exist_ok=True)
    apk = release / "english-quest.apk"
    shutil.copyfile(build_dir / output["outputFile"], apk)
    size = apk.stat().st_size
    if not 0 < size <= 60 * 1024 * 1024:
        raise ValueError("APK size is outside the updater limit")
    with apk.open("rb") as binary:
        checksum = hashlib.file_digest(binary, "sha256").hexdigest()
    manifest = {"versionCode": code, "versionName": name, "sha256": checksum, "size": size}
    (release / "update.json").write_text(json.dumps(manifest) + "\n", encoding="utf-8")


if __name__ == "__main__":
    prepare_release(sys.argv[1])
