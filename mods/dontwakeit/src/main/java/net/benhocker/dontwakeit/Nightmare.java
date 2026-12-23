package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.benhocker.dontwakeit.DreamCopy.Spot;
import net.benhocker.dontwakeit.block.WallMarkBlock;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.benhocker.dontwakeit.entity.TownsfolkEntity;
import net.benhocker.dontwakeit.item.KeepsakeItem;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;

/**
 * Some nights you wake up in your own house and it isn't. One thing in it is wrong. He's looking for you while you look for
 * that, and it doesn't stay where it is. Each one you find puts out some of the lights and brings him back quicker.
 *
 * <p>It's all in a dimension of its own, and nothing there can be broken, placed, opened or carried out. A dream that's
 * interrupted, by a crash or by leaving the game, is over: you're back at your bed with what you had.
 */
public final class Nightmare {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, DontWakeIt.id("nightmare"));
    /** Where they fell asleep. Kept with the player, so there's always a way back. */
    static final AttachmentType<GlobalPos> BED = AttachmentRegistry.create(DontWakeIt.id("bed"), b -> b.persistent(GlobalPos.CODEC).copyOnDeath());
    /** Signs there have to have been first. */
    private static final int WARNED = 3;
    /** Ticks: until he comes, until the thing that's wrong shows itself a little, until it moves, and until it's morning anyway. */
    static final int COMES = 300, SHOWS = 900, MOVES = 1500, MORNING = 20 * 60 * 7;

    enum Kind { DOOR, SIGN, SKULL, ROSE, CHAIR, HATCH, TALLY }

    /** The one going on now. Never saved. There's one player, so there's only ever one. */
    static final class Dream {
        final UUID who;
        final DreamCopy copy;
        final String tag;
        final BlockPos start;
        final List<Spot> home;
        /** How many there are to find, and how many they have. */
        final int need, lit;
        int found, time, placed, minerAt = COMES;
        boolean caught;
        /** The blocks of what's wrong now, and what was there. */
        final Map<BlockPos, BlockState> wrong = new LinkedHashMap<>();
        Kind kind;
        final Set<Kind> used = EnumSet.noneOf(Kind.class);

        Dream(UUID who, DreamCopy copy, String tag, List<Spot> home) {
            this.who = who;
            this.copy = copy;
            this.tag = tag;
            this.home = home;
            lit = copy.lights.size();
            start = copy.spots.getFirst().pos();
            need = home.size() < 30 ? 2 : home.size() < 150 ? 3 : 4;
        }

        /** Walking is 4.3 blocks a second. He starts at about 2.6, less in a small house, and by the last one he's as quick as you. */
        double pace() {
            return (home.size() < 30 ? 0.48 : 0.55) + 0.36 * found / (need - 1);
        }
    }

    static Dream dream;

    private Nightmare() {}

    static void register() {
        // He's still in bed when this is called, and has been for long enough only if the night's over.
        EntitySleepEvents.STOP_SLEEPING.register((entity, pos) -> {
            if (entity instanceof ServerPlayer player && player.isSleepingLongEnough() && due(player)) {
                Haunt.later(player.level().getServer(), 1, () -> {
                    if (due(player)) begin(player);
                });
            }
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer player) || !in(player)) return true;
            player.setHealth(player.getMaxHealth());
            player.clearFire();
            if (dream != null && !dream.caught) Catch.take(player);
            return false;
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> !in(player));
        AttackBlockCallback.EVENT.register((player, level, hand, pos, way) -> {
            if (!in(player)) return InteractionResult.PASS;
            touch(player, pos);
            return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!in(player)) return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            if (touch(player, pos)) return InteractionResult.SUCCESS;
            // Doors open as long as nothing in the hand gets used on them instead.
            if (DreamCopy.opens(level.getBlockState(pos)) && !player.isSecondaryUseActive()) return InteractionResult.PASS;
            return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack held = player.getItemInHand(hand);
            return !in(player) || held.has(DataComponents.FOOD) || held.is(Things.KEEPSAKES) ? InteractionResult.PASS : InteractionResult.FAIL;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> in(player) ? InteractionResult.FAIL : InteractionResult.PASS);
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> in(player) && !(entity instanceof MinerEntity) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    static void forget() {
        dream = null;
    }

    public static boolean in(Entity entity) {
        return entity.level().dimension().equals(LEVEL);
    }

    // ---------------------------------------------------------------- falling into it, and waking

    private static boolean due(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        HauntState state = HauntState.get(server);
        return Haunt.active(server) && Haunt.inOverworld(player) && player.isAlive() && !player.isCreative() && !player.isSpectator() && state.signs >= (Pace.action() ? 1 : WARNED)
                && (Haunt.clock(server) >= state.nextNightmare || Pace.action() && state.nextNightmare > Haunt.clock(server) + Haunt.DAY / 2) && server.overworld().getGameTime() >= state.nextCatch;
    }

    /** False if there isn't enough of a house here to be frightened in. */
    static boolean begin(ServerPlayer player) {
        if (!Haunt.inOverworld(player) || dream != null) return false;
        MinecraftServer server = player.level().getServer();
        HauntState state = HauntState.get(server);
        ServerLevel real = player.level(), level = server.getLevel(LEVEL);
        String tag = "dontwakeit_dream_" + real.getGameTime();
        DreamCopy copy = new DreamCopy(real, level, player.blockPosition(), tag);
        List<Spot> home = copy.spots.stream().filter(Spot::home).toList();
        if (home.size() < 8) home = copy.spots.stream().filter(s -> s.steps() <= 24).toList();
        if (home.size() < 2) return false;
        Hunt.clear(server);
        dream = new Dream(player.getUUID(), copy, tag, home);
        player.closeContainer();
        player.stopRiding();
        player.setAttached(BED, GlobalPos.of(real.dimension(), player.blockPosition()));
        Cue.send(player, Cue.Kind.BLACKOUT, 50);
        toStart(player);
        if (!place(player)) {
            leave(player, null);
            return false;
        }
        // Asleep every other night at the most, or at the quicker pace every night there's been nothing else.
        state.nextNightmare = Haunt.clock(server) + (Pace.action() ? Haunt.DAY / 2 : Haunt.DAY * (state.level() >= 3 ? 1 : 2) + player.getRandom().nextInt((int) Haunt.DAY));
        Haunt.happened("nightmare");
        state.save(server);
        Scares.arrived(player);
        Haunt.later(server, 50, () -> say(player, "You wake up. It's still dark, and the house is listening."));
        Haunt.later(server, 130, () -> say(player, "Something in here isn't yours. Find what's wrong and touch it, before he finds you."));
        return true;
    }

    private static void say(ServerPlayer player, String words) {
        if (in(player)) Haunt.tell(player, words);
    }

    private static void toStart(ServerPlayer player) {
        player.resetFallDistance();
        player.teleportTo(dream.copy.dream, dream.start.getX() + 0.5, dream.start.getY(), dream.start.getZ() + 0.5, Set.of(), player.getYRot(), 0, true);
    }

    /** Back beside the real bed, with everything they brought, whether or not there's a dream going on. */
    static void leave(ServerPlayer player, String words) {
        MinecraftServer server = player.level().getServer();
        List<ItemStack> dropped = new ArrayList<>();
        for (ItemEntity item : server.getLevel(LEVEL).getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(ItemEntity.class), e -> true)) {
            dropped.add(item.getItem().copy());
            item.discard();
        }
        GlobalPos bed = bed(player);
        ServerLevel level = server.getLevel(bed.dimension());
        level.getChunk(bed.pos());
        BlockPos safe = Spots.safe(level, bed.pos(), 6);
        if (safe == null) safe = Spots.surface(level, bed.pos().getX(), bed.pos().getZ());
        dream = null;
        player.stopRiding();
        player.resetFallDistance();
        player.teleportTo(level, safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5, Set.of(), player.getYRot(), 0, true);
        player.removeAttached(BED);
        tidy(server, null);
        for (ItemStack stack : dropped) player.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);
        if (words != null) Haunt.tell(player, words);
    }

    /** The real bed, even from inside the dream. */
    static GlobalPos bed(ServerPlayer player) {
        GlobalPos bed = player.getAttached(BED);
        if (bed != null && player.level().getServer().getLevel(bed.dimension()) != null) return bed;
        return GlobalPos.of(Level.OVERWORLD, player.level().getServer().overworld().getRespawnData().pos());
    }

    /** He has them. The dream stops where it is until they come to in the mine. */
    static void caught(ServerPlayer player) {
        if (dream == null || !in(player)) return;
        dream.caught = true;
        dream.time = MORNING - 100;         // if that never happens, this ends it
    }

    // ---------------------------------------------------------------- while it's going on

    static void tick(ServerPlayer player, HauntState haunt) {
        MinecraftServer server = player.level().getServer();
        if (!in(player)) {
            // Out by some other way: that's awake too.
            if (dream != null && dream.who.equals(player.getUUID())) {
                dream = null;
                tidy(server, null);
            }
            if (player.hasAttached(BED)) player.removeAttached(BED);
            return;
        }
        // The game was closed in the middle of one. What they'd dropped takes a moment to load.
        if (dream == null && haunt.enabled && player.tickCount < 40) return;
        if (dream == null || !haunt.enabled) {
            leave(player, dream == null ? "You wake up in your own bed. It was a dream." : null);
            return;
        }
        Dream d = dream;
        if (server.getTickCount() % 5 == 0) tidy(server, player);
        if (!d.copy.box.isInside(player.blockPosition())) toStart(player);
        if (++d.time > MORNING) {
            leave(player, "You wake up properly. Morning has got in round the door.");
            return;
        }
        if (d.caught) return;
        ServerLevel level = d.copy.dream;
        int age = d.time - d.placed;
        BlockPos at = d.wrong.keySet().iterator().next();
        // It hums. After a while you can see it, too; and after a while longer it isn't there any more.
        if (age % 80 == 40) Haunt.hear(player, Things.TOOL_HUM, Vec3.atCenterOf(at), 1.6f, 0.6f);
        if (age > SHOWS && age % 8 == 0) level.sendParticles(ParticleTypes.SOUL, at.getX() + 0.5, at.getY() + 0.7, at.getZ() + 0.5, 2, 0.25, 0.3, 0.25, 0.01);
        if (age > MOVES && age % 20 == 0 && d.wrong.keySet().stream().noneMatch(pos -> Spots.seen(player, Vec3.atCenterOf(pos)))) {
            place(player);
            Haunt.tell(player, "Something in the house has moved.");
        }
        if (d.time >= d.minerAt && d.time % 20 == 0 && Hunt.all(level).isEmpty()) miner(player);
    }

    /** He comes from a good way off, out of sight. In a house with nowhere to come from he starts outside it. */
    private static void miner(ServerPlayer player) {
        Vec3 at = unseen(player);
        if (at == null) {
            BlockPos outside = Spots.stand(player.level(), player, 8, 20, 180, false);
            if (outside == null) return;
            at = Vec3.atBottomCenterOf(outside);
        }
        MinerEntity miner = Hunt.spawnAt(player, MinerEntity.Mode.HUNT, at);
        if (miner != null) miner.search(dream.pace());
    }

    /** Somewhere in the house they can't see: 14 blocks off, or else the furthest there is that's more than 6. Null if there's nowhere. */
    public static Vec3 unseen(ServerPlayer player) {
        if (dream == null) return null;
        List<BlockPos> from = new ArrayList<>(dream.copy.spots.stream().map(Spot::pos).filter(p -> p.distSqr(player.blockPosition()) > 6 * 6 && !Spots.seen(player, Vec3.atCenterOf(p.above()))).toList());
        if (from.isEmpty()) return null;
        List<BlockPos> far = from.stream().filter(p -> p.distSqr(player.blockPosition()) > 14 * 14).toList();
        return dream.copy.feet(!far.isEmpty() ? far.get(player.getRandom().nextInt(far.size())) : from.stream().max(java.util.Comparator.comparingDouble(p -> p.distSqr(player.blockPosition()))).get());
    }

    /** Somewhere for him to look next: within ten blocks of them. Null if there's nowhere. */
    public static BlockPos near(ServerPlayer player) {
        if (dream == null) return null;
        List<BlockPos> near = dream.copy.spots.stream().map(Spot::pos).filter(p -> p.closerThan(player.blockPosition(), 10)).toList();
        return near.isEmpty() ? null : near.get(player.getRandom().nextInt(near.size()));
    }

    /** Only what belongs in a dream stays in it: him, whatever the player has dropped, and the pictures on the walls. */
    private static void tidy(MinecraftServer server, ServerPlayer player) {
        List<Entity> gone = new ArrayList<>();
        for (Entity entity : server.getLevel(LEVEL).getAllEntities()) {
            boolean stays = entity instanceof Player || player != null && (entity instanceof MinerEntity || entity instanceof TownsfolkEntity || entity instanceof ItemEntity
                    || dream != null && entity.entityTags().contains(dream.tag) && (entity instanceof HangingEntity || entity instanceof ArmorStand));
            if (!stays) gone.add(entity);
        }
        gone.forEach(Entity::discard);
    }

    // ---------------------------------------------------------------- what's wrong

    /** They've put a hand on something. True if that was it. */
    private static boolean touch(Player player, BlockPos pos) {
        if (!(player instanceof ServerPlayer finder) || dream == null || dream.caught || !dream.wrong.containsKey(pos)) return false;
        ServerLevel level = dream.copy.dream;
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0.01);
        dream.found++;
        Hunt.clear(level.getServer());
        if (dream.found >= dream.need) {
            wake(finder);
            return true;
        }
        Haunt.hear(finder, Things.GROAN, finder.position().add(0, -8, 0), 1.6f, 1.2f);
        dark(finder);
        if (!place(finder)) {
            wake(finder);
            return true;
        }
        dream.minerAt = dream.time + 200 - 40 * dream.found;
        int left = dream.need - dream.found;
        Haunt.tell(finder, "That was never yours. " + (left == 1 ? "One more thing" : left + " more things") + " in here that isn't. He heard you.");
        return true;
    }

    private static void wake(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        HauntState state = HauntState.get(server);
        state.wake = Math.max(0, state.wake - 40);
        state.save(server);
        Cue.send(player, Cue.Kind.BLACKOUT, 30);
        leave(player, "You wake up. It's morning, and it's your own house. There's something in your hand.");
        player.getInventory().placeItemBackInInventory(KeepsakeItem.random(player.getRandom()), net.minecraft.util.Prediction.SERVER_ONLY);
    }

    /** Some of the lights go out, further off first. A quarter of them never do. */
    private static void dark(ServerPlayer player) {
        List<BlockPos> lights = dream.copy.lights;
        lights.sort(java.util.Comparator.comparingDouble(pos -> -pos.distSqr(player.blockPosition())));
        int left = (int) Math.ceil(dream.lit * (1 - 0.75 * dream.found / (dream.need - 1)));
        List<BlockPos> gone = new ArrayList<>(lights.subList(0, Math.max(0, lights.size() - left)));
        lights.removeAll(gone);
        for (BlockPos pos : gone) if (!dream.wrong.containsKey(pos)) dream.copy.putOut(pos);
        Haunt.hear(player, Things.LAMP_POP, player.getEyePosition(), 1f, 0.7f);
    }

    /** Puts what was wrong right, and something else wrong somewhere else: out of sight and not too near, if there's a choice. */
    static boolean place(ServerPlayer player) {
        ServerLevel level = dream.copy.dream;
        dream.wrong.forEach((pos, state) -> level.setBlock(pos, state, DreamCopy.QUIETLY));
        List<BlockPos> last = List.copyOf(dream.wrong.keySet());
        dream.wrong.clear();
        dream.placed = dream.time;
        List<BlockPos> spots = new ArrayList<>(dream.home.stream().map(Spot::pos).toList());
        Collections.shuffle(spots, new java.util.Random(player.getRandom().nextLong()));
        for (int pass = 0; pass < 4; pass++) for (BlockPos pos : spots) {
            if (pass < 3 && (last.contains(pos) || last.contains(pos.above()) || last.contains(pos.below()))) continue;
            if (pass < 2 && pos.closerThan(player.blockPosition(), pass == 0 ? 7 : 3)) continue;
            if (pass < 2 && Spots.seen(player, Vec3.atCenterOf(pos))) continue;
            List<Kind> kinds = new ArrayList<>(List.of(Kind.values()));
            Collections.shuffle(kinds, new java.util.Random(player.getRandom().nextLong()));
            if (dream.used.size() < Kind.values().length && pass < 3) kinds.removeAll(dream.used);
            for (Kind kind : kinds) if (put(player, kind, pos)) {
                dream.kind = kind;
                dream.used.add(kind);
                return true;
            }
        }
        return false;
    }

    private static boolean put(ServerPlayer player, Kind kind, BlockPos pos) {
        ServerLevel level = dream.copy.dream;
        BlockPos eye = pos.above();
        boolean empty = level.getBlockState(pos).isAir(), above = level.getBlockState(eye).isAir();
        boolean floor = level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
        return switch (kind) {
            case DOOR -> {
                Direction way = empty && above && floor ? Spots.wallBehind(level, pos) : null;
                if (way == null || !level.getBlockState(eye.relative(way.getOpposite())).isFaceSturdy(level, eye.relative(way.getOpposite()), way)) yield false;
                BlockState door = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, way);
                yield set(pos, door) && set(eye, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            }
            case SIGN -> {
                Direction way = above ? Spots.wallBehind(level, eye) : null;
                if (way == null) yield false;
                set(eye, Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, way));
                if (level.getBlockEntity(eye) instanceof SignBlockEntity sign) {
                    List<Component> lines = List.of(CommonComponents.EMPTY, player.getName(), Component.literal("is still asleep"), CommonComponents.EMPTY);
                    sign.setText(new SignText(lines, lines, DyeColor.WHITE, false), SignTextSlot.FRONT);
                }
                yield true;
            }
            case TALLY -> {
                Direction way = above ? Spots.wallBehind(level, eye) : null;
                yield way != null && set(eye, Things.TALLY.defaultBlockState().setValue(WallMarkBlock.FACING, way));
            }
            case SKULL -> empty && floor && !blocks(pos) && set(pos, Blocks.SKELETON_SKULL.defaultBlockState());
            case ROSE -> empty && floor && !blocks(pos) && set(pos, Blocks.POTTED_WITHER_ROSE.defaultBlockState());
            case CHAIR -> {
                Direction way = empty && above && floor && !blocks(pos) ? Spots.wallBehind(level, pos) : null;
                yield way != null && set(pos, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, way));      // its back to the room
            }
            case HATCH -> {
                BlockPos under = pos.below();
                BlockState was = level.getBlockState(under);
                yield empty && was.isCollisionShapeFullBlock(level, under) && !was.hasBlockEntity() && was.getLightEmission() == 0
                        && set(under, Blocks.DARK_OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP));
            }
        };
    }

    private static boolean set(BlockPos pos, BlockState state) {
        dream.wrong.put(pos.immutable(), dream.copy.dream.getBlockState(pos));
        return dream.copy.dream.setBlock(pos, state, DreamCopy.QUIETLY);
    }

    /** Whether something standing here would be in the way: if the floor round it is in more than one piece, people go through here. */
    private static boolean blocks(BlockPos pos) {
        int[][] ring = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
        int pieces = 0, open = 0;
        for (int i = 0; i < 8; i++) {
            boolean here = Spots.canStand(dream.copy.dream, pos.offset(ring[i][0], 0, ring[i][1])), before = Spots.canStand(dream.copy.dream, pos.offset(ring[(i + 7) % 8][0], 0, ring[(i + 7) % 8][1]));
            if (here) open++;
            if (here && !before) pieces++;
        }
        return pieces > 1 || open < 2;
    }
}
