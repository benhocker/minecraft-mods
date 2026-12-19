# Tallman

A Minecraft Java horror mod for Fabric (Minecraft 26.4.1).

Tallman is a gentleman from the 1800s, about six blocks tall, in a black suit and a top hat
with a red ribbon. Dark eyes, black hair, a big toothy grin.

| | | |
|---|---|---|
| ![Tallman's face](docs/screenshots/tallman-face.png) | ![Tallman next to a zombie](docs/screenshots/tallman-scale.png) | ![Tallman disguised as the near sheep](docs/screenshots/tallman-disguised-sheep.png) |

## What he does (version 0.1)

- **Shows up from day 3.** One Tallman per world, never on Peaceful. He's likelier at night and
  when you're underground, and he arrives somewhere behind you.
- **Stalks you** from 30 to 60 blocks away and always watches you.
- **Fades when caught.** Stare straight at him for about two seconds (or hit him) and he fades
  out with a deep sound. He comes back a few minutes later.
- **Learns.** Every time you catch him he gets warier: he keeps further away, notices your stare
  sooner, backs off when you look his way, and hides as an animal more often.
- **Disguises.** He turns into a sheep, cow or wolf (copying animals nearby) and creeps closer.
  The tell: a disguised Tallman shakes, and his animal noises are too deep.

Not yet: attacking (he'll wound you, then retreat) and breaking doors, glass, torches and leaves.

## Build and install (macOS or Linux)

You need Minecraft Java 26.4.1 installed and launched at least once, plus a JDK 25:

- **macOS:** `brew install openjdk@25`
- **Ubuntu:** `sudo apt install openjdk-25-jdk git` (on 22.04/24.04 it's in the `universe`
  repository; run `sudo add-apt-repository universe && sudo apt update` first if apt can't find it)

Then:

```sh
git clone https://github.com/benhocker/minecraft-horror-mod.git
cd minecraft-horror-mod
tools/install.sh
```

The script builds the mod and copies it into the launcher's `mods` folder
(`~/Library/Application Support/minecraft` on macOS, `~/.minecraft` on Linux). The first run
also installs Fabric Loader and Fabric API. Then open the launcher, go to **Installations**,
and play the **fabric-loader-0.20.1-26.4.1** profile. Run `tools/install.sh` again after pulling
new changes.

If your Minecraft folder is somewhere else (for example a Flatpak or Snap launcher), point the
script at it: `MINECRAFT_DIR=/path/to/.minecraft tools/install.sh`. If you have several Javas,
set `JAVA_HOME` to the JDK 25 one.

## Testing commands (cheats on)

- `/tallman spawn` brings a normal Tallman 12 blocks in front of you.
- `/tallman pose` brings a frozen one 5 blocks away that won't move or fade, to look at.
  Add `sheep`, `cow` or `wolf` to see a disguise.
- `/tallman clear` removes every Tallman.
- `/tallman forget` wipes what he's learned about you.
- `/time set 80000` jumps to day 3, when he starts showing up on his own.

## Develop

- `./gradlew runClient` starts a dev game.
- `./gradlew runClientGameTest` runs the automated test: it spawns Tallman, takes screenshots
  into `build/run/clientGameTest/screenshots`, and checks that staring makes him fade.
- `python3 tools/make_texture.py` repaints the skin (`tallman.png`, drawn at 4x for a detailed
  face) and the mod icon.
- `docs/screenshots` holds hand-picked shots from the gametest for this README.
  All art is drawn by that script; no Mojang textures are copied into this repo.
