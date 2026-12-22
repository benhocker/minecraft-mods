# Ben's Minecraft mods

Fabric mods for Minecraft Java 26.4.1, one folder per mod under `mods/`. Each builds its own jar.

| Mod | What it does |
|---|---|
| [Tallman](mods/tallman/README.md) | Horror: a six-block-tall gentleman stalks you, hides as animals, and haunts a mansion. |
| [Vein Miner](mods/veinminer/README.md) | Break one ore or log and the connected ones of the same kind come with it. |
| [The Mimic](mods/mimic/README.md) | Horror: something fakes your footsteps, doors and chat, then comes out wearing your face. |
| [Hollow Reef](mods/hollow-reef/README.md) | Horror: a drowned dimension with a diner to run, talking locals and fish, a stalker that moves when you look away, and the Head Cook. Off until you turn it on. |
| [Merrydeep](mods/merrydeep/README.md) | Horror in disguise: a cancelled undersea cartoon that never stopped playing, and you're its new mail carrier. Off until you turn it on in a world. |
| [Don't Wake It](mods/dontwakeit/README.md) | Horror: something sleeps under an old mine, and a ghost miner is what it sends to fetch you. Off until you turn it on in a world. |

`tools/install.sh` also installs these third-party mods from [Modrinth](https://modrinth.com), listed in
`tools/modrinth-mods.txt`:

| Mod | What it does |
|---|---|
| [LambDynamicLights](https://modrinth.com/mod/lambdynamiclights) | Held torches, lanterns and other light sources light up the area around you (about 13 blocks for a torch). Settings are under Options → Video Settings. |

## Build and install (macOS or Linux)

You need Minecraft Java 26.4.1 installed and launched at least once, plus a JDK 25:

- **macOS:** `brew install openjdk@25`
- **Ubuntu:** `sudo apt install openjdk-25-jdk git` (on 22.04/24.04 it's in the `universe`
  repository; run `sudo add-apt-repository universe && sudo apt update` first if apt can't find it)

Then:

```sh
git clone https://github.com/benhocker/minecraft-mods.git
cd minecraft-mods
tools/install.sh
```

The script builds every mod and copies the jars into the launcher's `mods` folder
(`~/Library/Application Support/minecraft` on macOS, `~/.minecraft` on Linux). The first run
also installs Fabric Loader and Fabric API. Every run also fetches the newest release of each mod in
`tools/modrinth-mods.txt` for this Minecraft version (checked against Modrinth's SHA-512; needs
`python3`, which macOS and Ubuntu include). The jars are downloaded at install time, never committed. Then open the launcher, go to **Installations**,
and play the **fabric-loader-0.20.1-26.4.1** profile. Run `tools/install.sh` again after pulling
new changes. To skip a mod, delete its jar from the `mods` folder after installing.

On Linux the script finds the game folder of a Snap launcher (`~/snap/<app>/<revision>/.minecraft`,
e.g. mc-installer) or a Flatpak one by itself, and prints the folder it picked. If yours is
somewhere else (Prism, MultiMC...), point the script at it: `MINECRAFT_DIR=/path/to/.minecraft tools/install.sh`.

If the launcher doesn't show a Fabric profile: quit the launcher completely, run the script again,
then reopen the launcher. A running launcher rewrites its profile list when it quits, so the script
won't add the profile while it's open. The profile is called `fabric-loader-<version>` on the
Installations tab; tick "Modded" if the list hides it. If you have several Javas,
set `JAVA_HOME` to the JDK 25 one.

## Turning mods on and off

Minecraft and Fabric have no built-in switch: Fabric loads every jar in the `mods` folder, and
jars can't be unloaded while the game runs. So there are two ways.

**In game, no restart:** press T to open chat and type a command. Tab completes it, and it works
without cheats in your own world.

| Mod | On | Off | Which is it? | Where the choice is saved |
|---|---|---|---|---|
| Tallman | `/tallman enable` | `/tallman disable` | `/tallman status` | `config/tallman.json` |
| Vein Miner | `/veinminer enable` | `/veinminer disable` | `/veinminer status` | `config/veinminer.json` |
| The Mimic | `/mimic enable` | `/mimic disable` | `/mimic status` | `config/mimic.json` |
| Hollow Reef | `/hollowreef enable` | `/hollowreef disable` | `/hollowreef status` | `config/hollowreef.json` |
| Merrydeep | `/merrydeep enable` | `/merrydeep disable` | `/merrydeep status` | in each world |
| Don't Wake It | `/dontwakeit enable` | `/dontwakeit disable` | `/dontwakeit status` | in each world |

Hollow Reef, Merrydeep and Don't Wake It are off until you turn them on.

Merrydeep can be left out of the game altogether with `tools/install.sh --disable merrydeep`, and brought
back with `tools/install.sh --enable merrydeep`. In each world that has it on, type `/merrydeep disable` and save
first, or you'll wake up underground.

**Whole mods, any mod, needs a game restart:** the install script can turn a mod's jar off
(renamed to `.jar.disabled`, which Fabric skips) and back on. Same commands on macOS and Ubuntu:

```sh
tools/install.sh --list
tools/install.sh --disable lambdynamiclights
tools/install.sh --enable lambdynamiclights
```

The names are the jar names without the version: `tallman`, `veinminer`, `mimic`, `hollow-reef`, `merrydeep`, `dontwakeit`, `lambdynamiclights`,
`fabric-api`. The choice is kept in `config/minecraft-mods.conf` in the game folder (one
`name = on|off` line each; edit it by hand and run `--list` to apply), so reinstalls keep it.
Fabric API stays on while a mod that needs it is on. Mod settings in `config/` are never touched.
On Ubuntu with a Snap or Flatpak launcher the script finds that game folder by itself.

## Develop

- `./gradlew build` builds every mod; `./gradlew :veinminer:build` builds one.
- `./gradlew :tallman:runClient` starts a dev game with that mod.
- `./gradlew :tallman:runClientGameTest` (or `:veinminer:`, `:mimic:`, `:hollow-reef:`, `:merrydeep:`, `:dontwakeit:`) runs a mod's automated in-game
  test; screenshots land in `mods/<mod>/build/run/clientGameTest/screenshots`.
- `python3 -m unittest discover -s tools -p 'test_*.py'` tests the install script's mod switch.
- Shared versions (Minecraft, Fabric Loader, Fabric API, Loom) are in `gradle.properties`;
  each mod's own version is in `mods/<mod>/gradle.properties`.
- To add a mod: make `mods/<id>/` with a `build.gradle` and `gradle.properties` like the
  others, and add it to `settings.gradle`.
