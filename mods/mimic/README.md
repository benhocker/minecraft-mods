# The Mimic

A Minecraft Java horror mod for Fabric (Minecraft 26.4.1), single player.

Something is copying you. First you only hear it: your own footsteps, your doors, your chests,
your pickaxe. Lines show up in chat in your name that you never typed. Little things you never
built appear behind you. After about three days it stops hiding, and it has your face.

| | |
|---|---|
| ![The double, in the player's own skin and armor](docs/screenshots/double-face-to-face.png) | ![Phase 2 begins](docs/screenshots/phase-2-chat.png) |

## Phase 1: unseen

Every one to two and a half minutes it fakes something near one player:

- **Footsteps** that creep up behind you on whatever the ground is made of, and stop a few blocks short.
- **Mining**: a few hits on stone and the block breaking, somewhere in the rock nearby.
- **Doors**: a real wooden door near you swings open while you aren't looking (and sometimes shuts again). No door around? Just the sound of one.
- **Chests**: one of your chests or barrels opening and closing.
- **Chat**: a line in your own name that you never typed ("hello?", "over here", "found diamonds!! come here").
- **Builds**: a dirt pillar, a torch, a crafting table, a short wall, or a sign that says "*your name* was here", placed behind your back.

Sounds are only played to you. Builds and opened doors are real.

**The clock.** About three in-game days after the mod first runs in a world (give or take half a
day), the double comes out. Every time you fall for a fake, it's a fifth of a day sooner:
walking to where a sound came from, opening a door it opened, going up to or breaking one of its
builds, or answering its chat line. When the clock runs out, everyone hears a mirror crack, and
"you" say *i'm coming out now*.

## Phase 2: the double

An entity that looks exactly like you: your skin, your armor, what's in your hand. Every few
seconds it twitches. It comes every few minutes (likelier at night and underground) and gets
bolder each time:

1. **Watching** (first 3 visits): it stands 24 to 34 blocks away, in view, and stares. Come within 14 blocks and it's gone.
2. **Sabotage** (next 3): it sneaks up while you aren't looking, takes a stack or two from your chests and barrels, breaks your torches, and opens your doors at night. Catch it looking and it runs.
3. **Hunting** (after that): if it finds you alone (no other players, villagers, golems or tame pets near you), it comes for you with your own face. Never on Peaceful.

Weapons only drive it off: hurt it badly and it vanishes, dropping what it was carrying, and
stays away a bit longer. It always comes back. What it carried off when it left on its own is
kept until it's banished.

## Turning it on and off

Press Esc: the top-left of the pause menu has a **Mimic: On/Off** button (below Tallman's and
Vein Miner's). Or `/mimic disable`, `/mimic enable`, `/mimic status`, no cheats needed in your
own world. Off, the double leaves at once and nothing is faked. Saved in `config/mimic.json`.

## Testing commands (cheats on)

| Command | What it does |
|---|---|
| `/mimic info` | Phase, days left on the clock, times fooled, visits, stolen stacks |
| `/mimic phase 1` / `/mimic phase 2` | Back to the unseen phase with a fresh clock, or bring the double out now |
| `/mimic fake steps\|mining\|door\|chest\|chat\|build` | Fake that thing near you right now |
| `/mimic double [watch\|sabotage\|hunt]` | Bring the double now (without a word, it picks like it would on its own) |
| `/mimic stage auto\|watch\|sabotage\|hunt` | Make every visit behave one way, or back to auto |
| `/mimic clear` | Send the double away |
| `/mimic name` | Say this world's mimic name |
| `/mimic reset` | A brand-new mimic with a new name, back to phase 1 |

## Develop

- `./gradlew :mimic:runClientGameTest` walks through it in a real client; screenshots go to
  `mods/mimic/build/run/clientGameTest/screenshots`.
- `python3 mods/mimic/tools/make_assets.py` draws every texture (our own art) and writes the item
  models. It writes identical files each run; commit the output.
