#!/usr/bin/env python3
"""Turn mods in a Minecraft mods folder on and off.

    python3 tools/modtoggle.py MC_DIR list
    python3 tools/modtoggle.py MC_DIR enable NAME...
    python3 tools/modtoggle.py MC_DIR disable NAME...
    python3 tools/modtoggle.py MC_DIR apply      # make the folder match the file
    python3 tools/modtoggle.py MC_DIR unhide     # every jar back to .jar, before an install

Which mods are on lives in MC_DIR/config/minecraft-mods.conf, one "name = on" or
"name = off" per line, so each computer keeps its own choice and you can edit it by hand.
A mod's name is its jar's file name up to the version: tallman-0.1.0.jar is "tallman".
Mods not in the file yet are added as on.

A mod that's off is renamed from NAME-x.jar to NAME-x.jar.disabled, which Fabric skips.
Mod settings (MC_DIR/config/*) are never touched. Fabric API stays on while an enabled mod
needs it, and is turned on when such a mod is enabled. Standard library only.
"""
from __future__ import annotations

import json
import re
import sys
import zipfile
from pathlib import Path

DISABLED = ".disabled"
FABRIC_API = "fabric-api"
HEADER = """\
# Which mods Minecraft loads, for minecraft-mods/tools/install.sh. on or off, one per line.
# Change with: tools/install.sh --enable NAME / --disable NAME, or edit this file and run
# tools/install.sh --list. Restart the game afterwards. Mod settings stay in config/.
"""


def mod_name(filename: str) -> str:
    """tallman-0.1.0.jar -> tallman, fabric-api-0.170.0+26.4.1.jar -> fabric-api."""
    base = filename[:-len(DISABLED)] if filename.endswith(DISABLED) else filename
    base = base[:-4] if base.endswith(".jar") else base
    m = re.match(r"^(.+?)-v?\d", base)
    return (m.group(1) if m else base).lower()


def jars(mods: Path) -> dict[str, list[Path]]:
    """Every mod jar in the folder, on or off, by name."""
    found: dict[str, list[Path]] = {}
    if mods.is_dir():
        for p in sorted(mods.iterdir()):
            if p.is_file() and (p.name.endswith(".jar") or p.name.endswith(".jar" + DISABLED)):
                found.setdefault(mod_name(p.name), []).append(p)
    return found


def needs_fabric_api(jar: Path) -> bool:
    """Does this jar's fabric.mod.json depend on Fabric API or any of its modules?"""
    try:
        with zipfile.ZipFile(jar) as z:
            meta = json.loads(z.read("fabric.mod.json").decode("utf-8"))
    except (KeyError, OSError, ValueError, zipfile.BadZipFile):
        return False
    return any(k == FABRIC_API or k.startswith("fabric-") for k in (meta.get("depends") or {}))


def read_conf(path: Path) -> dict[str, bool]:
    conf: dict[str, bool] = {}
    if path.is_file():
        for line in path.read_text().splitlines():
            line = line.split("#", 1)[0].strip()
            if "=" not in line:
                continue
            name, value = (s.strip() for s in line.split("=", 1))
            if name:
                conf[name.lower()] = value.lower() not in ("off", "false", "no", "0", "disabled")
    return conf


def write_conf(path: Path, conf: dict[str, bool]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    width = max((len(n) for n in conf), default=0)
    lines = [f"{n.ljust(width)} = {'on' if on else 'off'}" for n, on in sorted(conf.items())]
    path.write_text(HEADER + "\n".join(lines) + "\n")


def is_on(p: Path) -> bool:
    return not p.name.endswith(DISABLED)


def set_jar(p: Path, on: bool) -> None:
    if on and not is_on(p):
        target = p.with_name(p.name[:-len(DISABLED)])
        if target.exists():
            p.unlink()  # a fresh copy is already there
        else:
            p.rename(target)
    elif not on and is_on(p):
        target = p.with_name(p.name + DISABLED)
        if target.exists():
            target.unlink()
        p.rename(target)


class Toggle:
    def __init__(self, mc: Path, log=print):
        self.mods = mc / "mods"
        self.conf_path = mc / "config" / "minecraft-mods.conf"
        self.log = log

    def load(self) -> tuple[dict[str, list[Path]], dict[str, bool]]:
        found = jars(self.mods)
        conf = read_conf(self.conf_path)
        for name in found:
            conf.setdefault(name, True)
        return found, conf

    def _check_fabric_api(self, found, conf) -> None:
        """Keep Fabric API on while an enabled mod needs it."""
        if conf.get(FABRIC_API, True):
            return
        needy = sorted(n for n, ps in found.items()
                       if n != FABRIC_API and conf.get(n, True) and any(needs_fabric_api(p) for p in ps))
        if needy:
            conf[FABRIC_API] = True
            self.log(f"Kept {FABRIC_API} on: {', '.join(needy)} need{'s' if len(needy) == 1 else ''} it.")

    def apply(self, conf: dict[str, bool] | None = None) -> dict[str, bool]:
        found, loaded = self.load()
        conf = loaded if conf is None else {**loaded, **conf}
        self._check_fabric_api(found, conf)
        for name, paths in found.items():
            for p in paths:
                set_jar(p, conf.get(name, True))
        write_conf(self.conf_path, conf)
        return conf

    def set(self, names: list[str], on: bool) -> int:
        found, conf = self.load()
        unknown = [n for n in (s.lower() for s in names) if n not in found]
        if unknown:
            self.log(f"No such mod: {', '.join(unknown)}. Installed: {', '.join(sorted(found)) or 'none'}.")
            return 1
        for name in (s.lower() for s in names):
            conf[name] = on
            if on and name != FABRIC_API and not conf.get(FABRIC_API, True) \
                    and any(needs_fabric_api(p) for p in found[name]):
                conf[FABRIC_API] = True
                self.log(f"Turned {FABRIC_API} on too: {name} needs it.")
        self.apply(conf)
        self.list()
        return 0

    def list(self) -> None:
        found, conf = self.load()
        width = max((len(n) for n in found), default=0)
        self.log(f"Mods in {self.mods}:")
        for name in sorted(found):
            files = ", ".join(p.name for p in found[name])
            self.log(f"  {'on ' if conf.get(name, True) else 'off'}  {name.ljust(width)}  {files}")
        self.log(f"Settings file: {self.conf_path}")

    def unhide(self) -> None:
        for paths in jars(self.mods).values():
            for p in paths:
                set_jar(p, True)


def main(argv: list[str]) -> int:
    if len(argv) < 3 or argv[2] not in ("list", "enable", "disable", "apply", "unhide"):
        print(__doc__, file=sys.stderr)
        return 2
    t = Toggle(Path(argv[1]))
    cmd, names = argv[2], argv[3:]
    if cmd in ("enable", "disable"):
        if not names:
            print(f"Name at least one mod to {cmd}.", file=sys.stderr)
            return 2
        return t.set(names, cmd == "enable")
    if cmd == "unhide":
        t.unhide()
    elif cmd == "apply":
        t.apply()
    else:
        t.apply()
        t.list()
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
