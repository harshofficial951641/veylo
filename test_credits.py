from pathlib import Path
from zipfile import ZipFile
import re
import unittest

ROOT = Path(__file__).resolve().parent


class CreditTests(unittest.TestCase):
    def test_notices(self):
        folder = ROOT / "assets/licenses"
        for original, packaged in [("LICENSE", "Apache-2.0.txt"), ("NOTICE", "NOTICE.txt")]:
            self.assertEqual((ROOT / original).read_text(encoding="utf-8"),
                             (folder / packaged).read_text(encoding="utf-8"))
        qr = (ROOT / "src/io/nayuki/qrcodegen/BitBuffer.java").read_text(encoding="utf-8")
        header = qr.split("*/", 1)[0].splitlines()[1:]
        expected = "\n".join(re.sub(r"^ \* ?", "", line) for line in header).rstrip()
        self.assertEqual(expected, (folder / "Nayuki-MIT.txt").read_text(encoding="utf-8").rstrip())

    def test_release_assets(self):
        latest = ROOT / "latest-build.txt"
        if not latest.exists() and not (ROOT / "build/Veylo.apk").exists():
            self.skipTest("No local APK build")
        apk = Path(latest.read_text().strip()) if latest.exists() else ROOT / "build/Veylo.apk"
        with ZipFile(apk) as archive:
            for name in ["licenses/Apache-2.0.txt", "licenses/NOTICE.txt",
                         "licenses/Nayuki-MIT.txt", "fonts/Inter-LICENSE.txt"]:
                self.assertEqual(archive.read("assets/" + name), (ROOT / "assets" / name).read_bytes())
            artwork = {Path(name).name for name in archive.namelist() if "/harsh_" in name}
            self.assertEqual(artwork, {"harsh_mark.png", "harsh_mark_white.png",
                                       "harsh_signature.png", "harsh_signature_white.png"})
