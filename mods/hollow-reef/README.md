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
- **Drifter**: stalks the nearest player it can see within 16 blocks. It freezes while you look
  at it, and a second and a half after you look away it shuffles toward you (slower than you
  walk), 6 damage a hit. It stays on the seabed: it can't swim up, won't follow you onto a roof
  or ledge, and doesn't teleport behind you. Spawn egg in the Spawn Eggs tab.
- **Head Cook** (boss, 300 HP): normal weapons pass straight through him.
- **Spatula Map**: a compass map, torn in three. It's in the starter kit (and given on your
  first Hollow Shell trip; craft another from compass + paper, it remembers your pieces). One
  **Spatula Map Piece** is in a chest at each of three places, with good loot and food
  (diamonds, golden apples, an enchanted golden apple, a trident, a turtle helmet, a diamond
  chestplate, cooked food, Reef Burgers...): the **Sunken Ship** (a wrecked hull, swim in through
  the hole in the side), the **Coral Ruins** (a ring of prismarine pillars, chest on the altar)
  and the **Broken Lighthouse** (climb the ladder inside, chest at the top).
  Until you have all three, the needle points at the nearest missing piece; a piece is pasted
  into your map the moment you pick it up. With all three it points at the Heirloom Spatula: on
  the seabed at the cave entrance (a lantern on a cobblestone cairn), and once you're down the
  hole at the chest. While you hold it the action bar reads out the distance and which way to
  turn; right-click lists which pieces you've found. Outside the reef the needle spins.
  It replaces the old Reef Compass. Reefs made before this update get the three places built the
  next time you're in the reef.
- **Dying**: when you respawn, the starter kit comes back (armor goes on, tools, iron blocks,
  planks and golden carrots are topped up to their kit amounts, plus the Spatula Map), and
  everything you still have (with keepInventory) is repaired to full durability. The map pieces
  you've found are kept. Only for players who started with the kit; Hollow Shell visitors get the
  map back. Off when the mod is switched off.
- **Underwater Overworld**: while Hollow Reef is on, every newly generated Overworld chunk is
  filled with water from the ground up to y=128 (sea level is normally 63), so plains and hills
  are deep underwater and only tall mountains stick out as islands. Caves stay dry until you
  open them. Chunks that already exist aren't touched, so in an old world the flood starts where
  you haven't been yet, with a wall of water at the edge. The Nether and the End stay as they are.
  Change the height with `"flood_level"` in `config/hollowreef.json` (restart the game after).
- **On/off switch**: Hollow Reef is **off until you turn it on**. "Hollow Reef: On/Off" button in the pause menu (single-player), or
  `/hollowreef enable|disable|status`. Off sends anyone in the reef up to the Overworld, the
  Hollow Shell stops working, new worlds don't start in the reef and new Overworld chunks
  generate dry. The reef is kept for when
  you switch it back on. Saved in `config/hollowreef.json`.

## How to play

0. **Turn it on first**, in any world: Esc, then "Hollow Reef: Off" so it reads On (or
   `/hollowreef enable`). It stays on for every world until you switch it off.
1. **New world:** a few ticks after you first join, you're moved into the reef inside the
   pineapple house (built at 0,0) with iron armor, an iron pickaxe, axe and shovel, 32 iron blocks, planks, a stack of 64 golden carrots and the Spatula Map. You
   respawn there too.
   **A world you've already played:** nothing happens on join. Craft a Hollow Shell and use it;
   your first trip down puts you at the pineapple house (no starter kit).
2. The diner is the red and white building a short swim from the house. Chests hold cod, kelp, bread and coal. Cod + kelp makes 2 raw
   patties, cook them in a smoker, then patty + bread + dried kelp makes a Reef Burger.
3. Eat or serve 5 Reef Burgers and the Head Cook appears. Only the Heirloom Spatula hurts him.
   Follow the Spatula Map's needle to the Sunken Ship, Coral Ruins and Broken Lighthouse, take the
   map piece from each, and follow the Spatula Map to the cave: the spatula is in a chest at the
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

- `./gradlew :hollow-reef:runClientGameTest` plays through it in a real client: off by default, first join and
  kit, the Spatula Map, customers arriving and paying, the three fish, a fish answering chat, the Head
  Cook ignoring a diamond sword but not the spatula, the cave chest and Drifters, a Drifter staying on the seabed under you, the three map
  sites and their loot, the kit coming back repaired after a death, the map's needle, the on/off switch, the flooded Overworld, and the Hollow Shell back to the Overworld. Screenshots go to `build/run/clientGameTest/screenshots`.

## Tuning

- Stalker: `DrifterEntity.StalkGoal` (the watch cone is the `0.6` in `isWatchedBy`, the delay
  before it moves is `REACTION_TICKS`; speed and sight range are in `createDrifterAttributes`).
- Drifter spawn rate: `weight` in `data/hollowreef/worldgen/biome/hollow_reef.json`.
- Looks: the entity textures in `assets/hollowreef/textures/entity` (64x64 player-skin layout).
  The talking fish use the vanilla cod model and texture from the game.
