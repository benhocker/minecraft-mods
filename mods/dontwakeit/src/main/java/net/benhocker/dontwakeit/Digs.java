package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.mojang.serialization.Codec;
import net.benhocker.dontwakeit.HelpState.Member;
import net.benhocker.dontwakeit.Hearing.Want;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/**
 * What a helper may break. Only rock, ore and trees that were always there: never anything a player put down, never close to
 * anything anybody built, and never where it would let lava in or drop somebody down a hole. When it can't be sure, no.
 */
public final class Digs {
    /** What players have put down in a chunk that would otherwise look as if it had always been there. */
    static final AttachmentType<List<Long>> PLACED = AttachmentRegistry.create(DontWakeIt.id("placed"), b -> b.persistent(Codec.LONG.listOf()));
    /** Blocks around a bed, and around anything built, that they leave alone. */
    private static final int HOME = 24, BUILT = 6;
    /** Uses a tool has left when it's time to think about another. */
    static final int THIN = 8;
    private static final double REACH = 4.7, TREE = 7.5;

    /** Something to get, how many more of it, and whether they've said there's none about. */
    public static final class Job {
        public final Want want;
        int left;
        boolean said;

        Job(Want want, int amount) {
            this.want = want;
            left = amount > 0 ? amount : switch (want) {
                case ORE -> 1000;       // until they're told to stop
                case STONE -> 32;
                case WOOD -> 12;
                default -> 8;
            };
        }
    }

    /** What to dig, and where to stand to do it. */
    public record Find(BlockPos pos, BlockPos from) {}

    private Digs() {}

