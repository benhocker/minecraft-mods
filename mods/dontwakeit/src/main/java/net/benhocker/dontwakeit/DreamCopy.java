package net.benhocker.dontwakeit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EndGatewayBlock;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A copy of the place round a bed, in a dimension of its own. The real one is only ever read. Nothing that could be carried
 * off comes with it: chests are copied shut and empty, and only signs, banners and skulls keep what makes them different.
 */
final class DreamCopy {
    /** How far it reaches from the bed, sideways and up and down. Past that it's black. */
    static final int WIDE = 24, HIGH = 20;
    /** Set without telling the neighbors or letting anything react: no sand falls, no TNT goes off. */
    static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS | Block.UPDATE_SKIP_ON_PLACE;
    /** Steps from the bed that are still part of the same place. */
    private static final int FAR = 64;

    /** Somewhere you can walk to from the bed: how many steps, and whether it looks like a part of the house. */
    record Spot(BlockPos pos, int steps, boolean home) {}

    final ServerLevel dream;
    final BoundingBox box;
    /** What to take away from a place in the copy to get the real one. */
    final BlockPos offset;
    final List<BlockPos> lights = new ArrayList<>();
    final List<Spot> spots;

    DreamCopy(ServerLevel real, ServerLevel dream, BlockPos bed, String tag) {
        this.dream = dream;
        // Whole chunks, so whatever goes by where a block is (the tilt of a flower) looks the same.
        offset = new BlockPos(-(bed.getX() >> 4 << 4), 0, -(bed.getZ() >> 4 << 4));
        BlockPos middle = bed.offset(offset);
        box = new BoundingBox(middle.getX() - WIDE, Math.max(dream.getMinY(), middle.getY() - HIGH), middle.getZ() - WIDE, middle.getX() + WIDE, Math.min(dream.getMaxY(), middle.getY() + HIGH), middle.getZ() + WIDE);
        clear();
        blocks(real);
        entities(real, tag);
        spots = walk(real, middle);
    }

