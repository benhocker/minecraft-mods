package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import net.benhocker.dontwakeit.block.MineLampBlock;
import net.benhocker.dontwakeit.block.WallMarkBlock;
import net.benhocker.dontwakeit.entity.EyeEntity;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.benhocker.dontwakeit.entity.TownsfolkEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The big ones. They only come in the places that are meant for it, on a clock that never gives you more than a couple of
 * minutes' peace or less than one. Every one of them is over by itself in a few seconds, and leaves nothing behind.
 */
public final class Scares {
    static final List<String> MINE = List.of("lights", "runs", "behind", "cave_in", "hands", "eye", "crowd", "hunt");
    /** At the quicker pace he comes for you himself twice as often. */
    private static final List<String> MINE_ACTION = Stream.concat(MINE.stream(), Stream.of("hunt")).toList();
    static final List<String> LULL = List.of("runs", "behind", "hands", "crowd", "face");
    static final List<String> DREAM = List.of("runs", "behind", "hands", "crowd", "face");
    /** The ones he isn't in, so they can come while he's about. */
    private static final List<String> WITHOUT_HIM = List.of("hands", "crowd");
    static final List<String> ALL = List.of("face", "lights", "runs", "behind", "cave_in", "hands", "eye", "crowd");

    private static final Map<UUID, ScareClock> CLOCKS = new HashMap<>();
    /** Handprints on walls that have to come off again. */
    private static final Map<BlockPos, ServerLevel> HANDS = new HashMap<>();

    private Scares() {}

    static ScareClock clock(ServerPlayer player) {
        return CLOCKS.computeIfAbsent(player.getUUID(), id -> new ScareClock(Mine.in(player) ? Pace.action() ? MINE_ACTION : MINE : Nightmare.in(player) ? DREAM : LULL, Config.get().scareLevel(), player.getRandom()::nextInt, List.of(), Pace.get().scares));
    }

    /** Somewhere new: a whole wait before the first one. */
    static void arrived(ServerPlayer player) {
        CLOCKS.remove(player.getUUID());
    }

    static void tick(ServerPlayer player) {
        boolean lull = Haunt.inOverworld(player) && Lull.cult(player.level()) && Lull.near(player, 48);
        if (!Mine.in(player) && !Nightmare.in(player) && !lull) {
            CLOCKS.remove(player.getUUID());
            return;
        }
        if (!Haunt.active(player.level().getServer()) || !Haunt.ready(player) || Others.taken(player)) return;
        boolean here = !Hunt.all(player.level()).isEmpty();
        if (here && !Nightmare.in(player)) return;
        ScareClock clock = clock(player);
        clock.advance(1);
        if (!clock.due() || player.level().getServer().getTickCount() % 10 != 0) return;
        for (String name : clock.choices()) {
            if (here && !WITHOUT_HIM.contains(name) || !play(player, name)) continue;
            clock.restart(Config.get().scareLevel(), name);
            if (!name.equals("hunt")) Haunt.happened(name);
            return;
        }
    }

    /** Starts one. False if this is no place for it. */
    static boolean play(ServerPlayer player, String name) {
        return switch (name) {
            case "lights" -> lights(player);
            case "runs" -> runs(player);
            case "behind" -> behind(player);
            case "cave_in" -> caveIn(player);
            case "hands" -> hands(player);
            case "eye" -> eye(player);
            case "crowd" -> crowd(player);
            case "hunt" -> {
                if (Catch.resting(player)) yield false;
                Hunt.begin(player);
                yield true;
            }
            case "face" -> face(player);
            default -> false;
        };
    }

    static void forget() {
        CLOCKS.clear();
        wipeHands();
    }

    private static void sting(ServerPlayer player, SoundEvent sting) {
        Cue.send(player, Cue.Kind.STING, Things.STINGS.indexOf(sting));
    }

    private static void later(ServerPlayer player, int ticks, Runnable run) {
        ServerLevel level = player.level();
        Haunt.later(level.getServer(), ticks, () -> {
            if (player.level() == level && Haunt.ready(player)) run.run();
        });
    }

    private static boolean face(ServerPlayer player) {
        Hunt.spawnAt(player, MinerEntity.Mode.FACE, player.position());
        sting(player, Things.STING_FACE);
        return true;
    }

