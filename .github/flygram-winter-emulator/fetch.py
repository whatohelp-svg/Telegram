import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import zipfile

repo = os.environ["GITHUB_REPOSITORY"]
spec = json.loads(Path(".github/flygram-winter-emulator-input.json").read_text())
assert repo.lower() == "whatohelp-svg/telegram"
artifact, digest = spec["id"], spec["archive_sha256"]
assert type(artifact) is int and artifact > 0 and re.fullmatch(r"[a-f0-9]{64}", digest)
route = f"repos/{repo}/actions/artifacts/{artifact}"
info = json.loads(subprocess.check_output(["gh", "api", route], text=True))
assert info["id"] == artifact and not info["expired"]
assert info["name"] == "FlyGram-Android-14.5-grouped-winter-status"
assert info["digest"] == "sha256:" + digest
assert info["workflow_run"]["head_sha"] == "1e60bd640c53bbcabddaa5c3e787f435cad4b60c"
assert info["workflow_run"]["id"] == 50492077780
archive = Path("winter-candidate.zip")
with archive.open("wb") as stream:
    subprocess.run(["gh", "api", route + "/zip"], check=True, stdout=stream)
with archive.open("rb") as stream:
    assert hashlib.file_digest(stream, "sha256").hexdigest() == digest
with zipfile.ZipFile(archive) as z:
    apk = z.read("FlyGram-Android-14.5-grouped-winter-status.apk")
Path("winter-candidate.apk").write_bytes(apk)
print("Verified exact archive and APK; APK SHA256", hashlib.sha256(apk).hexdigest())
