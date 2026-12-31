"""Check a signed PineCue release against its independently saved public certificate fingerprint."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys


def require(ok, message):
    if not ok:
        raise ValueError(message)


def inspect_apk(apk, package, build_tools):
    def run(tool, *args):
        command = str(build_tools / tool) if build_tools else tool
        return subprocess.run([command, *args, str(apk)], text=True,
                              capture_output=True, check=True).stdout

    info = run("aapt", "dump", "badging")
    record = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", info, re.M)
    require(record, "找不到安装包版本")
    actual, code, version = record.groups()
    require("application-debuggable" not in info, "禁止分发可调试包")
    require(actual != "cn.songge.prompt.probe", "当前仍是内部测试包名")
    require(actual == package, f"包名不匹配，实际为 {actual}")
    permissions = set(re.findall(r"^uses-permission[^:]*: name='([^']+)'",
                                 run("aapt", "dump", "permissions"), re.M))
    expected = {"android.permission." + name for name in (
        "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_MICROPHONE", "RECORD_AUDIO", "SYSTEM_ALERT_WINDOW")}
    require(permissions == expected, f"权限变化，需复核 {sorted(permissions ^ expected)}")
    run("zipalign", "-c", "-P", "16", "4")
    return actual, code, version


def check(apk, package, fingerprint, build_tools):
    actual, code, version = inspect_apk(apk, package, build_tools)
    signer = str(build_tools / "apksigner") if build_tools else "apksigner"
    cert = subprocess.run([signer, "verify", "--print-certs", str(apk)], text=True,
                          capture_output=True, check=True).stdout
    require("CN=Android Debug" not in cert, "禁止分发调试签名")
    digests = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9]{64})$", cert, re.M)
    expected_digest = fingerprint.replace(":", "").strip().lower()
    require(len(digests) == 1 and digests[0].lower() == expected_digest, "签名与预先记录的证书指纹不符")
    sha = hashlib.sha256()
    with apk.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            sha.update(block)
    print(f"{actual} {version} ({code})  certificate SHA-256 {expected_digest}", file=sys.stderr)
    return f"{sha.hexdigest()}  {apk.name}"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--package", required=True)
    parser.add_argument("--cert-sha256", required=True, help="Trusted signing certificate digest, never the private key")
    parser.add_argument("--build-tools", type=Path, default=os.getenv("ANDROID_BUILD_TOOLS"))
    args = parser.parse_args()
    try:
        print(check(args.apk, args.package, args.cert_sha256, args.build_tools))
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        sys.exit(f"发布包未通过检查 · {error}")
