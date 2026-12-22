package net.benhocker.dontwakeit;

import net.minecraft.world.item.ItemStack;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** What the tests share. They're in the mod's own package so they can reach its insides. */
final class Kit {
    private Kit() {}

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void log(String line) {
        System.out.println("[dontwakeit-test] " + line);
    }

    static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    static HauntState state(MinecraftServer server) {
        return HauntState.get(server);
    }

    static void goTo(MinecraftServer server, double x, double y, double z, float yaw, float pitch) {
        player(server).teleportTo(player(server).level(), x, y, z, Set.of(), yaw, pitch, true);
    }

    /** Waits until the server agrees, or fails. Returns how many ticks it took. */
    static int until(ClientGameTestContext context, TestServerContext server, int ticks, String what, Predicate<MinecraftServer> ready) {
        for (int i = 0; i < ticks; i++) {
            if (server.computeOnServer(ready::test)) return i;
            context.waitTick();
        }
        throw new AssertionError("still waiting after " + ticks + " ticks for " + what);
    }

    static int count(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    static void box(ServerLevel level, BlockPos a, BlockPos b, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(a, b)) level.setBlockAndUpdate(pos, block.defaultBlockState());
    }

    /** A 9x9 plank house with a door in the middle of the south wall, its floor's corner at this block. */
    static void house(ServerLevel level, BlockPos corner) {
        box(level, corner, corner.offset(8, 5, 8), Blocks.OAK_PLANKS);
        box(level, corner.offset(1, 1, 1), corner.offset(7, 4, 7), Blocks.AIR);
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        level.setBlock(corner.offset(4, 1, 8), door, 2 | 16);
        level.setBlock(corner.offset(4, 2, 8), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2 | 16);
        level.setBlockAndUpdate(corner.offset(1, 3, 4), Blocks.GLOWSTONE.defaultBlockState());
    }

    /** Every chest in the mine and everything in it. */
    static String chests(net.minecraft.server.MinecraftServer server) {
        StringBuilder all = new StringBuilder();
        for (net.minecraft.core.BlockPos pos : Mine.state(server).chests) {
            all.append(pos.toShortString()).append(':');
            if (Mine.level(server).getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) for (int i = 0; i < chest.getContainerSize(); i++) {
                if (!chest.getItem(i).isEmpty()) all.append(i).append('=').append(chest.getItem(i)).append(enchantments(chest.getItem(i))).append(' ');
            }
            all.append('\n');
        }
        return all.toString();
    }

    /** In order of name: the game doesn't keep them in any. */
    private static List<String> enchantments(ItemStack stack) {
        var on = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentsForCrafting(stack);
        return on.keySet().stream().map(e -> e.getRegisteredName() + " " + on.getLevel(e)).sorted().toList();
    }
}
