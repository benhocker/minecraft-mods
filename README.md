# Tallman

A Minecraft Java horror mod for Fabric (Minecraft 26.4.1).

Tallman is a gentleman from the 1800s, about six blocks tall, in a black suit and a top hat
with a red ribbon. Dark eyes, black hair, a big toothy grin.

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

## Build and install

Needs a JDK 25 (`brew install openjdk@25`).

```sh
tools/install.sh
```

This builds the mod and puts it in the launcher's `mods` folder. The first run also installs
Fabric Loader (pick the **fabric-loader-26.4.1** profile in the launcher) and Fabric API.

Quick test in a world with cheats: `/time set 80000` (day 3), or `/summon tallman:tallman`.

## Develop

- `./gradlew runClient` starts a dev game.
- `./gradlew runClientGameTest` runs the automated test: it spawns Tallman, takes screenshots
  into `build/run/clientGameTest/screenshots`, and checks that staring makes him fade.
- `python3 tools/make_texture.py` repaints the skin (`tallman.png`) and the mod icon.
  All art is drawn by that script; no Mojang textures are copied into this repo.
