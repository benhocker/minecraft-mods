# Merrydeep

A cancelled undersea cartoon whose last episode never stopped playing. You're the new mail
carrier. It's sunny, everyone waves, and something is wrong with the puddings.

Everything in it is original: the characters, town, art, writing and music.

![Main street](docs/screenshots/main-street.png)
![Nan Dollop at her pudding cart](docs/screenshots/nan.png)

So far: the switch, the post office, main street, the first errand, and the scares.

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
  bed. You breathe and walk normally there, nothing hostile spawns, and only creative players can
  break the set.
- **The post office**: where you arrive, and where you wake up if you die in Merrydeep. You keep
  everything, whatever the world's keepInventory rule says; dying anywhere else is unchanged. The
  letter in your bag is worth reading.
- **Main street**: six houses (Kettle, Roller Skate, Alarm Clock, Lampshade, Pudding Molds,
  Thimble), pom-pom coral, a painted sun on ropes, and a plywood wall where the set stops.
- **The Audience**: felt fish people who wave when you come near.
- **Mailboxes** along the street. Towns built before there were any get them the next time you're there.
- **Nan Dollop**: a manatee with a pudding cart. Right-click her.

## Just Desserts (the first errand)

Carry six wobbling puddings, one at a time, to six doormats. The right one has a column of lights
over it, and the text above your hotbar says how far it is. **Walk**: sprinting, jumping or getting
hurt drops the pudding, and you go back to Nan for another. She pays with the first broadcast fuse
and six puddings that heal you.

## The scares

A big one comes every 1 to 2 minutes (by default), and never one of the last two again. Only time
you're actually playing counts: not in the post office, a menu, a title card or spectator mode. They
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
- In between: the colors slip, the music drops out, or Nan says her last line again. Sometimes that's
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
</details>

To try one, with cheats on: `/merrydeep scare <name>`, where the name is `hold_for_laughs`,
`special_delivery`, `wrong_house`, `understudy`, `cut_to_black`, `pudding_surprise`, `sun_drop`,
`behind_you`, `color_slip`, `music_dropout`, `nan_repeat`, `laugh` or `creepy`.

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

Nan's lines are at the top of `JustDesserts.java`, the letter is in `Show.java`, and the town is
built in `Town.java`. A town that's already built in a world isn't rebuilt when that code changes.

## Test

`./gradlew :merrydeep:runClientGameTest` plays the whole episode in a real client: off by default,
the switch both ways, breathing, dying, dropping a pudding each way, all six deliveries with a
save and reload in the middle, the reward, and the music. It also checks when scares may and may not
come, that all eight show up and clean up after themselves (switching off, dying or quitting halfway
included), the settings, and the flicker limit. `./gradlew :merrydeep:test` runs the timing and
settings checks alone, in a second or two.
