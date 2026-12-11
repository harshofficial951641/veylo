#!/usr/bin/env python3
"""Install or verify Veylo on one explicitly authorized Android TV."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import urllib.request

ROOT = Path(__file__).resolve().parent
PACKAGE = "com.harsh.veylo"
ACTIVITY = PACKAGE + "/.MainActivity"
VERSION = "v1.0.0-beta.1"
URL = "https://github.com/harshofficial951641/veylo/releases/download/" + VERSION + "/Veylo.apk"


def download(destination):
    with urllib.request.urlopen(URL, timeout=60) as response, destination.open("wb") as out:
        shutil.copyfileobj(response, out)


def verify(path):
    expected = (ROOT / "Veylo.apk.sha256").read_text().split()[0]
    if hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise ValueError("APK checksum mismatch. Stop and fetch this release again.")
    print("Verified Veylo.apk SHA-256.")


def find_adb():
    exe = "adb.exe" if os.name == "nt" else "adb"
    found = shutil.which("adb")
    if found:
        return found
    home = Path.home()
    roots = [os.environ.get(k) for k in ("ANDROID_HOME", "ANDROID_SDK_ROOT")]
    roots += [home / "AppData/Local/Android/Sdk", home / "Library/Android/sdk", home / "Android/Sdk", ROOT]
    for root in roots:
        if root and (Path(root) / "platform-tools" / exe).is_file():
            return str(Path(root) / "platform-tools" / exe)
    raise ValueError("ADB missing. Extract Google's platform-tools folder beside install.py. See README.")


def run(*args):
    result = subprocess.run(args, capture_output=True, text=True, timeout=120)
    output = (result.stdout + result.stderr).strip()
    if result.returncode:
        raise ValueError(output or "ADB failed. Check the connection and authorization on the TV.")
    return output


def target(adb, serial):
    rows = [line.split() for line in run(adb, "devices").splitlines()]
    devices = {row[0]: row[1] for row in rows if len(row) >= 2 and row[1] in
               ("device", "unauthorized", "offline", "recovery", "sideload", "bootloader")}
    if not devices:
        raise ValueError("No TV connected. Pair or connect using ADB, then retry. See README.")
    if not serial and len(devices) != 1:
        raise ValueError("Multiple devices. Run adb devices and pass --serial with the intended TV.")
    serial = serial or next(iter(devices))
    if devices.get(serial) != "device":
        raise ValueError("TV missing, offline or unauthorized. Approve the connection on the TV and retry.")
    prefix = (adb, "-s", serial)
    features = run(*prefix, "shell", "pm", "list", "features")
    if not any(x in features for x in ("android.software.leanback", "android.hardware.type.television")):
        raise ValueError("This device does not report Android TV support. Stopping.")
    if int(run(*prefix, "shell", "getprop", "ro.build.version.sdk")) < 26:
        raise ValueError("Veylo requires Android TV 8.0 or newer.")
    print("TV:", run(*prefix, "shell", "getprop", "ro.product.model"))
    return prefix


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", help="Exact serial from adb devices")
    parser.add_argument("--apk", type=Path, help="Use a local copy of the same signed APK")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--check", action="store_true", help="Check APK and TV without installing")
    mode.add_argument("--verify-only", action="store_true", help="Check the APK without a TV or ADB")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="veylo-") as tmp:
        apk = args.apk or Path(tmp) / "Veylo.apk"
        if not args.apk:
            download(apk)
        verify(apk)
        if args.verify_only:
            return
        prefix = target(find_adb(), args.serial)
        if args.check:
            print("Ready. No changes made to the TV.")
            return
        result = run(*prefix, "install", "-r", str(apk.resolve()))
        if "Success" not in result.splitlines():
            raise ValueError("Install failed. " + result)
        if "package:" not in run(*prefix, "shell", "pm", "path", PACKAGE):
            raise ValueError("Package missing after installation.")
        launch = run(*prefix, "shell", "am", "start", "-W", "-n", ACTIVITY)
        if "Status: ok" not in launch or "Error:" in launch:
            raise ValueError("Installed, but launch could not be verified. " + launch)
        print("Installed. Android accepted the Veylo launch. Check the TV picture and remote.")
        print("The installer did not change your default Home or grant special permissions.")


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, subprocess.TimeoutExpired) as error:
        sys.exit("Veylo: " + str(error))