    /** Whatever the last one left behind. */
    private void clear() {
        for (int x = -3; x <= 4; x++) for (int z = -3; z <= 4; z++) {
            LevelChunk chunk = dream.getChunk(x, z);
            LevelChunkSection[] sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) {
                if (sections[i].hasOnlyAir()) continue;
                BlockPos corner = new BlockPos(x << 4, chunk.getSectionYFromSectionIndex(i) << 4, z << 4);
                for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(15, 15, 15))) if (!box.isInside(pos) && !dream.getBlockState(pos).isAir()) dream.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
            }
        }
    }

    private void blocks(ServerLevel real) {
        for (BlockPos pos : BlockPos.betweenClosed(box.minX() - 1, box.minY() - 1, box.minZ() - 1, box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1)) {
            if (!box.isInside(pos)) {
                dream.setBlock(pos, Blocks.CONCRETE.black().defaultBlockState(), QUIETLY);
                continue;
            }
            BlockPos from = pos.subtract(offset);
            BlockState there = real.getBlockState(from), state = safe(there);
            if (dream.getBlockState(pos) != state) dream.setBlock(pos, state, QUIETLY);
            if (state.getLightEmission() > 3) lights.add(pos.immutable());
            if (!state.hasBlockEntity()) continue;
            // A new one every time, so nothing's left in it from an earlier dream.
            dream.removeBlockEntity(pos);
            BlockEntity copy = dream.getBlockEntity(pos), original = real.getBlockEntity(from);
            if (copy != null && copy.getClass() == (original == null ? null : original.getClass()) && (copy instanceof SignBlockEntity || copy instanceof BannerBlockEntity || copy instanceof SkullBlockEntity)) {
                copy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, real.registryAccess(), original.saveWithoutMetadata(real.registryAccess())));
            }
        }
    }

    /** What a block becomes: itself, unless it could burn you, take you somewhere, or was put there by the haunting. */
    private static BlockState safe(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof NetherPortalBlock || block instanceof EndPortalBlock || block instanceof EndGatewayBlock || state.is(BlockTags.FIRE)
                || BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(DontWakeIt.MOD_ID)) return Blocks.AIR.defaultBlockState();
        if (state.is(Blocks.FARMLAND)) return Blocks.MUD.defaultBlockState();       // or a jump would turn up a real carrot
        if (state.getFluidState().is(FluidTags.LAVA)) return Blocks.OBSIDIAN.defaultBlockState();
        return state;
    }

    /** Pictures, item frames and armor stands, or their being missing would be the first thing you noticed. */
    private void entities(ServerLevel real, String tag) {
        AABB area = AABB.of(box).move(-offset.getX(), 0, -offset.getZ());
        for (Entity entity : real.getEntities((Entity) null, area, e -> e instanceof HangingEntity || e instanceof ArmorStand)) {
            try {
                TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, real.registryAccess());
                if (!entity.save(out)) continue;
                CompoundTag data = out.buildResult();
                data.remove("UUID");
                data.putBoolean("Fixed", true);         // a frame can't come off the wall and drop what's in it
                BlockPos at = (entity instanceof HangingEntity hanging ? hanging.getPos() : entity.blockPosition()).offset(offset);
                if (data.contains("block_pos")) data.store("block_pos", BlockPos.CODEC, at);
                Entity copy = EntityType.create(TagValueInput.create(ProblemReporter.DISCARDING, real.registryAccess(), data), dream, new EntitySpawnRequest(EntitySpawnReason.STRUCTURE, false)).orElse(null);
                if (copy == null) continue;
                copy.snapTo(entity.getX() + offset.getX(), entity.getY(), entity.getZ() + offset.getZ(), entity.getYRot(), entity.getXRot());
                copy.addTag(tag);
                dream.addFreshEntity(copy);
            } catch (RuntimeException e) {
                // Another mod's picture that won't be copied is no reason not to sleep.
                LogUtils.getLogger().warn("Couldn't copy {} into the nightmare: {}", entity, e.toString());
            }
        }
    }

    // ---------------------------------------------------------------- where you can walk

    /** Everywhere that can be walked to from the bed and back again, through doors and up ladders, nearest first. */
    private List<Spot> walk(ServerLevel real, BlockPos bed) {
        BlockPos start = null;
        for (BlockPos pos : BlockPos.withinManhattan(bed, 3)) if (stand(pos)) {
            start = pos.immutable();
            break;
        }
        if (start == null) return List.of();
        Map<BlockPos, Integer> steps = new LinkedHashMap<>(Map.of(start, 0));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            int far = steps.get(pos) + 1;
            if (far > FAR) continue;
            List<BlockPos> next = new ArrayList<>(List.of(pos.above(), pos.below()));
            for (Direction way : Direction.Plane.HORIZONTAL) for (int up = -1; up <= 1; up++) {
                BlockPos to = pos.relative(way, 1).above(up);
                // Going up a step takes headroom over where you are, going down takes it over where you'll be.
                if (up == 0 || clear(up > 0 ? pos.above(2) : to.above(2))) next.add(to);
            }
            for (BlockPos to : next) if (!steps.containsKey(to) && stand(to)) {
                steps.put(to, far);
                queue.add(to);
            }
        }
        List<Spot> spots = new ArrayList<>();
        // Lit by somebody and under a roof: that's a house, or a mine they work in, and not the hill it's on or the cave behind it.
        steps.forEach((pos, far) -> spots.add(new Spot(pos, far, roof(pos) && real.getBrightness(LightLayer.BLOCK, pos.subtract(offset)) >= 4)));
        return spots;
    }

    private boolean stand(BlockPos pos) {
        if (pos.getX() < box.minX() + 1 || pos.getX() > box.maxX() - 1 || pos.getZ() < box.minZ() + 1 || pos.getZ() > box.maxZ() - 1 || pos.getY() <= box.minY() || pos.getY() >= box.maxY() - 1) return false;
        if (!low(pos) || !clear(pos.above())) return false;
        BlockPos below = pos.below();
        return dream.getBlockState(pos).is(BlockTags.CLIMBABLE) || !shape(pos).isEmpty() && !opens(dream.getBlockState(pos)) || !shape(below).isEmpty() || dream.getBlockState(below).is(BlockTags.CLIMBABLE);
    }

    /** Right on top of whatever's on the floor there. */
    Vec3 feet(BlockPos pos) {
        return Vec3.atBottomCenterOf(pos).add(0, low(pos) && !opens(dream.getBlockState(pos)) && !shape(pos).isEmpty() ? shape(pos).max(Direction.Axis.Y) : 0, 0);
    }

    private VoxelShape shape(BlockPos pos) {
        return dream.getBlockState(pos).getCollisionShape(dream, pos);
    }

    /** Nothing there, or something you can open. */
    private boolean clear(BlockPos pos) {
        BlockState state = dream.getBlockState(pos);
        return state.getFluidState().isEmpty() && (shape(pos).isEmpty() || opens(state) || state.is(BlockTags.CLIMBABLE));
    }

    /** The same, or only a carpet or a slab, which you stand on. */
    private boolean low(BlockPos pos) {
        return clear(pos) || dream.getFluidState(pos).isEmpty() && shape(pos).max(Direction.Axis.Y) <= 0.6;
    }

    static boolean opens(BlockState state) {
        return state.getBlock() instanceof FenceGateBlock || DoorBlock.isWoodenDoor(state) || state.getBlock() instanceof TrapDoorBlock && !state.is(Blocks.IRON_TRAPDOOR);
    }

    private boolean roof(BlockPos pos) {
        for (BlockPos up = pos.above(2); up.getY() <= box.maxY(); up = up.above()) {
            if (!(dream.getBlockState(up).getBlock() instanceof LeavesBlock) && !shape(up).isEmpty()) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- the dark

    /** What's left of a light that's gone out. */
    void putOut(BlockPos pos) {
        BlockState state = dream.getBlockState(pos), out;
        if (state.hasProperty(BlockStateProperties.LIT)) out = state.setValue(BlockStateProperties.LIT, false);
        else if (state.isCollisionShapeFullBlock(dream, pos)) out = Blocks.CONCRETE.gray().defaultBlockState();
        else out = state.getFluidState().createLegacyBlock();
        dream.setBlock(pos, out, QUIETLY);
    }
}
