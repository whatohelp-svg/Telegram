"""Materialize the two pinned, signed CI APKs; reject mixed-up builds."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import zipfile

CONFIG = Path(".github/flygram-145-smoke-inputs.json")
WORK = Path("flygram-smoke-builds")
BASELINE_SHA = "605f764202883b65e6832292172d64aa2da1cb89"


def gh(*args, **kwargs):
    return subprocess.run(["gh", "api", *args], check=True, **kwargs)


def digest(path):
    with path.open("rb") as content:
        return hashlib.file_digest(content, "sha256").hexdigest()


def validate(path, identity, exe):
    with zipfile.ZipFile(path) as package:
        assert "lib/x86_64/libtmessages.49.so" in package.namelist(), "Missing x86_64 native library"
    badging = subprocess.check_output([exe["aapt"], "dump", "badging", str(path)], text=True)
    package_line = next((line for line in badging.splitlines() if line.startswith("package:")), "")
    fields = dict(re.findall(r"(\w+)='([^']*)'", package_line))
    package, version_code, version_name = (fields.get(k, "") for k in ("name", "versionCode", "versionName"))
    assert re.fullmatch(r"[a-zA-Z0-9_.]+", package) and version_code.isdecimal(), f"Invalid APK package metadata: {package_line!r}"
    assert version_name == identity or version_name == identity + ".0", f"Wrong version {version_name!r}"
    signing = subprocess.check_output([exe["apksigner"], "verify", "--verbose", "--print-certs", str(path)], text=True)
    certs = []
    for line in signing.splitlines():
        # Some platform SDKs prefix the scheme/version (e.g. V3.1 Signer) or
        # render the SHA-256 as colon-separated byte pairs.
        m = re.search(r"\bsigner\b.*\bcertificate\s+SHA[- ]?256(?:\s+digest)?\s*:\s*([0-9a-f:]+)", line, re.I)
        if m:
            fingerprint = m.group(1).replace(":", "").lower()
            if re.fullmatch(r"[a-f0-9]{64}", fingerprint):
                certs.append(fingerprint)
    assert certs, "APK verified, but no current signer SHA-256 was parsed. Verifier output:\n" + signing
    certs = sorted(set(certs))
    return {"package": package, "code": int(version_code), "name": version_name, "certs": certs}


def pin(item, key, expected_sha, expected_run, expected_name, expected_version, exe):
    remote_id = item["id"]
    assert isinstance(remote_id, int) and remote_id > 0
    expected_digest = item["archive_sha256"]
    assert re.fullmatch(r"[a-f0-9]{64}", expected_digest)
    repo = os.environ["GITHUB_REPOSITORY"]
    assert repo.lower() == "whatohelp-svg/telegram"
    base = f"repos/{repo}/actions/artifacts/{remote_id}"
    raw = json.loads(gh(base, capture_output=True, text=True).stdout)
    assert raw["id"] == remote_id and raw["name"] == expected_name and not raw["expired"]
    assert raw["workflow_run"]["head_sha"] == expected_sha and raw["workflow_run"]["id"] == expected_run
    assert raw["workflow_run"]["head_repository_id"] == raw["workflow_run"]["repository_id"]
    assert raw["digest"] == f"sha256:{expected_digest}"
    assert 0 < raw["size_in_bytes"] < 300_000_000
    # Store only the selected APK; never extract arbitrary paths from an artifact.
    archive, apk = WORK / (key + ".zip"), WORK / (key + ".apk")
    with archive.open("wb") as out:
        gh(base + "/zip", stdout=out)
    assert archive.stat().st_size == raw["size_in_bytes"] and digest(archive) == expected_digest, f"{key}: archive digest/size mismatch"
    with zipfile.ZipFile(archive) as z:
        entries = [entry for entry in z.infolist() if not entry.is_dir() and entry.filename.lower().endswith(".apk")]
        assert len(entries) == 1 and 0 < entries[0].file_size < 300_000_000, f"{key}: expected one APK"
        with z.open(entries[0]) as payload, apk.open("wb") as out:
            shutil.copyfileobj(payload, out)
    archive.unlink()
    result = validate(apk, expected_version, exe)
    result["apk_sha256"] = digest(apk)
    return result


def main():
    spec = json.loads(CONFIG.read_text())
    WORK.mkdir(exist_ok=True)
    versions = [d for d in (Path(os.environ["ANDROID_HOME"]) / "build-tools").iterdir() if re.fullmatch(r"\d+(?:\.\d+)+", d.name)]
    tools = max(versions, key=lambda p: tuple(map(int, p.name.split("."))))
    exe = {name: str(tools / name) for name in ("aapt", "apksigner")}
    old = pin(spec["baseline"], "baseline", BASELINE_SHA, 50454300989, "FlyGram-Android-14.4-winter-test", "14.4", exe)
    candidate = spec["candidate"]
    head_sha, run_id, artifact_name = candidate["commit"], candidate["run_id"], candidate["name"]
    assert re.fullmatch(r"[a-f0-9]{40}", head_sha), "Candidate requires an exact Git SHA"
    assert type(run_id) is int and run_id > 0, "Candidate requires an exact workflow run ID"
    assert re.fullmatch(r"FlyGram-Android-14\.5(?:-[A-Za-z0-9-]+)?", artifact_name)
    new = pin(candidate, "candidate", head_sha, run_id, artifact_name, "14.5", exe)
    assert old["package"] == new["package"], "Package ID differs; not an in-place update"
    assert old["certs"] == new["certs"], "Signing certificates differ; not an in-place update"
    assert old["code"] < new["code"], "Candidate version code must increase"
    print(json.dumps({"baseline": old, "candidate": new}, indent=2))
    (WORK / "identity").write_text("\n".join([old["package"], str(old["code"]), str(new["code"])]) + "\n")
    summary(f"- APK metadata passed: same package `{old['package']}` and signing certificate; version code `{old['code']} → {new['code']}`.")


def summary(line):
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as out:
            print(line, file=out)


if __name__ == "__main__":
    main()
