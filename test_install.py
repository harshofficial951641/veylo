import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import install


class InstallerTests(unittest.TestCase):
    def test_refuse_ambiguous_targets(self):
        for output in ("", "tv offline", "tv unauthorized", "one device\ntwo device", "one device\ntwo offline"):
            with self.subTest(output=output), patch("install.run", return_value=output) as adb:
                with self.assertRaises(ValueError):
                    install.target("adb", None)
                adb.assert_called_once_with("adb", "devices")

    def test_refuse_unknown_serial(self):
        with patch("install.run", return_value="tv device"):
            with self.assertRaises(ValueError):
                install.target("adb", "other")

    def test_wrong_device(self):
        for features, sdk in [("android.hardware.touchscreen", "34"), ("android.software.leanback", "25")]:
            with patch("install.run", side_effect=["tv device", features, sdk]):
                with self.assertRaises(ValueError):
                    install.target("adb", "tv")

    def test_integrity(self):
        with tempfile.TemporaryDirectory() as folder, patch("install.ROOT", Path(folder)):
            apk = Path(folder) / "Veylo.apk"
            apk.write_bytes(b"test")
            apk.with_suffix(".apk.sha256").write_text(hashlib.sha256(b"test").hexdigest())
            install.verify(apk)
            apk.write_bytes(b"changed")
            with self.assertRaises(ValueError):
                install.verify(apk)

    def test_install(self):
        for action in ("ok", "check", "launch_error", "install_error", "missing"):
            replies = ["phone device\ntv device", "android.software.leanback", "31", "Test TV",
                       "Failure" if action == "install_error" else "Success",
                       "" if action == "missing" else "package:/data/app/base.apk",
                       "Error: unavailable" if action == "launch_error" else "Status: ok"]
            argv = ["install.py", "--apk", "example.apk", "--serial", "tv"]
            if action == "check":
                argv.append("--check")
            with self.subTest(action=action), patch("install.run", side_effect=replies) as adb, \
                    patch("install.verify"), patch("install.find_adb", return_value="adb"), patch("sys.argv", argv):
                if action in ("ok", "check"):
                    install.main()
                else:
                    with self.assertRaises(ValueError):
                        install.main()
                calls = [c.args for c in adb.call_args_list][1:]
                self.assertTrue(all(c[:3] == ("adb", "-s", "tv") for c in calls))
                self.assertFalse(any("uninstall" in c or "grant" in c or "disable-user" in c for c in calls))
                if action == "check":
                    self.assertEqual(len(calls), 3)
                if action == "ok":
                    self.assertEqual(calls[-1][3:], ("shell", "am", "start", "-W", "-n", install.ACTIVITY))
