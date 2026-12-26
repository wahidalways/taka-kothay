"""Makes an APK for each kind of processor out of the one for every phone, by leaving out the others' code.

    python tools/apks.py app-release-unsigned.apk 0.9.0 out

Writes taka-kothay-0.9.0.apk, the same file, and taka-kothay-0.9.0-arm64-v8a.apk and so on. They still need signing.
Needs zipalign from build tools 35 or newer in ANDROID_HOME.
"""
import copy
import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

ABIS = {"arm64-v8a", "armeabi-v7a", "x86_64", "x86"}


def main(whole, name, out):
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    tools = Path(os.environ["ANDROID_HOME"], "build-tools/36.0.0")
    zipalign = next(p for p in (tools / "zipalign", tools / "zipalign.exe") if p.exists())
    shutil.copyfile(whole, out / f"taka-kothay-{name}.apk")
    with zipfile.ZipFile(whole) as apk:
        found = {n.split("/")[1] for n in apk.namelist() if n.startswith("lib/")}
        assert found == ABIS, f"The APK has {sorted(found)}"
        for abi in ABIS:
            loose, done = out / "loose.apk", out / f"taka-kothay-{name}-{abi}.apk"
            with zipfile.ZipFile(loose, "w") as less:
                for entry in apk.infolist():
                    if not entry.filename.startswith("lib/") or entry.filename.split("/")[1] == abi:
                        less.writestr(copy.copy(entry), apk.read(entry), compresslevel=9)  # writing moves the entry
            # Its code is read straight from the APK, so it has to start on a 16 KB page
            subprocess.run([zipalign, "-f", "-P", "16", "4", loose, done], check=True)
            subprocess.run([zipalign, "-c", "-P", "16", "4", done], check=True)
            loose.unlink()


if __name__ == "__main__":
    main(*sys.argv[1:])
