"""python3 -m unittest discover -s tools -p 'test_*.py'"""
import json
import tempfile
import unittest
import zipfile
from pathlib import Path

import modtoggle as mt


def jar(path: Path, depends: dict) -> None:
    with zipfile.ZipFile(path, "w") as z:
        z.writestr("fabric.mod.json", json.dumps({"id": path.name.split("-")[0], "depends": depends}))


class ModToggleTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.mc = Path(self.tmp.name)
        mods = self.mc / "mods"
        mods.mkdir()
        jar(mods / "tallman-0.1.0.jar", {"fabric-api": "*"})
        jar(mods / "veinminer-0.1.0.jar", {"fabric-api": "*"})
        jar(mods / "lambdynamiclights-4.14.1+26.4.jar", {"fabric-lifecycle-events-v1": ">=1"})
        jar(mods / "fabric-api-0.170.0+26.4.1.jar", {})
        jar(mods / "loner-1.0.jar", {"minecraft": "*"})
        (self.mc / "config").mkdir()
        (self.mc / "config" / "tallman.json").write_text('{"enabled": true}')
        self.logs = []
        self.t = mt.Toggle(self.mc, log=self.logs.append)

    def tearDown(self):
        self.tmp.cleanup()

    def names(self):
        return sorted(p.name for p in (self.mc / "mods").iterdir())

    def test_names(self):
        self.assertEqual(mt.mod_name("fabric-api-0.170.0+26.4.1.jar"), "fabric-api")
        self.assertEqual(mt.mod_name("tallman-0.1.0.jar.disabled"), "tallman")
        self.assertEqual(mt.mod_name("lambdynamiclights-4.14.1+26.4.jar"), "lambdynamiclights")

    def test_disable_and_enable(self):
        self.assertEqual(self.t.set(["Tallman"], False), 0)
        self.assertIn("tallman-0.1.0.jar.disabled", self.names())
        self.assertFalse(mt.read_conf(self.mc / "config" / "minecraft-mods.conf")["tallman"])
        self.assertEqual((self.mc / "config" / "tallman.json").read_text(), '{"enabled": true}')
        self.t.set(["tallman"], True)
        self.assertIn("tallman-0.1.0.jar", self.names())

    def test_unknown_mod(self):
        self.assertEqual(self.t.set(["nope"], False), 1)

    def test_fabric_api_kept_while_needed(self):
        self.t.set(["fabric-api"], False)
        self.assertIn("fabric-api-0.170.0+26.4.1.jar", self.names())
        self.t.set(["tallman", "veinminer", "lambdynamiclights", "fabric-api"], False)
        self.assertIn("fabric-api-0.170.0+26.4.1.jar.disabled", self.names())
        self.t.set(["veinminer"], True)
        self.assertIn("fabric-api-0.170.0+26.4.1.jar", self.names())

    def test_reinstall_keeps_choice(self):
        self.t.set(["veinminer"], False)
        self.t.unhide()
        self.assertIn("veinminer-0.1.0.jar", self.names())
        self.t.apply()
        self.assertIn("veinminer-0.1.0.jar.disabled", self.names())

    def test_hand_edit(self):
        self.t.apply()
        conf = self.mc / "config" / "minecraft-mods.conf"
        conf.write_text(conf.read_text() + "loner = off\n")
        self.t.apply()
        self.assertIn("loner-1.0.jar.disabled", self.names())


if __name__ == "__main__":
    unittest.main()
