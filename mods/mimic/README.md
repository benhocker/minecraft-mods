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

## Its name, and banishing it

Every world's mimic has its own name, four creepy syllables long (like *Shailsilmor*). Each part
is on a **torn name page** left by one of its earlier victims. Right-click a page to read it: a
note from the victim and, underlined twice, which part of the name it holds ("the second part of
its name is IL"). After reading, the part also shows on the page's tooltip.

To banish it, put up a sign near the double (within 16 blocks) and write the whole name on it,
parts in order. Case, spaces and line breaks don't matter, so "SHAIL / sil / mor" works.

- **Right name:** the double cracks like a mirror and is gone from the world for good. No more
  fakes, no more visits. You get the **Cracked Mirror** trophy, and everything it stole comes back
  to you.
- **Wrong name:** it attacks you at once (alone or not), the sign's text turns into your own name,
  and "you" say *that's not my name*.

![Banished](docs/screenshots/banished.png)

## Victim camps

The mimic has had other victims. Their camps are all over the Overworld (plains, forests, taiga,
savanna, meadows, snowy plains and the like), roughly one every 16 chunks: a burnt-out campfire
camp, a lean-to, and a ring of cobblestone around a broken mirror. Each has a chest with:

- supplies (bread, torches, arrows, iron),
- worn **enchanted iron or diamond armor**,
- usually one **torn name page** (70%),
- often one **piece of the shrine map** (55%),
- sometimes one piece of **mimic armor** (12%).

| | | |
|---|---|---|
| ![Campfire camp](docs/screenshots/victim_camp.png) | ![Lean-to](docs/screenshots/victim_lean_to.png) | ![Mirror camp](docs/screenshots/victim_mirror_camp.png) |

## The mirror shrine and its map

There is one **mirror shrine** about every 1000 blocks (64 chunks apart, rare): a small stone
porch on the surface and a ladder down to a sunken obsidian chamber lined with mirrors. Its
chests hold the best loot in the mod (diamonds, enchanted diamond gear, enchanted golden apples,
a name page) and a full set of enchanted mimic armor.

The camps hold four **shrine map pieces** (north-west, north-east, south-west, south-east). Put
all four in a crafting grid as a 2×2 square, in that order, to make the **Shrine Map**. Held in
the Overworld it works like a compass: its needle turns toward the nearest mirror shrine
(within 1600 blocks), and right-clicking it says which way and how far. It finds the next one
again once you've moved far away.

![Inside the mirror shrine](docs/screenshots/shrine-chamber.png)

## Mimic armor

Made from the mimic's own glass. About as strong as iron, mends with amethyst shards. Each piece
lets you see through one kind of fake:

- **Helmet**: its fake chat lines show up purple and say *(not you)*.
- **Chestplate**: its builds and the doors it opened sparkle purple when you're near.
- **Leggings**: purple sparks where a fake sound plays, and "That sound isn't real."
- **Boots**: your own footsteps make no sound.

![Wearing mimic armor: the fake chat is marked, the fake builds sparkle](docs/screenshots/mimic-armor-marks.png)

## With Tallman

If you also have Tallman installed, the two work together: when Tallman is within 90 blocks,
most of the mimic's fake sounds and "over here" lines come from just past him, luring you toward
him. Without Tallman the mimic works on its own.

With Don't Wake It, some of its voices and footsteps lead you toward the mine instead, and down in the mine toward the wrong
lift. Its double never hunts you while the miner does.

## Turning it on and off

Type `/mimic disable`, `/mimic enable` or `/mimic status`, no cheats needed in your own world. Off, the double leaves at once and nothing is faked. Saved in `config/mimic.json`.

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
| `/mimic pages` | Get all four name pages |
| `/mimic shrine` / `/mimic shrine tp` | Where the nearest mirror shrine is, or go stand on it |
| `/mimic reset` | A brand-new mimic with a new name, back to phase 1 |

## Develop

- `./gradlew :mimic:runClientGameTest` walks through it in a real client; screenshots go to
  `mods/mimic/build/run/clientGameTest/screenshots`.
- `python3 mods/mimic/tools/make_assets.py` draws every texture (our own art) and writes the item
  models. It writes identical files each run; commit the output.