    /** The lamps go out one by one, the far ones first, and in the last of the light he's there. */
    private static boolean lights(ServerPlayer player) {
        ServerLevel level = player.level();
        List<BlockPos> lit = new ArrayList<>();
        for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(player.blockPosition(), 30, 4, 30)) if (isLit(level, pos)) lit.add(pos.immutable());
        if (lit.size() < 3) return false;
        lit.sort(Comparator.comparingDouble(pos -> -pos.distSqr(player.blockPosition())));
        List<BlockPos> row = lit.subList(Math.max(0, lit.size() - 7), lit.size());
        for (int i = 0; i < row.size(); i++) {
            BlockPos at = row.get(i);
            float pitch = 1.1f - 0.06f * i;
            Haunt.later(level.getServer(), 1 + i * 9, () -> {
                light(level, at, false);
                level.playSound(null, at, Things.LAMP_POP, SoundSource.HOSTILE, 2f, pitch);
            });
        }
        int end = row.size() * 9 + 25;
        later(player, end, () -> face(player));
        Haunt.later(level.getServer(), end + 60, () -> row.forEach(at -> light(level, at, true)));
        return true;
    }

    private static boolean isLit(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(Things.MINE_LAMP) && state.getValue(MineLampBlock.LIT);
    }

    private static void light(ServerLevel level, BlockPos pos, boolean lit) {
        BlockState state = level.getBlockState(pos);
        if (state.is(Things.MINE_LAMP)) level.setBlock(pos, state.setValue(MineLampBlock.LIT, lit), Block.UPDATE_CLIENTS);
    }

    /** He comes out of the dark ahead at a dead run, straight at you, and past. */
    private static boolean runs(ServerPlayer player) {
        for (int i = 0; i < 12; i++) {
            BlockPos at = Spots.stand(player.level(), player, 9, 18, 35, false);
            if (at == null || Spots.blocked(player, Vec3.atCenterOf(at).add(0, 1, 0))) continue;
            Hunt.spawnAt(player, MinerEntity.Mode.RUN, Vec3.atBottomCenterOf(at));
            sting(player, Things.STING_RUNS);
            return true;
        }
        return false;
    }

    /** Breathing, right behind you. He's there until you look. */
    private static boolean behind(ServerPlayer player) {
        Vec3 back = player.position().subtract(Vec3.directionFromRotation(0, player.getYRot()).scale(1.7));
        BlockPos at = BlockPos.containing(back);
        if (!Spots.canStand(player.level(), at) || Spots.blocked(player, back.add(0, 1.6, 0))) return false;
        Haunt.hear(player, Things.BREATH, back.add(0, 1.6, 0), 1f, 0.9f);
        later(player, 30, () -> {
            MinerEntity miner = Hunt.spawnAt(player, MinerEntity.Mode.BEHIND, back);
            if (miner != null) Haunt.hear(player, Things.BREATH, miner.getEyePosition(), 1.3f, 0.75f);
        });
        return true;
    }

    /** Called by the one behind you when you've turned round. */
    public static void turned(ServerPlayer player) {
        sting(player, Things.STING_BEHIND);
    }

    /** The roof goes. When the dust clears, the way you came isn't there. */
    private static boolean caveIn(ServerPlayer player) {
        if (!Mine.in(player)) return false;
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        MineState state = Mine.state(server);
        int floor = Mine.floor(player.blockPosition()), cell = Mine.cell(player.blockPosition());
        if (floor < 0 || cell < 0) return false;
        int shut = -1;
        for (int near : cells(cell)) for (int tunnel : Maze.tunnels(near)) if (shut < 0 && Mine.shut(level, state, floor, tunnel)) shut = tunnel;
        if (shut < 0) return false;
        Vec3 at = Vec3.atCenterOf(Mine.tunnelMiddle(floor, shut));
        sting(player, Things.STING_CAVE_IN);
        var dust = new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.COBBLED_DEEPSLATE.defaultBlockState());
        for (int i = 0; i < 12; i++) later(player, 1 + i * 4, () -> level.sendParticles(dust, player.getX(), player.getY() + 2.6, player.getZ(), 30, 3, 0.1, 3, 0));
        Haunt.hear(player, Things.ROCK_SHIFT, at, 2f, 0.6f);
        return true;
    }

    private static List<Integer> cells(int cell) {
        List<Integer> cells = new ArrayList<>();
        cells.add(cell);
        for (int tunnel : Maze.tunnels(cell)) cells.add(Maze.other(tunnel, cell));
        return cells;
    }

    /** Hands slap the walls all round you, faster and faster, with nobody on the end of them. */
    private static boolean hands(ServerPlayer player) {
        ServerLevel level = player.level();
        Map<BlockPos, Direction> places = new HashMap<>();
        for (int i = 0; i < 200 && places.size() < 16; i++) {
            BlockPos pos = player.blockPosition().offset(player.getRandom().nextInt(13) - 6, player.getRandom().nextInt(3), player.getRandom().nextInt(13) - 6);
            if (!level.getBlockState(pos).isAir() || Spots.blocked(player, Vec3.atCenterOf(pos))) continue;
            Direction way = Spots.wallBehind(level, pos);
            if (way != null) places.put(pos, way);
        }
        if (places.size() < 8) return false;
        int at = 1, gap = 14;
        for (var place : places.entrySet()) {
            later(player, at, () -> {
                if (!level.getBlockState(place.getKey()).isAir()) return;
                HANDS.put(place.getKey(), level);
                level.setBlock(place.getKey(), Things.HAND.defaultBlockState().setValue(WallMarkBlock.FACING, place.getValue()), Block.UPDATE_CLIENTS);
                Haunt.hear(player, Things.SLAP, Vec3.atCenterOf(place.getKey()), 1.4f, 0.8f + player.getRandom().nextFloat() * 0.3f);
            });
            at += gap;
            gap = Math.max(2, gap - 2);
        }
        later(player, at + 6, () -> sting(player, Things.STING_HANDS));
        Haunt.later(level.getServer(), at + 50, Scares::wipeHands);
        return true;
    }

    private static void wipeHands() {
        HANDS.forEach((pos, level) -> {
            if (level.getBlockState(pos).is(Things.HAND)) level.removeBlock(pos, false);
        });
        HANDS.clear();
    }

    /** A wall of the mine opens, and it isn't a wall. It looks at you, and goes back to sleep. */
    private static boolean eye(ServerPlayer player) {
        if (!Mine.in(player)) return false;
        ServerLevel level = player.level();
        MineState state = Mine.state(level.getServer());
        int floor = Mine.floor(player.blockPosition()), cell = Mine.cell(player.blockPosition());
        if (floor < 0 || cell < 0) return false;
        for (int near : cells(cell)) for (int tunnel : Maze.tunnels(near)) {
            if (state.floors.get(floor).isOpen(tunnel)) continue;
            Vec3 middle = Vec3.atCenterOf(Mine.tunnelMiddle(floor, tunnel)), cellMiddle = Vec3.atCenterOf(Mine.middle(floor, near).above());
            Vec3 way = cellMiddle.subtract(middle).normalize(), at = middle.add(way.scale(1.56));
            double far = player.position().distanceTo(at);
            // On the face of the rock that shuts this tunnel: three blocks each way, just the size of an eye.
            if (far < 3.5 || far > 14 || !Spots.seen(player, at.add(way.scale(0.1)))) continue;
            EyeEntity eye = Things.EYE.create(level, EntitySpawnReason.EVENT);
            if (eye == null) return false;
            float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90;
            eye.snapTo(at.x, at.y - 1.5, at.z, yaw, 0);
            level.addFreshEntity(eye);
            Haunt.hear(player, Things.GROAN, at, 1.6f, 1.2f);
            later(player, EyeEntity.OPENS, () -> sting(player, Things.STING_EYE));
            return true;
        }
        return false;
    }

    /** Humming, close by. Then everybody who was ever given is standing there, looking at you. */
    private static boolean crowd(ServerPlayer player) {
        ServerLevel level = player.level();
        Haunt.hear(player, Things.SINGING, player.getEyePosition(), 0.7f, 0.8f);
        List<Vec3> spots = new ArrayList<>();
        for (int i = 0; i < 40 && spots.size() < 7; i++) {
            BlockPos at = Spots.stand(level, player, 2.5, 9, 40, false);
            if (at == null) break;
            Vec3 spot = Vec3.atBottomCenterOf(at);
            if (!Spots.blocked(player, spot.add(0, 1.6, 0)) && spots.stream().noneMatch(s -> s.distanceTo(spot) < 1)) spots.add(spot);
        }
        if (spots.size() < 4) return false;
        later(player, 40, () -> {
            for (Vec3 spot : spots) {
                TownsfolkEntity given = Things.TOWNSFOLK.create(level, EntitySpawnReason.EVENT);
                if (given == null) return;
                float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - spot.z, player.getX() - spot.x)) - 90;
                given.snapTo(spot.x, spot.y, spot.z, yaw, 0);
                given.setYHeadRot(yaw);
                given.setYBodyRot(yaw);
                given.given(player.getRandom().nextInt(TownsfolkEntity.FACES), 50);
                level.addFreshEntity(given);
            }
            sting(player, Things.STING_CROWD);
        });
        return true;
    }
}