    static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player instanceof ServerPlayer && level instanceof ServerLevel world && player.getItemInHand(hand).getItem() instanceof BlockItem item && natural(item.getBlock().defaultBlockState())) {
                // Whether it went down is only known afterwards, and it's in one of two places.
                for (BlockPos pos : new BlockPos[] {hit.getBlockPos(), hit.getBlockPos().relative(hit.getDirection())}) {
                    BlockState before = world.getBlockState(pos);
                    Haunt.later(world.getServer(), 1, () -> {
                        if (world.getBlockState(pos) != before && world.getBlockState(pos).is(item.getBlock())) placed(world, pos);
                    });
                }
            }
            return InteractionResult.PASS;
        });
    }

    static void placed(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkAt(pos);
        List<Long> all = new ArrayList<>(chunk.getAttachedOrElse(PLACED, List.of()));
        if (all.contains(pos.asLong())) return;
        all.add(pos.asLong());
        chunk.setAttached(PLACED, List.copyOf(all));
    }

    /** The game's own list of blocks for each. */
    private static final Map<Want, TagKey<Block>> LISTS = new EnumMap<>(Want.class);

    static {
        for (Want want : Want.values()) LISTS.put(want, switch (want) {
            case ORE -> BlockTags.ORES;
            case STONE -> BlockTags.BASE_STONE_OVERWORLD;
            case WOOD -> BlockTags.LOGS;
            default -> TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace(want.name().toLowerCase(Locale.ROOT) + "_ores"));
        });
    }

    public static boolean wants(Want want, BlockState state) {
        return state.is(LISTS.get(want));
    }

    /** One of each, to see whether there's a tool for it. */
    private static BlockState sample(Want want) {
        return (switch (want) {
            case ORE, COAL -> Blocks.COAL_ORE;
            case IRON -> Blocks.IRON_ORE;
            case COPPER -> Blocks.COPPER_ORE;
            case GOLD -> Blocks.GOLD_ORE;
            case REDSTONE -> Blocks.REDSTONE_ORE;
            case LAPIS -> Blocks.LAPIS_ORE;
            case DIAMOND -> Blocks.DIAMOND_ORE;
            case EMERALD -> Blocks.EMERALD_ORE;
            case STONE -> Blocks.STONE;
            case WOOD -> Blocks.OAK_LOG;
        }).defaultBlockState();
    }

    private static boolean rock(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || wants(Want.ORE, state) || state.is(BlockTags.DIRT) || state.is(Blocks.GRAVEL) || state.is(Blocks.BEDROCK) || state.is(Blocks.CALCITE) || state.is(Blocks.DRIPSTONE_BLOCK);
    }

    private static boolean natural(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || wants(Want.ORE, state) || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(Blocks.SWEET_BERRY_BUSH);
    }

    // ---------------------------------------------------------------- what they leave alone

    /** Whether it's somebody's: anything built near it, a bed, a village. */
    public static boolean somebodys(ServerLevel level, BlockPos pos, ServerPlayer player, int around) {
        ServerPlayer.RespawnConfig bed = player.getRespawnConfig();
        if (bed != null && bed.respawnData().dimension().equals(level.dimension()) && bed.respawnData().pos().closerThan(pos, HOME)) return true;
        if (level.isVillage(pos) || Lull.near(player, 80)) return true;
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-around, -around, -around), pos.offset(around, around, around))) if (made(level, near)) return true;
        return false;
    }

    static boolean made(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;
        return state.hasBlockEntity() || state.is(BlockTags.PLANKS) || state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS) || state.is(BlockTags.BEDS) || state.is(BlockTags.WOOL) || state.is(BlockTags.FENCES)
                || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.WALLS) || state.is(BlockTags.STAIRS) || state.is(BlockTags.SLABS) || state.is(BlockTags.RAILS) || state.is(BlockTags.CROPS)
                || state.is(Blocks.CRAFTING_TABLE) || state.is(Blocks.FARMLAND) || state.is(Blocks.HAY_BLOCK) || state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE) || state.is(Blocks.BRICKS)
                || state.is(BlockTags.STONE_BRICKS) || state.is(Blocks.LADDER) || state.is(Blocks.COBBLESTONE);
    }

    static boolean allowed(ServerLevel level) {
        return level.getGameRules().get(GameRules.MOB_GRIEFING);
    }

    static boolean placedByHand(ServerLevel level, BlockPos pos) {
        return level.getChunkAt(pos).getAttachedOrElse(PLACED, List.of()).contains(pos.asLong());
    }

    /** Whether this one may go. */
    public static boolean may(HelperEntity body, ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.level();
        BlockState state = level.getBlockState(pos);
        if (!allowed(level) || !natural(state) || state.hasBlockEntity() || level.dimension().equals(Mine.LEVEL) || Nightmare.in(player) || placedByHand(level, pos)) return false;
        // Nobody's footing, theirs least of all, and no hole anybody could fall a long way down.
        for (var who : List.of(body, player)) if (pos.getY() < who.getBlockY() && Math.abs(pos.getX() + 0.5 - who.getX()) < 1.6 && Math.abs(pos.getZ() + 0.5 - who.getZ()) < 1.6) return false;
        if (level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty() && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) return false;
        if (level.getBlockState(pos.above()).getBlock() instanceof FallingBlock) return false;
        for (Direction way : Direction.values()) if (!level.getFluidState(pos.relative(way)).isEmpty()) return false;
        if (state.is(BlockTags.LEAVES)) {
            if (state.getValue(LeavesBlock.PERSISTENT)) return false;
        } else if (state.is(BlockTags.LOGS) ? !tree(level, pos) : !solid(level, pos)) return false;
        return !somebodys(level, pos, player, BUILT);
    }

    /** Whether there's a tree on top of it, one that grew. */
    private static boolean tree(ServerLevel level, BlockPos log) {
        for (int up = 0; up < 14; up++) {
            BlockPos pos = log.above(up);
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
                BlockState state = level.getBlockState(near);
                if (state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT) && !state.getValue(LeavesBlock.PERSISTENT)) return true;
            }
            if (!level.getBlockState(pos.above()).is(BlockTags.LOGS)) return false;
        }
        return false;
    }

    /** Whether it's part of a hill rather than of a wall: a wall one block thick has eight of its own round each. */
    private static boolean solid(ServerLevel level, BlockPos pos) {
        int rock = -1;
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) if (rock(level.getBlockState(near))) rock++;
        return rock >= 11;
    }

    // ---------------------------------------------------------------- finding it and getting it

    /** The best place in their bag to look for something to break this with; -1 for bare hands, or -2 if it can't be done. */
    public static int tool(Member member, BlockState state) {
        int best = state.requiresCorrectToolForDrops() ? -2 : -1;
        float fast = 1;
        for (int i = 0; i < member.bag.getContainerSize(); i++) {
            ItemStack stack = member.bag.getItem(i);
            if (stack.isEmpty() || state.requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(state) || stack.getDestroySpeed(state) <= fast) continue;
            fast = stack.getDestroySpeed(state);
            best = i;
        }
        return best;
    }

    static boolean equipped(Member member, Want want) {
        return tool(member, sample(want)) != -2;
    }

    /** Starts making a pickaxe that would do, if they've the stuff for one. */
    static boolean makePick(Member member, Want want) {
        return Crafts.another(member, "pickaxe", stack -> stack.isCorrectToolForDrops(sample(want)));
    }

    /** Takes one of these out of their bag. Empty if there's none. */
    public static ItemStack one(Member member, Predicate<ItemStack> which) {
        for (int i = 0; i < member.bag.getContainerSize(); i++) if (!member.bag.getItem(i).isEmpty() && which.test(member.bag.getItem(i))) return member.bag.removeItem(i, 1);
        return ItemStack.EMPTY;
    }

    public static double reach(Want want) {
        return want == Want.WOOD ? TREE : REACH;
    }

    /** The nearest of what they're after that they can see, or nearly, and get to. */
    public static Find find(HelperEntity body, ServerPlayer player, Want want, Set<BlockPos> not) {
        ServerLevel level = player.level();
        Member member = body.member();
        BlockPos from = body.blockPosition();
        List<BlockPos> all = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(from.offset(-14, -4, -14), from.offset(14, 6, 14))) {
            BlockState state = level.getBlockState(pos);
            if (wants(want, state) && !not.contains(pos) && pos.closerThan(player.blockPosition(), 20) && open(level, pos)) all.add(pos.immutable());
        }
        all.sort(Comparator.comparingDouble(pos -> pos.distSqr(from)));
        int tried = 0;
        for (BlockPos pos : all.subList(0, Math.min(24, all.size()))) {
            if (tool(member, level.getBlockState(pos)) == -2 || !may(body, player, pos)) continue;
            if (body.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) < reach(want)) return new Find(pos, from);
            BlockPos stand = beside(body, level, pos, reach(want));
            if (stand != null) return new Find(pos, stand);
            if (++tried >= 6) break;
        }
        return null;
    }

    /** Somewhere to stand and reach it from, that there's a way to. The game's own idea of going to a solid block is to stand on top of the hill it's in. */
    private static BlockPos beside(HelperEntity body, ServerLevel level, BlockPos pos, double reach) {
        List<BlockPos> spots = new ArrayList<>();
        for (BlockPos spot : BlockPos.betweenClosed(pos.offset(-4, -5, -4), pos.offset(4, 2, 4))) {
            if (Vec3.atBottomCenterOf(spot).add(0, 1.62, 0).distanceTo(Vec3.atCenterOf(pos)) < reach - 0.6 && Spots.canStand(level, spot)) spots.add(spot.immutable());
        }
        spots.sort(Comparator.comparingDouble(spot -> spot.distSqr(pos)));
        for (int i = 0; i < Math.min(3, spots.size()); i++) {
            var path = body.getNavigation().createPath(spots.get(i), 0);
            if (path != null && path.canReach()) return spots.get(i);
        }
        return null;
    }

    /** Within a few blocks of the open: near enough to have seen a corner of it. */
    private static boolean open(ServerLevel level, BlockPos pos) {
        for (Direction way : Direction.values()) for (int i = 1; i <= 3; i++) if (level.getBlockState(pos.relative(way, i)).isAir()) return true;
        return false;
    }

    /** It's out. What it drops goes in their bag, and what won't fit on the ground. */
    public static void take(HelperEntity body, ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.level();
        Member member = body.member();
        BlockState state = level.getBlockState(pos);
        int slot = tool(member, state);
        ItemStack tool = slot < 0 ? ItemStack.EMPTY : member.bag.getItem(slot);
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, body, tool);
        level.destroyBlock(pos, false, body);
        boolean full = false;
        for (ItemStack drop : drops) {
            int count = drop.getCount();
            ItemStack rest = member.bag.addItem(drop);
            if (member.job != null && wants(member.job.want, state)) member.job.left -= count;
            if (rest.isEmpty()) continue;
            Block.popResource(level, pos, rest);
            full = true;
        }
        if (!tool.isEmpty()) {
            String name = tool.getHoverName().getString().toLowerCase(Locale.ROOT);
            var kind = tool.getItem();
            tool.hurtAndBreak(1, level, null, item -> Helpers.say(player, member, "there goes my " + name));
            if (tool.isEmpty() || tool.isDamageableItem() && tool.getMaxDamage() - tool.getDamageValue() <= THIN) Crafts.worn(member, kind);
            member.bag.setChanged();
        }
        if (member.job == null) return;
        if (full) {
            member.job = null;
            member.craft = null;
            Helpers.say(player, member, "my bag's full. want some of this?");
        } else if (member.job.left <= 0) {
            String what = member.job.want.name().toLowerCase(Locale.ROOT);
            member.job = null;
            Helpers.say(player, member, member.craft != null && !member.craft.own ? "got the " + what : "got your " + what + ". it's in my bag");
        }
    }

    /** Nothing like that here. Said once, and they'll keep an eye out. */
    public static void none(ServerPlayer player, Member member) {
        if (member.job == null || member.job.said) return;
        member.job.said = true;
        String what = member.job.want == Want.ORE ? "anything worth digging" : "any " + member.job.want.name().toLowerCase(Locale.ROOT);
        Helpers.say(player, member, "don't see " + what + " here that isn't somebody's. keep going, i'll grab it when i do");
    }

    /** A torch where they're standing, if it's dark and they've got one. */
    public static void light(HelperEntity body) {
        if (!(body.level() instanceof ServerLevel level) || !allowed(level) || !body.onGround()) return;
        BlockPos pos = body.blockPosition();
        BlockState torch = Blocks.TORCH.defaultBlockState();
        if (level.getBrightness(LightLayer.BLOCK, pos) > 3 || level.getBrightness(LightLayer.SKY, pos) > 3 || !level.getBlockState(pos).isAir() || !torch.canSurvive(level, pos)) return;
        if (!one(body.member(), stack -> stack.is(Items.TORCH)).isEmpty()) level.setBlockAndUpdate(pos, torch);
    }
}
