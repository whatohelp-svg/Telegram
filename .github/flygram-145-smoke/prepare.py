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
BASELINE_SHA = "63199634c749e045c0b92020c7e7c26fafd1995b"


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
    assert certs, "APK verified, but no signer SHA-256 was parsed by the approved Android SDK parser."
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
    old = pin(spec["baseline"], "baseline", BASELINE_SHA, 50474928929, "FlyGram-Android-14.5-native-admin-paired", "14.5", exe)
    candidate = spec["candidate"]
    head_sha, run_id, artifact_name = candidate["commit"], candidate["run_id"], candidate["name"]
    assert re.fullmatch(r"[a-f0-9]{40}", head_sha), "Candidate requires an exact Git SHA"
    assert type(run_id) is int and run_id > 0, "Candidate requires an exact workflow run ID"
    assert re.fullmatch(r"FlyGram-Android-14\.5(?:-[A-Za-z0-9-]+)?", artifact_name)
    new = pin(candidate, "candidate", head_sha, run_id, artifact_name, "14.5", exe)
    inspect_grouped_resources(WORK / "candidate.apk", exe["aapt"])
    same_package = old["package"] == new["package"]
    same_signers = old["certs"] == new["certs"]
    version_ok = old["code"] <= new["code"]
    eligible = same_package and same_signers and version_ok
    print(f"Baseline package/versionCode: {old['package']}/{old['code']}. Candidate: {new['package']}/{new['code']}.")
    print(f"Signer counts: baseline={len(old['certs'])}, candidate={len(new['certs'])}. Matcher: {'same' if same_signers else 'different'}.")
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as out:
        print("eligible=" + str(eligible).lower(), file=out)
    if not eligible:
        summary("- Update not verified: " + ", ".join(label for ok, label in (
            (same_package, "package mismatch"), (same_signers, "signer mismatch"), (version_ok, "candidate versionCode lower")) if not ok))
        return
    (WORK / "identity").write_text("\n".join([old["package"], str(old["code"]), str(new["code"])]) + "\n")
    summary(f"- Verified both source APKs: same package and signer set; version codes {old['code']} → {new['code']}.")


def inspect_grouped_resources(apk, aapt):
    # Static bundle check only; do not sign in or bypass the native owner gate.
    markers = (
        "FlyGramNativeAdminGroupManagement", "FlyGramNativeAdminGroupAccounts",
        "FlyGramNativeAdminGroupEconomy", "FlyGramNativeAdminGiftMarket",
    )
    values = ("Management", "Accounts", "Economy", "Gift resale market",
              "Управление", "Аккаунты", "Экономика", "Рынок подарков")
    tool = Path(aapt).with_name("aapt2")
    if not tool.is_file():
        print("Grouped resource inspection unavailable (no aapt2).")
        return
    report = subprocess.run([str(tool), "dump", "resources", str(apk)], capture_output=True, text=True, errors="replace")
    if report.returncode:
        print("Grouped resource inspection failed to dump candidate table; offline update check remains independent.")
        return
    found = sum(name in report.stdout for name in markers)
    english = sum(value in report.stdout for value in values[:4])
    russian = sum(value in report.stdout for value in values[4:])
    summary(f"- Grouped bundle resource inspection: {found}/4 keys, {english}/4 English labels, {russian}/4 Russian labels. No protected UI was opened.")


def summary(line):
    print(line)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as out:
            print(line, file=out)


if __name__ == "__main__":
    main()
