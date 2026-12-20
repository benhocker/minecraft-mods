# Hollow Reef

A drowned horror dimension: a pineapple house, a diner to run, locals and fish to talk to, a
stalker that only moves when you look away, and a boss only one spatula can hurt.
Ported from Ben's 1.21.1 version to Minecraft 26.4.1.

![The pineapple house](docs/screenshots/pineapple-house.png)
![Customers waiting in the diner](docs/screenshots/diner-customers.png)
![The Head Cook behind the counter](docs/screenshots/head-cook.png)

## What's in it

- **Hollow Reef dimension** (`hollowreef:hollow_reef`): permanent night, murky teal water and fog,
  overworld-style terrain under the sea, cave ambience. Beds don't work there.
- **Hollow Shell**: right-click to sink into the reef, right-click again to surface (5 s cooldown).
  Shapeless recipe: nautilus shell + 2 ink sacs.
- **Drifter**: stalks the nearest player. It freezes while you look at it and closes in fast when
  you look away, 6 damage a hit, and if you stay turned away long enough while far off it
  reappears behind you. Spawn egg in the Spawn Eggs tab.
- **Head Cook** (boss, 300 HP): normal weapons pass straight through him.
- **Reef Compass**: in the starter kit (and given on your first Hollow Shell trip). Its needle
  points at a landmark: Pineapple House, The Diner, Fish Tank, Sunken Ship, Coral Ruins or
  Broken Lighthouse. Right-click to switch,
  sneak + right-click for the map (every landmark with its distance and which way to turn). While
  you hold it, the action bar says where it points, e.g. "The Diner: 42 blocks, ahead on your
  right". Outside the reef the needle spins. Recipe: compass + kelp. The locals now say "check
  your compass" instead of giving north/south/east/west.

- **Spatula Map**: the map to the Heirloom Spatula was torn in three. One **Spatula Map Piece**
  is in a chest at each of three new places: the **Sunken Ship** (a wrecked hull, chest in the
  hold, swim in through the hole in the side), the **Coral Ruins** (a ring of prismarine pillars,
  chest on the altar) and the **Broken Lighthouse** (climb the ladder inside, chest at the top).
  All three are on the Reef Compass. Carry all three and they join into the Spatula Map, a
  compass map: on the seabed its needle points at the cave entrance (a lantern on a cobblestone
  cairn), and once you're down the hole it points at the chest. While you hold it the action bar
  reads out the distance and which way to turn. Reefs made before this update get the three
  places built the next time you're in the reef.

## How to play

1. **New world:** a few ticks after you first join, you're moved into the reef inside the
   pineapple house (built at 0,0) with iron armor and tools, 32 iron blocks and planks. You
   respawn there too.
   **A world you've already played:** nothing happens on join. Craft a Hollow Shell and use it;
   your first trip down puts you at the pineapple house (no starter kit).
2. Follow the Reef Compass to the diner. Chests hold cod, kelp, bread and coal. Cod + kelp makes 2 raw
   patties, cook them in a smoker, then patty + bread + dried kelp makes a Reef Burger.
3. Eat or serve 5 Reef Burgers and the Head Cook appears. Only the Heirloom Spatula hurts him.
   Use the Reef Compass to visit the Sunken Ship, Coral Ruins and Broken Lighthouse, take the map
   piece from each, and follow the Spatula Map to the cave: the spatula is in a chest at the
   bottom, guarded by two Drifters. (You can collect the pieces before the boss shows up too.)

## Talking to locals and fish

- Marlow (diner cook), Mabel (diner regular), Tilly (outside the house), Captain Brine (near the
  cave), and three fish, Finnegan, Gill and Minnow, in a glass tank south of the diner.
- Right-click a local for a line, or type in chat within 8 blocks and the nearest one (fish too)
  answers. Replies match keywords (burger, cave, spatula, drifter, boss, hello...) and change with
  the story: before the boss, boss out, spatula in hand, boss beaten.
- All dialogue is in `dialogue/Dialogue.java` as plain arrays.

## Diner customers

- While you're within 40 blocks, a customer walks in every 15 seconds (3 at most) and sits down.
  The name tag shows the order. They wait until served.
- Hold the dish and right-click them: a burger pays 2 emeralds, a patty 1, with a 25% chance of a
  1-emerald tip, plus a little XP. A served burger counts toward the 5 that wake the Head Cook.
- Tune it in `world/DinerManager` (rate, seats, max) and `entity/DinerCustomerEntity` (pay).

## Changes from the 1.21.1 version

- Rewritten for 26.4.1 (Mojang names; new item, entity, rendering, save-data, dimension and biome
  formats). Gameplay numbers are unchanged.
- Only a brand-new player is pulled into the reef on join, so installing it doesn't hijack
  existing worlds; the Hollow Shell takes everyone else there.
- The reef's buildings are built after their chunks are generated. Before, the diner, cave and
  locals could be placed at the bottom of the world and the locals fell into the void.
- The fish tank has a glass lid. The reef floor is underwater, so with an open top the fish swam
  off into the sea. Talk to them through the glass by chat.
- The talking fish swim like vanilla cod and can't be picked up in a bucket.
- The Drifter spawn egg has its own texture (`tools/make_spawn_egg.py`, our own pixels).
- The unused customer patience timer is gone (customers already waited forever).

## Tests

- `./gradlew :hollow-reef:runClientGameTest` plays through it in a real client: first join and
  kit, the house, customers arriving and paying, the three fish, a fish answering chat, the Head
  Cook ignoring a diamond sword but not the spatula, the cave chest and Drifters, the three map
  pieces joining into the Spatula Map and its needle, and the Hollow Shell back to the Overworld. Screenshots go to `build/run/clientGameTest/screenshots`.

## Tuning

- Stalker: `DrifterEntity.StalkGoal` (the watch cone is the `0.75` in `isWatchedBy`).
- Drifter spawn rate: `weight` in `data/hollowreef/worldgen/biome/hollow_reef.json`.
- Looks: the entity textures in `assets/hollowreef/textures/entity` (64x64 player-skin layout).
  The talking fish use the vanilla cod model and texture from the game.
