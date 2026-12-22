# Merrydeep

A cancelled undersea cartoon whose last episode never stopped playing. You're the new mail
carrier. It's sunny, everyone waves, and something is wrong with the puddings.

Everything in it is original: the characters, town, art, writing and music.

![Main street](docs/screenshots/main-street.png)
![Nan Dollop at her pudding cart](docs/screenshots/nan.png)

So far: the switch, the post office, main street, all four errands, the town falling apart, the
scares, the finale, and something behind the set.

**This mod has loud, sudden jump scares.** See [Settings](#settings) to make them rarer or quieter,
or to turn off the flicker.

## Turning it on

Merrydeep is **off in every world until you turn it on there**.

- Press Esc and click **Merrydeep: Off** (single-player), or type `/merrydeep enable`.
  You're taken to the post office. Works in new worlds and ones you've already played.
- Click it again, or `/merrydeep disable`, to go back to the exact spot you left. Your progress is
  kept. `/merrydeep status` tells you which it is.
- The choice and your progress are saved in the world, not in a config file. The Overworld, the
  Nether and the End are never changed.

## What's in it

- **Merrydeep** (`merrydeep:merrydeep`): a bright, shallow-looking sea with a flat butter-colored
  bed. You breathe there, and walk, run and jump as if it were dry land; to swim up, press jump again in
  mid-air and hold it. Nothing hostile spawns, and only creative players can break the set.
- **The post office**: where you arrive, and where you wake up if you die in Merrydeep. You keep
  everything, whatever the world's keepInventory rule says; dying anywhere else is unchanged. The
  letter in your bag is worth reading.
- **Main street**: six houses (Kettle, Roller Skate, Alarm Clock, Lampshade, Pudding Molds,
  Thimble), pom-pom coral, a painted sun on ropes, and a plywood wall where the set stops.
- **The Audience**: felt fish people who wave when you come near.
- **Mailboxes** along the street. Towns built before there were any get them the next time you're there.
- **Nan Dollop**: a manatee with a pudding cart.
- **Coco Plume**: a feather-duster worm with a salon in a hatbox. Hasn't stopped talking since the premiere.
- **Mr. Thimble**: a very small, very angry mantis shrimp who mends clocks by punching them.
- **Gale Flatly**: a flounder with a weather stage. It's always sunny.

A town you've already been to gets the new neighbors the next time you're there, and keeps your progress.

## The errands

Right-click any of the four to start. Do them in any order, one at a time; each pays a broadcast
fuse and something useful. If you die, quit or switch Merrydeep off halfway, you carry on from where
you were.

### Just Desserts (Nan)

Carry six wobbling puddings, one at a time, to six doormats. The right one has a column of lights
over it, and the text above your hotbar says how far it is. **Walk**: sprinting, jumping or getting
hurt drops the pudding, and you go back to Nan for another. She pays with six puddings that heal you.

### Big Hair Day (Coco)

Three wigs have blown off round town, for three customers under the dryers. Fetch each one and
right-click the right lady with it. Pays the **Set Scissors**, which cut plywood.

### Wrong O'Clock (Mr. Thimble)

Five alarm clocks have run off down the street. Run into one, or right-click it, to catch it.
Everything stops when you do, for a moment. Nearly everything. Pays the **Stopped Clock**: use it and
the Audience holds still for three seconds. It needs twenty to recover.

### Sunny Forever (Gale)

Up the ladder by the weather stage and along the walkway to rub five smudges off the sun. The weather
boots are too heavy to swim in, but a fall doesn't hurt. Then get back down. Pays **Gale's Lamp**:
the Audience won't come near you while you hold it.

## The town

Each fuse makes the place a little worse, whichever errand it came from, and takes an instrument out
of the town theme.

<details>
<summary>How (spoilers)</summary>

1. The sun slips on its ropes.
2. The paint peels and the colors drain. From now on the Audience comes closer when you aren't looking.
   They never do anything.
3. The house fronts fall off. There's nothing in there.
4. Emergency lighting, and a stage door in the plywood wall with four sockets.

![Two fuses out](docs/screenshots/fuses-2.png)
![Four fuses out](docs/screenshots/fuses-4.png)
</details>

For trying things out, with cheats on: `/merrydeep fuses <0 to 4>`, and
`/merrydeep mission <name> start`, `finish` or `reset`, where the name is `just_desserts`,
`big_hair_day`, `wrong_oclock` or `sunny_forever`. Fewer fuses mends the town.

## The Big Applause

With all four fuses, right-click the stage door at the end of the street. **This is the only part that
can hurt you**, and only for breaking a cue: two and a half hearts each time. The sign over the stage gives the cue, the bar
at the top says how close they are to getting up, and there are a few seconds' warning before each new
one. Weapons do nothing. If you die you wake up in the post office with everything you had, and start
again from the cue you'd got to, with the fuses it needs.

<details>
<summary>The three cues, and the ending (spoilers)</summary>

1. **LAUGH**: keep moving, and stay out of the spotlights. Hold right-click on two of the sockets to jam a
   fuse in each, the wrong way round.
2. **CLAP**: the shell is closing. Hit whichever floor drum is lit, by punching or right-clicking it, to push it
   open again. Each stays lit for five seconds and turns a dim orange for the last one. Hitting one that isn't lit
   makes it worse, unless you only just missed it. Jam the last two.
3. **QUIET**: everything goes silent. Sneak over the seats to the pearl at the back and snip its cable three times
   with Coco's scissors, resting between snips. If you've lost the scissors there's a spare pair.

Then the show goes off the air. The town stays, without the big scares, and the neighbors say what
they like. You keep the pearl: a lamp that plays the town theme when you right-click it, anywhere.

![The clam](docs/screenshots/clam.png)
![Laugh](docs/screenshots/cue-laugh.png)
![Clap](docs/screenshots/cue-clap.png)
![Quiet](docs/screenshots/cue-quiet.png)
</details>

With cheats on, `/merrydeep finale start` puts the show back on so you can play it again. `laugh`, `clap` and
`quiet` go straight to a cue, and `finish` to the ending.

## The lost letters

Five letters have washed up round town. There's a glint near each one, and they're worth reading. Finding them
is optional, and you can do it before or after the finale.

<details>
<summary>Where they are and where they go (spoilers)</summary>

Behind the post office counter; behind Nan's cart; behind Coco's salon; at the end of the walkway up on the
rigging; and behind the Pudding Molds house. Right-click one to pick it up. Post them at the gap in the plywood wall, just right
of where the stage door goes. If you've lost one after finding it, it still counts.

All five bring out **Wick**, a shy anglerfish who does the lights. Follow the light behind the set. And if you've
met before you go into the Big Applause, the first time it would have finished you, somebody has the
emergency door open. Once.

![Wick](docs/screenshots/wick.png)
![Behind the set](docs/screenshots/behind-the-set.png)
</details>

With cheats on, `/merrydeep letters post` posts all five, and `/merrydeep letters reset` hides them again.

## The scares

A big one comes every 1 to 2 minutes (by default), and never one of the last two again. Only time
you're actually playing counts: not in the post office, a menu, a title card or spectator mode, up on the rigging, in the Big Applause, or while an errand has
something of its own to show you. There are none once the show is off the air. They
never hurt you or cost you a pudding, and jumping or running from one is forgiven for two seconds.

<details>
<summary>What they are (spoilers)</summary>

- **Hold for laughs**: the music stops, the Audience freezes, they all turn to you, and then one is
  in your face.
- **Special delivery**: a felt arm lunges out of a mailbox as you pass. Stay away from mailboxes too
  long and one comes to you.
- **Wrong house**: a front door you're passing bursts open, and what's behind it fills the doorway.
- **Understudy**: somebody crosses the far end of the street in your skin and a teal cap. Then they
  notice you looking.
- **Cut to black**: the lights go out for a second. The Audience isn't where it was.
- **Pudding surprise**: one of the old puddings on a doorstep trembles. Don't lean in.
- **Sun drop**: the sun comes down on its ropes and stops just over your head, with its mouth open.
  It's hung back up exactly as it was.
- **Behind you**: the laugh track is right behind you. There's nobody there when you look.
- **Full house**: those empty seats behind the set aren't.
- **Sandbag**: something drops out of the ropes behind the set, and stops at head height.
- **Early exit**: the whole Audience comes running down the street and past you. All but one.
- **Photo board**: one of those painted boards you put your face through springs up out of the sand. Somebody has.
- In between: the colors slip, the music drops out, or someone says their last line again. Sometimes that's
  a warning. Usually it isn't.
- Quiet noises somewhere near you, and a laugh track that starts out on cue, then comes late, then
  laughs at nothing, then laughs from right behind you.

![Hold for laughs](docs/screenshots/scare-face.png)
![Special delivery](docs/screenshots/scare-mailbox.png)
![The wrong house](docs/screenshots/scare-wrong-house.png)
![The understudy](docs/screenshots/scare-understudy.png)
![Cut to black](docs/screenshots/scare-cut-to-black.png)
![Pudding surprise](docs/screenshots/scare-pudding.png)
![Sun drop](docs/screenshots/scare-sun.png)
![Behind you](docs/screenshots/scare-behind-you.png)
![Full house](docs/screenshots/scare-full-house.png)
![Sandbag](docs/screenshots/scare-sandbag.png)
![Early exit](docs/screenshots/scare-early-exit.png)
![Photo board](docs/screenshots/scare-cutout.png)
</details>

To try one, with cheats on: `/merrydeep scare <name>`, where the name is `hold_for_laughs`,
`special_delivery`, `wrong_house`, `understudy`, `cut_to_black`, `pudding_surprise`, `sun_drop`,
`behind_you`, `full_house`, `sandbag` (both only behind the set), `early_exit`, `cutout`, `color_slip`, `music_dropout`, `say_again`, `laugh` or `creepy`.

## Settings

`config/merrydeep.json` in your game folder, written the first time the game starts with the mod.
It's read again every time you open a world, so there's no need to restart the game.

| Setting | Default | What it does |
|---|---|---|
| `scare_level` | `"high"` | How often the big scares come: `"high"` every 1 to 2 minutes, `"normal"` 2 to 4, `"low"` 8 to 15 |
| `scare_volume` | `1.0` | The loudest a jump scare may be, from 0 (silent) to 1. The "Hostile Creatures" volume slider applies too |
| `flashing` | `true` | Lets the colors flicker, at most twice a second, and the lights snap off and on. `false`: the colors change once and change back, and the lights fade out and in once, slowly |

On a dedicated server, the server's file sets how often, and each player's own file sets the rest.

## Making the art and music

Nothing is sampled or copied; two scripts make it all, and give the same files every time.

```sh
pip install pillow numpy soundfile
python3 tools/make_assets.py   # textures, models, names
python3 tools/make_audio.py    # the town theme, laugh track, creepy noises and stings
```

Everyone's lines are at the top of their errand (`JustDesserts.java`, `BigHairDay.java`,
`WrongOclock.java`, `SunnyForever.java`), the finale's are in `Finale.java`, Wick's and the lost letters are in `Wick.java`, the letter is in `Show.java`, and the town is built in
`Town.java` and `Backlot.java`. A town that's already built in a world isn't rebuilt when that code changes.

## Test

`./gradlew :merrydeep:runClientGameTest` plays the whole episode in a real client: off by default,
the switch both ways, breathing, dying, dropping a pudding each way, all six deliveries with a
save and reload in the middle, the reward, and the music. It also checks when scares may and may not
come, that all twelve show up and clean up after themselves (switching off, dying or quitting halfway
included), the settings, and the flicker limit. A third test plays the
other three errands in two different orders, tries each reward, looks at every stage of the town, and
checks it can all be put back. A fourth plays the finale to the credits, dying in every cue and
quitting in the middle of one, and a fifth finds the letters and Wick. `./gradlew :merrydeep:test` runs the timing, progress, cue and settings
checks alone, in a second or two.
