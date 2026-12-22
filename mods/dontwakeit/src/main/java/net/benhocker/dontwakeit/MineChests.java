package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.benhocker.dontwakeit.item.KeepsakeItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** The chests in the mine, 50 to 70 blocks' walk from one to the next. Filled once, when they're put there, and never again. */
final class MineChests {
    private static final Item[] IRON = {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
            DIAMOND = {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};
    private static final Item[] FOOD = {Items.BREAD, Items.COOKED_BEEF, Items.BAKED_POTATO, Items.GOLDEN_CARROT};

    private MineChests() {}

    /** Puts them in empty corners only: in a mine somebody's been down already, everything they built stays. */
    static List<BlockPos> place(ServerLevel mine, MineState state) {
        List<BlockPos> chests = new ArrayList<>();
        Random random = new Random(mine.getRandom().nextLong());
        for (int floor = 0; floor < Mine.FLOORS; floor++) {
            int on = floor;
            for (int cell : state.floors.get(floor).spread(c -> Mine.special(state, on, c))) {
                BlockPos at = corner(mine, Mine.middle(floor, cell));
                if (at == null) continue;
                chests.add(at);
                if (mine.getBlockState(at).is(Blocks.CHEST)) continue;
                mine.setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, at.getX() < Mine.middle(floor, cell).getX() ? Direction.EAST : Direction.WEST));
                if (mine.getBlockEntity(at) instanceof ChestBlockEntity chest) for (ItemStack stack : loot(mine, floor, random)) {
                    int slot = random.nextInt(27);
                    while (!chest.getItem(slot).isEmpty()) slot = (slot + 1) % 27;
                    chest.setItem(slot, stack);
                }
            }
        }
        return chests;
    }

    /** An empty corner of a cell, or one with a chest in already: ours, if the game went down before it was written that they're here. */
    private static BlockPos corner(ServerLevel mine, BlockPos middle) {
        mine.getChunk(middle);
        for (int out : new int[] {3, 1}) for (int z : new int[] {out, -out}) for (int x : new int[] {-out, out}) {
            BlockPos at = middle.offset(x, 0, z);
            BlockState there = mine.getBlockState(at);
            // The far corners are only part of the cell if it's a room.
            if (out == 3 && !Spots.canStand(mine, at.offset(-Integer.signum(x), 0, 0))) continue;
            if (there.is(Blocks.CHEST) || there.isAir() && Spots.canStand(mine, at) && mine.getEntities(null, new AABB(at)).isEmpty()) return at;
        }
        return null;
    }

    private static List<ItemStack> loot(ServerLevel mine, int floor, Random random) {
        List<ItemStack> loot = new ArrayList<>();
        loot.add(some(Items.IRON_INGOT, 3, 9, random));
        loot.add(some(Items.TORCH, 8, 24, random));
        loot.add(some(FOOD[random.nextInt(FOOD.length)], 3, 8, random));
        if (random.nextInt(10) < 6 + floor) loot.add(some(Items.GOLD_INGOT, 2, 6 + 2 * floor, random));
        if (random.nextInt(10) < 3 + 3 * floor) loot.add(some(Items.DIAMOND, 1, 2 + floor, random));
        if (random.nextInt(10) < 3 + floor) loot.add(some(Items.GOLDEN_APPLE, 1, 1 + floor / 2, random));
        if (random.nextInt(10) < 4 + floor) loot.add(enchanted(mine, Items.BOOK, floor));
        if (random.nextInt(4) == 0) loot.add(KeepsakeItem.random(mine.getRandom()));
        // Eight in ten have armor, and further down now and then two pieces. Diamond: one in ten at the top, half, then nearly all.
        int pieces = random.nextInt(10) < 8 ? 1 + (random.nextInt(6) < floor ? 1 : 0) : 0;
        for (int i = 0; i < pieces; i++) loot.add(enchanted(mine, (random.nextInt(10) < 1 + 4 * floor ? DIAMOND : IRON)[random.nextInt(4)], floor));
        return loot;
    }

    private static ItemStack some(Item item, int least, int most, Random random) {
        return new ItemStack(item, random.nextInt(least, most + 1));
    }

    private static ItemStack enchanted(ServerLevel mine, Item item, int floor) {
        var kinds = mine.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.IN_ENCHANTING_TABLE);
        return EnchantmentHelper.enchantItem(mine.getRandom(), new ItemStack(item), 10 + 8 * floor + mine.getRandom().nextInt(6), mine.registryAccess(), kinds);
    }
}
