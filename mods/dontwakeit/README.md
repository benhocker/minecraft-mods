# Don't Wake It

Something huge sleeps under an old mine. The village above keeps it asleep by giving it people. Years ago it took a
miner they left behind, and his is the face it sends.

![The lost miner](docs/screenshots/miner.png)

Everything in it is original: the characters, art, writing and sound. **This mod has loud, sudden jump scares.** See
[Settings](#settings) to make them rarer or quieter.

## Turning it on

It's **off in every world until you turn it on there**, and it's made for single player.

- `/dontwakeit enable` (no cheats needed in your own world). Nothing happens straight away.
- `/dontwakeit disable` stops all of it. Everything it left in your world is cleared away and anything the miner took comes back to you.
- `/dontwakeit status` tells you which it is. The choice is saved in the world.

## How it works

**The bait.** Sooner or later there's an old lamp burning in a cave you're in, or a parcel at your door. Leave it alone and
nothing happens. Take it and you've woken something.

**The signs.** Small things at your base that weren't there before. They start far off and get closer. They only go in
empty space: nothing you built is ever changed.

**The miner.** On a bad night you hear a pick striking stone, closer each time, and then he comes. He opens doors. He's
quicker than a walk and a little slower than a sprint. Weapons do nothing.

**Keepsakes.** His letters, lunch tin, lamp, tally, photograph and whistle. Right-click one to look at it. **Drop one near him
and he stops for it**, and then he goes. If you haven't got one, run. New ones keep turning up as bait, which is worth
taking once it's awake anyway.

**Being caught** never hurts you. You wake up somewhere else and one thing from your bag is gone. He never takes his own things,
or a shulker box or bundle. It's a couple of days before he can catch you again.

## Settings

`config/dontwakeit.json`, read again each time you join a world:

| Setting | Values | What it does |
|---|---|---|
| `scare_level` | `low`, `normal`, `high` | How often the big scares come: every 8 to 15, 2 to 4, or 1 to 2 minutes |
| `scare_volume` | 0 to 1 | The loudest a jump scare may be |
| `flashing` | `true`, `false` | `false` makes the lights fade out instead of snapping off |

## Trying it out

With cheats on, `/dontwakeit` also has: `info`, `rouse` (wake it), `wake <0-1000>` (set how close the sleeper is to waking),
`calm <days>`, `bait`, `sign <kind>`, `hunt`, `watch`, `still`, `clear`, `catch` and `keepsakes`.

## Developing

`tools/make_assets.py` paints the textures and writes the models and words; `tools/make_audio.py` makes the sounds.
`./gradlew :dontwakeit:runClientGameTest` plays through it in a real client. The first test checks what the run before saved, so
run it twice for a full check that saves survive closing the game.
