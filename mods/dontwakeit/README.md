# Don't Wake It

Something huge sleeps under an old mine. The village above keeps it asleep by giving it people. Years ago it took a
miner they left behind, and his is the face it sends.

![The lost miner](docs/screenshots/miner-daylight.png)

Everything in it is original: the characters, art, writing and sound. **This mod has loud, sudden jump scares.** See
[Settings](#settings) to make them rarer or quieter.

## Turning it on

It's **off in every world until you turn it on there**, and it's made for single player.

- `/dontwakeit enable` (no cheats needed in your own world). Nothing happens straight away.
- `/dontwakeit disable` stops all of it. Everything it left in your world is cleared away and anything the miner took comes back to you.
- `/dontwakeit status` tells you which it is. The choice is saved in the world.

## How fast

There are two paces, and `/dontwakeit pace action` or `/dontwakeit pace slow` switches between them. It works in any world, at once.

| | `action` (the default) | `slow` |
|---|---|---|
| The first bait | within a few minutes | after about five |
| Signs and scares above ground | every 2 to 4 minutes, wherever you are | small signs only, every 4 to 8 minutes, round your bed |
| Scares in the mine, in nightmares and in Lull at night | about every minute | every 1 to 2 minutes |
| When he comes for you | most nights from the first, and sometimes while you're underground by day | some nights, after a week or so of signs |
| Between being caught and the next hunt above ground | about 12 minutes | 40 minutes |
| After being caught in the mine | he leaves you be for 5 minutes | no rest |
| Quiet for a door marked with chalk | under two days | a week |
| The first helper | about 3 minutes after it wakes | about 10 |

What happens is written to the game's log, on lines that start with `Happened:`. With cheats on, `/dontwakeit info` counts it too.

## How it works

**The bait.** Sooner or later there's an old lamp burning in a cave you're in, or a parcel at your door. Leave it alone and
nothing happens. Take it and you've woken something.

**The signs.** Small things at your base that weren't there before. They start far off and get closer. They only go in
empty space: nothing you built is ever changed.

**The miner.** On a bad night you hear a pick striking stone, closer each time, and then he comes. He's nearly three
blocks tall and thin as a pit prop, still in his hat and overalls, and he folds himself up to get through your door. He's
quicker than a walk and a little slower than a sprint. Weapons do nothing.

**Keepsakes.** His letters, lunch tin, lamp, tally, photograph and whistle. Right-click one to look at it. **Drop one near him
and he stops for it**, and then he goes. If you haven't got one, run. New ones keep turning up as bait, which is worth
taking once it's awake anyway.

**Being caught** never hurts you. You wake up deep in the mine and one thing from your bag is gone. He never takes his own things,
or a shulker box or bundle, and never keeps more than five things. It's a while before he can catch you again up top.

![His face](docs/screenshots/caught.png)
![The sleeper](docs/screenshots/scare-eye.png)

## Lull

The village over the mine. There's one in each world, 600 blocks or more from spawn, **only ever on land nobody has been to**. If you
switch the mod on in a world you've played for years, it's out past the edge of what you've explored. His letters say which way.

- **By day** they're glad to see you. Talk to everybody. The Reverend, by the chapel, has something for you.
- **After dark** they put their hoods up and stand round the shaft, singing. If they notice you they come for you, slowly, all of
  them. They never hurt you or take anything. They only push. Sneaking halves how far off they notice, and in quiet days they leave you be.
- The bell by the shaft is the lift down to the mine.

![Lull by day](docs/screenshots/lull-above.png)
![Lull after dark](docs/screenshots/lull-night.png)

### Black chalk

Draw a line on somebody's door after dark, in Lull or in any village, and go away. After midnight, once nobody's looking, they're gone.
You get **a long quiet** (a week at the slow pace, less than two days at the quicker one) and a bundle of good loot on the step. The neighbors know: ordinary villagers put their prices up. It
won't take children, or anybody with a name tag.

### It spreads

If things get bad (level 2 or more) and you do nothing, it finds the village you spend time in, your own included. **You're told in the
chat, with the door it has marked, at least two nights before anybody goes.** Wipe the line off for another day's grace, or buy some
quiet. It never takes anybody with a name tag, children, or the last two. To stop this for good set `"spread": false` in the config.

## The mine

It's a place of its own, so nothing it does can touch your world. You get there by being dragged, or by sneaking and using a
**brass tally** deep in a cave.

- Three floors, joined by ladders under trapdoors. **Tunnels fill in and open up while you aren't looking**, and lamps go out behind
  you. There's always a way through. A tunnel you've put a block in, or dug at, never changes again: torches help.
- **Lift bells** take you back to where you came from. There's one on every floor, and one that isn't. The lamp over a real one is always lit.
- **Chests**, one about every 50 to 70 blocks as you walk: iron, gold, diamonds, torches, food, golden apples, enchanted books, and
  mostly some enchanted armor, iron near the top and diamond further down. They fill once. The tunnels never bury one.
- What he took is in the **locker** on the bottom floor, in the place he died. Win it back or leave without it: it waits for you.
- Leave a keepsake on the **cairn** there and it's quiet for a day, up to about three. While it's quiet nothing happens anywhere,
  but going down the mine and using his tools uses the quiet up.
- **Jump scares come every minute or two down here**, and they're loud.
- Dying in the mine puts you back where you went in, with everything you had. Mobs from outside don't spawn there.

### His tools

In the chest where he died, once per world. Every use wakes the sleeper a little more.

- **The Miner's Pick** digs faster than netherite. Right-click to see ore through the rock, 12 blocks round.
- **The Miner's Good Lamp** shows up what isn't what it looks like. It lights your way if you have LambDynamicLights (`tools/install.sh` adds it).

## Nightmares

Once there have been a few signs, some nights you go to sleep and wake up in your own house, and it's still dark.

- **One thing in it is wrong**: a door that goes nowhere, a sign, a hatch, marks on the wall, a chair turned round. **Find it and touch it**, by
  hitting it or using it. There are two to four to find, depending on how big your base is.
- He's in there with you, looking. He doesn't know where you are until he sees you, or hears you run.
- **Each one you find puts out more of the lights and brings him back quicker.**
- What's wrong hums, so listen for it. After 45 seconds you can see it, too. After 75 it goes somewhere else.
- Find them all and you wake up with something of his in your hand. If he finds you first, that's being caught.
- It's a copy of the 24 blocks round your bed, in a place of its own. **Your real base is never touched**, and chests in the copy are empty and
  shut. A thing you drop in there comes back with you. If the game closes in the middle, you wake up next time you play.

![A nightmare](docs/screenshots/nightmare-wrong-1.png)

## Other players

They aren't really. But a few minutes after you wake it, "biscuit_dan joined the game", and somebody comes walking over. Up to three of them turn up, a
few days apart.

- **Just talk to them in the ordinary chat**, in your own words: "wait here", "dan come with me", "get me some iron", "help", "run", "go home",
  "give me your stuff", "take this" (what's in your hand), "are you hungry", "where's the miner", "which way is out". Small typos are fine. An order is for
  everybody who can hear it (32 blocks; "come here" and "help" carry further), unless you use a name. Right-clicking one still opens a menu.
- **They dig.** Ore, stone and trees, with the tools in their bag, which wear out. They light dark places, stay away from lava and won't dig under
  anybody's feet. **They never touch** anything you've placed since this version, anything within 24 blocks of your bed or 6 of anything built, or a village.
  In the miner's mine they won't dig at all. `/gamerule mob_griefing false` stops all digging.
- **They make things.** "dan craft me an iron pickaxe", "make 16 torches", "make me iron armor", "smelt the iron", "what can you make", or the "Make something"
  button. Anything with an ordinary recipe, by the game's own recipes, **out of their own bag and never your chests**. They do the steps in between, use a
  table or furnace nearby or put down their own and pick it up again, and smelting takes as long as it does. If something's short they say what, and offer to
  dig it up if they can: say "yes". They ask before using diamonds or anybody's gear, and never use anything named or enchanted. "Stop" stops them, with
  nothing lost. When a tool they dig with is nearly done for, they make another out of stone, iron or wood.
- **They fight**: swords, axes, bows, shields, whatever's in their bag. They stand by you, and get out when they're badly hurt. They leave creepers alone.
- **They feed themselves**, from their own bag, wild berries and wild animals, and cook at a fire. Never your chests, farms, pens or named animals. Going
  hungry only slows them down. Give them something and they'll like you for it.
- They wear the best of what you put in their bag. Armor and weapons don't wear out.
- They know which way is out, what day it is, what he wants, what he's got of yours. When he's coming, they see him first.
- They keep their bag whatever happens. If they're killed they're back in five minutes with all of it.
- **One of them may not be who they say.** Whenever somebody new comes, or somebody's been gone a while, it might be something else that comes back. It's
  just as helpful, but **some of its answers are a little wrong**. Check them. After a while it finds something it wants to show you. Don't go.
- If you're sure, tell it so: "You're not biscuit_dan". If you're wrong, you've hurt their feelings and they're gone for a day.
- **Treat them badly and they may turn on you**: hitting them, taking their tools, leaving them behind in the mine, calling a real one a fake, marking doors.
  One hit is an accident. They warn you twice, the second time with a weapon up. A fight ends if you drop them something, get well away, or win: then they
  give in and go for a day. Nobody ever does it over something you typed. `helpersCanTurnOnYou: false` in the settings switches it off.
- Everything they say was written by hand. No AI, and nothing goes over the internet.
- Rather be alone? `/dontwakeit helpers off`. Everything they carried comes back to you.

![Three of them](docs/screenshots/helper-three.png)

![What they could make with what they have](docs/screenshots/helper-make.png)

![What you can ask one of them, and how hungry they are](docs/screenshots/helper-hunger.png)

## Things you can kill

Not him. But he isn't alone down there. They come in the mine, in Lull after dark, and now and then outside your house at night while it's awake. You hear each
one before you see it. **They come on Peaceful too**, and hit half as hard there.

| | You'll hear | It's weak to | Worth it for |
|---|---|---|---|
| **The Given**: the people Lull gave away, still carrying their picks | iron dragged over stone | **Light.** By a torch or a lit lamp, or with a torch in your hand, they slow down and take double | coal, raw iron, sometimes gold or something of his |
| **The Snuffer**: small, quick, and eats light, the mine's lamps first | small teeth clicking | **A torch thrown on the ground.** It stops to eat it, and takes triple. It never touches a torch you've put up | glowstone dust, torches |
| **The Foreman**: big, with a sack over his head | a whistle | **He can't see.** Stand still or sneak and he loses you, and a blow he didn't hear coming does triple | diamonds, gold, sometimes a golden apple |

- When the miner himself comes for you, they stop and wait. There's one hunter at a time.
- Your helpers fight them. By day, or while it's quiet, they're gone. They never break anything you've built.
- `monsters: false` in the settings switches them off.

![A Snuffer with a torch to eat](docs/screenshots/monster-snuffer-torch.png)

![The Foreman, having heard you](docs/screenshots/monster-foreman-near.png)

## With Tallman and The Mimic

It works on its own. With either of the others switched on in the same world, they hunt together:

- **Only one of them chases you at a time.** While The Mimic's double is after you, the miner waits. When you hear his pick, the double leaves you to him.
- **The Mimic calls you to the mine.** Some of its voices and footsteps lead toward Lull's shaft. Down in the mine it's heard about a lift, and it's the wrong one.
- **Tallman waits where you're running.** In about six chases out of ten he's standing ahead of you. He won't move. Run into him and it all goes dark.
- The Mimic builds nothing in the mine and takes nothing from its chests. Tallman doesn't fit down there.

## Settings

`config/dontwakeit.json`, read again each time you join a world:

| Setting | Values | What it does |
|---|---|---|
| `pace` | `action`, `slow` | How fast everything comes: see [How fast](#how-fast) |
| `scare_level` | `low`, `normal`, `high` | How often the big scares come: every 8 to 15, 2 to 4, or 1 to 2 minutes, and half that at the quicker pace |
| `scare_volume` | 0 to 1 | The loudest a jump scare may be |
| `flashing` | `true`, `false` | `false` makes the lights fade out instead of snapping off |
| `spread` | `true`, `false` | Whether it may reach villages other than Lull, yours included |
| `helpersCanTurnOnYou` | `true`, `false` | Whether a helper you've treated badly may fight you |
| `monsters` | `true`, `false` | Whether the ones you can kill come at all |

## Trying it out

With cheats on, `/dontwakeit` also has: `info`, `rouse` (wake it), `wake <0-1000>` (set how close the sleeper is to waking),
`calm <days>`, `mine` (in and out), `village` (takes you to Lull), `chalk`, `spread`, `midnight` (every marked door is due), `tools`, `scare <name>`, `bait`, `sign <kind>`, `hunt`, `monster <given, snuffer or foreman>`, `watch`, `still`, `clear`, `catch`, `keepsakes`, `nightmare`, `helper` (one
turns up now) and `fake` (makes one of them a fake; again, and it leads you off).

## Developing

`tools/make_assets.py` paints the textures and writes the models and words; `tools/make_audio.py` makes the sounds.
`./gradlew :dontwakeit:runClientGameTest` plays through it in a real client. The first test checks what the run before saved, so
run it twice for a full check that saves survive closing the game. Add `-Pteam` to have Tallman and The Mimic there too.
