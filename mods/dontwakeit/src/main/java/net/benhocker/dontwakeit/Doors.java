package net.benhocker.dontwakeit;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import net.benhocker.dontwakeit.LullState.Door;
import net.benhocker.dontwakeit.LullState.Reached;
import net.benhocker.dontwakeit.entity.TownsfolkEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

/**
 * Black lines on doors. After midnight, when nobody's looking, whoever lives behind one is gone. You can draw one yourself,
 * and be paid for it. Left alone for long enough it draws its own, in any village you spend time in: two days' warning, never
 * anybody with a name tag, and never the last two.
 */
public final class Doors {
    private static final int MIDNIGHT = 18000;
    /** How bad things have to be before it reaches out of Lull. */
    private static final int REACHES = 2;
    private static final int VILLAGE = 48, FEWEST = 2;
    private static final double GIVEN_DAYS = 7;
    private static final int GIVEN_WAKE = 500;

    private Doors() {}

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        LullState state = LullState.get(server);
        for (Door door : List.copyOf(state.doors)) night(server, state, door);
        if (server.getTickCount() % 100 == 0 && Config.get().spread() && Haunt.active(server) && HauntState.get(server).level() >= REACHES) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) if (Haunt.inOverworld(player) && Haunt.ready(player)) reach(player, state, false);
        }
    }

    // ---------------------------------------------------------------- drawing one

    /** The player draws a line on this side of a door. True if the chalk was used. */
    public static boolean mark(ServerPlayer player, BlockPos clicked, Direction side) {
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        BlockState state = level.getBlockState(clicked);
        if (!(state.getBlock() instanceof DoorBlock)) return false;
        LullState lull = LullState.get(server);
        long time = Haunt.clock(server) % Haunt.DAY;
        BlockPos door = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? clicked.below() : clicked;
        int house = Lull.houseAt(lull, door);
        String no = null;
        if (!HauntState.get(server).enabled || !Haunt.inOverworld(player)) no = "The chalk leaves no mark.";
        else if (time < 12500 || time >= 23500) no = "Not while it's light. People would see.";
        else if (lull.doors.stream().anyMatch(Door::yours)) no = "One at a time. It hasn't come for the last one yet.";
        else if (house >= 0 ? lull.gone.contains(house) : lives(level, door) == null) no = "Nobody lives here that it would want.";
        BlockPos at = no == null ? place(level, door, side.getAxis().isHorizontal() ? side : null) : null;
        if (no == null && at == null) no = "There's no room on this door for a line.";
        if (no != null) {
            Haunt.tell(player, no);
            return false;
        }
        lull.doors.add(new Door(door, at, true, midnight(server, 0)));
        lull.save(server);
        Helpers.saw(player);
        Haunt.tell(player, "One line, black, no longer than your hand. Go home. Don't watch.");
        return true;
    }

    /** Puts a line on a door, on the side asked for if it can. Null if there's no room. */
    private static BlockPos place(ServerLevel level, BlockPos door, Direction side) {
        BlockState state = level.getBlockState(door);
        Direction flush = state.getValue(DoorBlock.FACING).getOpposite();       // the side the wood is on, when it's shut
        BlockPos upper = door.above();
        if (side == null) side = flush;
        BlockPos at = null;
        if (side == flush && level.getBlockState(upper.relative(flush)).isAir()) at = upper.relative(flush);
        else for (Direction beside : new Direction[] {side.getClockWise(), side.getCounterClockWise()}) {
            BlockPos wall = upper.relative(beside);
            if (at == null && level.getBlockState(wall).isFaceSturdy(level, wall, side) && level.getBlockState(wall.relative(side)).isAir()) at = wall.relative(side);
        }
        if (at != null) level.setBlockAndUpdate(at, Things.CHALK_LINE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, side));
        return at;
    }

    /** The first midnight at least this many days off. */
    private static long midnight(MinecraftServer server, int days) {
        long from = Haunt.clock(server) + days * Haunt.DAY, that = from / Haunt.DAY * Haunt.DAY + MIDNIGHT;
        return that >= from ? that : days == 0 ? from + 1200 : that + Haunt.DAY;       // drawn after midnight, it's tonight all the same
    }

    // ---------------------------------------------------------------- somebody's gone

    /** The villager who'd be taken from behind this door, or null. */
    private static Villager lives(ServerLevel level, BlockPos door) {
        return villagers(level, door, 32).stream().filter(v -> home(v).filter(bed -> bed.closerThan(door, 9)).isPresent())
                .min(java.util.Comparator.comparingDouble(v -> home(v).get().distSqr(door))).orElse(null);
    }

    /** Grown, and nobody's cared enough to name them. */
    private static List<Villager> villagers(ServerLevel level, BlockPos around, int range) {
        return level.getEntitiesOfClass(Villager.class, new AABB(around).inflate(range), v -> v.isAlive() && !v.isBaby() && !v.hasCustomName());
    }

    private static Optional<BlockPos> home(Villager villager) {
        return villager.getBrain().getMemory(MemoryModuleType.HOME).map(GlobalPos::pos);
    }

    private static void night(MinecraftServer server, LullState state, Door door) {
        ServerLevel level = server.overworld();
        if (!level.isPositionEntityTicking(door.door()) || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.pack(door.door()))) return;
        if (!level.getBlockState(door.mark()).is(Things.CHALK_LINE) || !(level.getBlockState(door.door()).getBlock() instanceof DoorBlock) || !door.yours() && !Config.get().spread()) {
            // Wiped off. For your own that's a change of heart; for one of its own it buys that house a day.
            state.doors.remove(door);
            wipe(level, door.mark());
            if (!door.yours()) again(server, state, door.door(), 1);
            state.save(server);
            return;
        }
        if (Haunt.clock(server) < door.due()) return;
        if (!door.yours() && !Haunt.active(server)) {
            state.doors.set(state.doors.indexOf(door), door.until(Math.max(HauntState.get(server).quietUntil, Haunt.clock(server)) + Haunt.DAY));
            state.save(server);
            return;
        }
        int house = Lull.houseAt(state, door.door());
        Villager who = house >= 0 ? null : lives(level, door.door());
        if (house >= 0 ? state.gone.contains(house) : who == null || !door.yours() && villagers(level, door.door(), VILLAGE).size() <= FEWEST) {
            if (Haunt.clock(server) < door.due() + 4000) return;
            state.doors.remove(door);       // there's nobody to take
            wipe(level, door.mark());
            state.save(server);
            return;
        }
        if (house >= 0 ? Lull.living(level, house).stream().anyMatch(TownsfolkEntity::watched) : watched(level, who)) return;
        take(server, state, door, who, house);
    }

    private static boolean watched(ServerLevel level, LivingEntity who) {
        return level.players().stream().anyMatch(p -> !p.isSpectator() && (p.distanceTo(who) < 6 || p.distanceTo(who) < 64 && Spots.seen(p, who.getEyePosition())));
    }

    private static void take(MinecraftServer server, LullState state, Door door, Villager who, int house) {
        ServerLevel level = server.overworld();
        if (house >= 0) Lull.empty(server, state, house);
        else {
            for (var place : List.of(MemoryModuleType.HOME, MemoryModuleType.JOB_SITE, MemoryModuleType.POTENTIAL_JOB_SITE, MemoryModuleType.MEETING_POINT)) who.releasePoi(place);
            who.discard();
        }
        state.doors.remove(door);
        wipe(level, door.mark());
        BlockState wood = level.getBlockState(door.door());
        ((DoorBlock) wood.getBlock()).setOpen(null, level, wood, door.door(), true);
        if (door.yours()) {
            Haunt.calm(server, GIVEN_DAYS * Pace.get().quiet, GIVEN_WAKE);
            BlockPos step = door.mark().below();
            if (!level.getBlockState(step).canBeReplaced()) step = Spots.safe(level, step, 4);
            if (step != null) level.setBlockAndUpdate(step, Things.GIFT.defaultBlockState());
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                for (Villager neighbor : level.getEntitiesOfClass(Villager.class, new AABB(door.door()).inflate(64))) neighbor.getGossips().add(player.getUUID(), GossipType.MINOR_NEGATIVE, 60);
                Haunt.hear(player, Things.GROAN, player.position().add(0, -14, 0), 1.2f, 0.7f);
                Haunt.tell(player, "Far below you, something settles. There's something for you on the step.");
                if (step == null) player.getInventory().placeItemBackInInventory(new ItemStack(Items.DIAMOND, 6), Prediction.SERVER_ONLY);
            }
        } else {
            again(server, state, door.door(), 1);
            Haunt.stir(server, 30);
            for (ServerPlayer player : level.players()) if (player.blockPosition().closerThan(door.door(), 96)) Haunt.tell(player, "In the village a door is standing open. Nobody goes to shut it.");
        }
        state.save(server);
    }

    private static void wipe(ServerLevel level, BlockPos mark) {
        if (level.getBlockState(mark).is(Things.CHALK_LINE)) level.removeBlock(mark, false);
    }

    static void removeAll(MinecraftServer server) {
        LullState state = LullState.get(server);
        state.doors.forEach(door -> wipe(server.overworld(), door.mark()));
        state.doors.clear();
        state.save(server);
    }

    /** What's in the bundle. */
    static void gift(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.level();
        level.removeBlock(pos, false);
        level.playSound(null, pos, Things.DUST, SoundSource.BLOCKS, 1f, 1f);
        record Thing(Item item, int least, int most) {}
        for (Thing thing : List.of(new Thing(Items.DIAMOND, 4, 7), new Thing(Items.EMERALD, 8, 16), new Thing(Items.NETHERITE_SCRAP, 1, 2), new Thing(Items.GOLDEN_APPLE, 1, 3), new Thing(Items.EXPERIENCE_BOTTLE, 6, 12))) {
            player.getInventory().placeItemBackInInventory(new ItemStack(thing.item, Haunt.between(player, thing.least, thing.most)), Prediction.SERVER_ONLY);
        }
        List<Villager> neighbors = level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(32));
        neighbors.forEach(v -> v.setUnhappyCounter(60));
        Haunt.tell(player, "Wrapped in somebody's good tablecloth. " + (neighbors.isEmpty() ? "All along the street, people wave." : "All along the street, curtains move. They know it was you."));
    }

    // ---------------------------------------------------------------- spreading

    /** It finds the village this player is in, or draws on the next door there. True if it did either. */
    static boolean reach(ServerPlayer player, LullState state, boolean now) {
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        BlockPos here = player.blockPosition();
        List<Villager> people = villagers(level, here, VILLAGE);
        if (people.size() <= FEWEST) return false;
        Reached village = state.reached.stream().filter(r -> r.at().closerThan(here, 128)).findFirst().orElse(null);
        if (village != null && !now && Haunt.clock(server) < village.drawAt()) return false;
        if (state.doors.stream().anyMatch(d -> !d.yours() && d.door().closerThan(here, 128))) return false;
        for (Villager villager : people) {
            BlockPos bed = home(villager).orElse(null);
            if (bed == null || !level.isLoaded(bed)) continue;
            BlockPos door = door(level, bed, d -> level.players().stream().noneMatch(p -> Spots.seen(p, net.minecraft.world.phys.Vec3.atCenterOf(d.above()))));
            BlockPos at = door == null || state.doors.stream().anyMatch(d -> d.door().equals(door)) ? null : place(level, door, null);
            if (at == null) continue;
            state.doors.add(new Door(door, at, false, midnight(server, village == null ? 2 : 1)));
            if (village == null) state.reached.add(new Reached(here, 0));
            state.save(server);
            Haunt.hear(player, Things.GROAN, player.position().add(0, -14, 0), 1.2f, 1.1f);
            Haunt.tell(player, village == null
                    ? "Something has found this village. There's a black line on one of the doors, at " + door.toShortString() + ". In two nights it will take whoever lives there. Wipe it off for another day, or settle the thing down: chalk a door yourself, or take his belongings back to him."
                    : "There's a fresh black line on a door in the village, at " + door.toShortString() + ". You have until tomorrow night.");
            return true;
        }
        return false;
    }

    private static BlockPos door(ServerLevel level, BlockPos bed, Predicate<BlockPos> good) {
        for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(bed, 8, 3, 8)) {
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.WOODEN_DOORS) && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && good.test(pos)) return pos.immutable();
        }
        return null;
    }

    private static void again(MinecraftServer server, LullState state, BlockPos near, int days) {
        state.reached.replaceAll(r -> r.at().closerThan(near, 192) ? new Reached(r.at(), Haunt.clock(server) + days * Haunt.DAY) : r);
    }

    /** For testing: every line is due now. */
    static int hurry(MinecraftServer server) {
        LullState state = LullState.get(server);
        state.doors.replaceAll(d -> d.until(0));
        state.save(server);
        return state.doors.size();
    }
}
