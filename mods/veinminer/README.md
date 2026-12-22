# Vein Miner

Crouch and break one ore or log, and every connected block of the same kind breaks too, a few per tick.

![Cutting a tree](docs/screenshots/tree-falling.png)

- **Only while crouching.** Hold sneak (Shift) while you break the block. Standing up, blocks
  break one at a time like normal.
- **Ores and logs.** Any block in the `c:ores` tag (all vanilla ores, ancient debris, and modded
  ores that use the tag) and any log or stem in `minecraft:logs`. Iron ore and deepslate iron ore
  count as the same resource. Blocks that touch only at an edge or corner count as connected.
- **Right tool only.** It works only when your tool would harvest the block: a pickaxe good
  enough for that ore, or an axe for logs.
- **Up to 32 blocks** per break, counting the one you broke, nearest first.
- **Trees lose their leaves too.** Natural leaves within 6 blocks of the cut logs go with them
  (up to 128, not counted toward the 32). They drop sticks and apples but never saplings.
  Leaves you placed yourself are left alone.
- **Drops land where you broke the first block**, so you don't chase logs down a tall tree.
- **Costs durability, not hunger.** One durability per extra ore or log (Unbreaking helps). It
  stops before your tool would break, and stops if you switch items.

## Turning it on and off

Type `/veinminer disable`, `/veinminer enable` or `/veinminer status`, no cheats needed in your own
world. Off, blocks break one at a time. Saved in `config/veinminer.json`.

Settings live as constants at the top of `VeinMiner.java`.

## Tests

- `./gradlew :veinminer:test` checks the flood fill.
- `./gradlew :veinminer:runClientGameTest` builds an iron vein, a 64-block coal cube and an oak
  in a test world, breaks one block of each as a survival player, and checks what's left,
  the drops, the pickaxe damage and that no saplings dropped.
