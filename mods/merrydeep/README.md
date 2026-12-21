# Merrydeep

A cancelled undersea cartoon whose last episode never stopped playing. You're the new mail
carrier. It's sunny, everyone waves, and something is wrong with the puddings.

Everything in it is original: the characters, town, art, writing and music.

![Main street](docs/screenshots/main-street.png)
![Nan Dollop at her pudding cart](docs/screenshots/nan.png)

This is step 1: the switch, the post office, main street, and the first errand. There are no jump
scares yet.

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
- **Nan Dollop**: a manatee with a pudding cart. Right-click her.

## Just Desserts (the first errand)

Carry six wobbling puddings, one at a time, to six doormats. The right one has a column of lights
over it, and the text above your hotbar says how far it is. **Walk**: sprinting, jumping or getting
hurt drops the pudding, and you go back to Nan for another. She pays with the first broadcast fuse
and six puddings that heal you.

## Making the art and music

Nothing is sampled or copied; two scripts make it all, and give the same files every time.

```sh
pip install pillow numpy soundfile
python3 tools/make_assets.py   # textures, models, names
python3 tools/make_audio.py    # the 72-second town theme, and the version with an instrument missing
```

Nan's lines are at the top of `JustDesserts.java`, the letter is in `Show.java`, and the town is
built in `Town.java`. A town that's already built in a world isn't rebuilt when that code changes.

## Test

`./gradlew :merrydeep:runClientGameTest` plays the whole episode in a real client: off by default,
the switch both ways, breathing, dying, dropping a pudding each way, all six deliveries with a
save and reload in the middle, the reward, and the music.
