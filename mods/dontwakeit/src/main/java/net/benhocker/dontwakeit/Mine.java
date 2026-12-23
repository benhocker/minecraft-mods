package net.benhocker.dontwakeit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import net.benhocker.dontwakeit.block.MineLampBlock;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The mine: a dimension of its own, so nothing it does can touch anything a player built outside. Three floors, each a
 * {@link Maze} of cells joined by short tunnels. While nobody's looking a tunnel fills with rock and another opens. Before one
 * changes, every block in it has to be exactly what the mine itself put there: one block of anybody else's and it's left
 * alone for good.
 */
public final class Mine {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, DontWakeIt.id("mine"));
    static final AttachmentType<GlobalPos> WAY_OUT = AttachmentRegistry.create(DontWakeIt.id("way_out"), b -> b.persistent(GlobalPos.CODEC).copyOnDeath());

    static final int FLOORS = 3, TOP = 0, MIDDLE = 1, BOTTOM = 2;
    /** Blocks from the middle of one cell to the next; how far a room reaches from the middle; and the floors' heights. */
    private static final int PITCH = 10, ROOM = 3;
    private static final int[] FLOOR_Y = {66, 46, 26};
    /** Set without telling the neighbors, so nothing falls over or runs in while it's being built. */
    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** Nothing nearer than this to a player changes, seen or not. */
    private static final double CLEAR = 7;

    /** Where each player has been: the cell they're in, and the tunnels they came by, newest first. Not saved. */
    private static final class Trail {
        int floor = -1, cell = -1, shiftIn = 100;
        final Deque<Integer> tunnels = new ArrayDeque<>();
    }

    private static final Map<UUID, Trail> TRAILS = new HashMap<>();

    private Mine() {}

    static void register() {
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer player) || !in(player)) return true;
            // Dying down here costs the trip, not the bag: there'd be no way to come back for it.
            player.setHealth(player.getMaxHealth());
            player.clearFire();
            player.resetFallDistance();
            Cue.send(player, Cue.Kind.BLACKOUT, 40);
            Haunt.later(player.level().getServer(), 1, () -> {
                if (in(player)) leave(player, "You come round where you went down, aching all over. Somebody put your things beside you.");
            });
            return false;
        });
    }

    static void forget() {
        TRAILS.clear();
    }

    public static boolean in(Entity entity) {
        return entity.level().dimension().equals(LEVEL);
    }

    public static ServerLevel level(MinecraftServer server) {
        return server.getLevel(LEVEL);
    }

    // ---------------------------------------------------------------- coming and going

    /** Builds it the first time anybody needs it. */
    static MineState state(MinecraftServer server) {
        ServerLevel mine = level(server);
        MineState state = mine.getAttached(MineState.TYPE);
        if (state == null) {
            state = MineState.dig(server.overworld().getSeed() ^ 0x5EA41);
            new Digger(mine, state).dig();
        }
        if (state.chests == null) {
            state.chests = MineChests.place(mine, state);
            state.save(mine);
        }
        return state;
    }

    /** Down by the way people are meant to go: to the lift on the top floor. */
    public static void enter(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (in(player)) return;
        MineState state = state(server);
        arrive(player, TOP, state.lift);
        Haunt.rouse(player);
        Haunt.tell(player, "The cage drops for a long time. Ring the bell on any floor to come back up. Not every bell is a lift.");
    }

    /** A brass tally, handed in deep underground, gets you let down. True if it did. */
    public static boolean handIn(ServerPlayer player, ItemStack tally) {
        if (!HauntState.get(player.level().getServer()).enabled || !Haunt.inOverworld(player) || !Spots.deep(player.level(), player)) return false;
        tally.shrink(1);
        Cue.send(player, Cue.Kind.BLACKOUT, 40);
        enter(player);
        return true;
    }

    /** Down by the way nobody's meant to: he drops you somewhere on the middle floor, a good way from the lift. */
    static void drag(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        MineState state = state(server);
        List<Integer> cells = new ArrayList<>();
        for (int cell = 0; cell < Maze.CELLS; cell++) if (MineState.apart(cell, state.lift) >= 4 && !special(state, MIDDLE, cell)) cells.add(cell);
        arrive(player, MIDDLE, cells.get(player.getRandom().nextInt(cells.size())));
    }

    private static void arrive(ServerPlayer player, int floor, int cell) {
        if (!in(player)) player.setAttached(WAY_OUT, GlobalPos.of(player.level().dimension(), player.blockPosition()));
        BlockPos at = Spots.safe(level(player.level().getServer()), middle(floor, cell).south(), 5);
        if (at == null) at = middle(floor, cell);
        player.stopRiding();
        player.resetFallDistance();
        player.teleportTo(level(player.level().getServer()), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), player.getYRot(), 0, true);
        Scares.arrived(player);
    }

    /** Back to wherever they went down from. */
    static void leave(ServerPlayer player, String words) {
        MinecraftServer server = player.level().getServer();
        GlobalPos out = player.getAttached(WAY_OUT);
        ServerLevel level = out == null ? null : server.getLevel(out.dimension());
        BlockPos at = level == null ? null : out.pos();
        if (at == null) {
            ServerPlayer.RespawnConfig bed = player.getRespawnConfig();
            level = server.overworld();
            at = bed != null && bed.respawnData().dimension().equals(Level.OVERWORLD) ? bed.respawnData().pos() : level.getRespawnData().pos();
        }
        level.getChunk(at);
        BlockPos safe = Spots.safe(level, at, 12);
        if (safe == null) safe = Spots.surface(level, at.getX(), at.getZ());
        Hunt.clear(server);
        player.stopRiding();
        player.resetFallDistance();
        player.teleportTo(level, safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5, Set.of(), player.getYRot(), 0, true);
        player.removeAttached(WAY_OUT);
        if (words != null) Haunt.tell(player, words);
    }

    // ---------------------------------------------------------------- the blocks people use

    static void ring(ServerPlayer player, BlockPos pos, boolean fake) {
        ServerLevel level = player.level();
        level.playSound(null, pos, Things.LIFT_BELL_RING, SoundSource.BLOCKS, 2f, fake ? 0.8f : 1f);
        if (!in(player)) {
            // The one at the top of the shaft, in Lull.
            if (!HauntState.get(level.getServer()).enabled) return;
            Cue.send(player, Cue.Kind.BLACKOUT, 40);
            Haunt.later(level.getServer(), 10, () -> enter(player));
            return;
        }
        if (fake) {
            if (Catch.resting(player)) {
                Haunt.tell(player, "The bell rings. Nothing comes down.");
                return;
            }
            Haunt.tell(player, "The bell rings. Nothing comes down. Something starts walking.");
            Haunt.later(level.getServer(), 40, () -> {
                if (in(player) && Hunt.all(player.level()).isEmpty()) Hunt.begin(player);
            });
            return;
        }
        Cue.send(player, Cue.Kind.BLACKOUT, 30);
        Haunt.later(level.getServer(), 10, () -> {
            if (in(player)) leave(player, Catch.taken(player).isEmpty() ? "The cage comes up into daylight you had forgotten the color of."
                    : "The cage comes up. Whatever he took is still in his locker, down at the bottom.");
        });
    }

    static void locker(ServerPlayer player) {
        if (Catch.taken(player).isEmpty()) {
            Haunt.tell(player, "An empty locker. The name scratched in the door is yours.");
            return;
        }
        ServerLevel level = player.level();
        if (!Catch.giveBack(player)) {
            Haunt.tell(player, "There's more of yours in here than you have room for.");
            return;
        }
        Haunt.tell(player, "Everything he took is here, folded and dusted. Somewhere above you, he notices.");
        if (Haunt.active(level.getServer())) Haunt.later(level.getServer(), 160, () -> {
            if (in(player) && Hunt.all(player.level()).isEmpty()) Hunt.begin(player);
        });
    }

    /** One of his things, brought back to where he died. True if it was taken. */
    static boolean remember(ServerPlayer player, ItemStack keepsake) {
        MinecraftServer server = player.level().getServer();
        HauntState haunt = HauntState.get(server);
        if (!haunt.enabled) return false;
        if (haunt.quietUntil - Haunt.clock(server) > 2 * Haunt.DAY) {
            Haunt.tell(player, "He's as calm as he can be. Keep it.");
            return false;
        }
        keepsake.shrink(1);
        Haunt.calm(server, Pace.get().quiet, 60);
        player.level().playSound(null, player.blockPosition(), Things.SOB, SoundSource.HOSTILE, 1f, 1f);
        double left = (haunt.quietUntil - Haunt.clock(server)) / (double) Haunt.DAY;
        long days = Math.round(left);
        Haunt.tell(player, "You set it down where he fell. The breathing under the floor slows. " + (left < 0.75 ? "It won't last." : days <= 1 ? "A quiet day." : days + " quiet days."));
        return true;
    }

    static void tools(ServerPlayer player) {
        MineState state = state(player.level().getServer());
        if (state.toolsTaken) {
            Haunt.tell(player, "Empty, apart from the shape of a pick in the dust.");
            return;
        }
        if (player.getInventory().getFreeSlot() < 0) {
            Haunt.tell(player, "There's something in here worth making room for.");
            return;
        }
        state.toolsTaken = true;
        state.save(level(player.level().getServer()));
        for (Item item : new Item[] {Things.MINERS_PICK, Things.MINERS_LAMP}) {
            player.getInventory().placeItemBackInInventory(new ItemStack(item), net.minecraft.util.Prediction.SERVER_ONLY);
        }
        Haunt.tell(player, "His pick, and his good lamp. They're still warm. Every time you use them, it will feel it.");
        Haunt.stir(player.level().getServer(), 30);
    }

    // ---------------------------------------------------------------- while somebody's in it

    static void tick(ServerPlayer player, HauntState haunt) {
        if (!in(player)) {
            if (player.hasAttached(WAY_OUT)) player.removeAttached(WAY_OUT);       // got out some other way
            return;
        }
        MinecraftServer server = player.level().getServer();
        if (!haunt.enabled) {
            leave(player, null);
            return;
        }
        int time = server.getTickCount();
        if (time % 200 == 0) Haunt.stir(server, 1);
        if (time % 5 != 0) return;
        MineState state = state(server);
        int floor = floor(player.blockPosition()), cell = cell(player.blockPosition());
        Trail trail = TRAILS.computeIfAbsent(player.getUUID(), id -> new Trail());
        if (floor < 0 || cell < 0) return;
        if (trail.floor != floor) trail.tunnels.clear();
        else if (trail.cell != cell) {
            int tunnel = Maze.between(trail.cell, cell);
            if (tunnel >= 0) {
                trail.tunnels.remove(tunnel);
                trail.tunnels.addFirst(tunnel);
                if (trail.tunnels.size() > 5) trail.tunnels.removeLast();
            }
        }
        trail.floor = floor;
        trail.cell = cell;
        if (!Haunt.active(server)) return;
        if (player.getRandom().nextInt(16) == 0) lamp(player, state, floor);
        if ((trail.shiftIn -= 5) > 0) return;
        trail.shiftIn = shift(player, state, trail) ? Haunt.between(player, 120, 260) - 20 * haunt.level() - 20 * floor : 20;
    }

    /** One lamp somewhere out of sight goes out, or once in a while comes back on. */
    private static void lamp(ServerPlayer player, MineState state, int floor) {
        ServerLevel mine = player.level();
        int cell = near(player);
        if (cell < 0) return;
        BlockPos at = lampAt(floor, cell);
        BlockState lamp = mine.getBlockState(at);
        if (!lamp.is(Things.MINE_LAMP) || at.closerThan(player.blockPosition(), CLEAR) || visible(player, Vec3.atCenterOf(at)) || keepsLight(state, floor, cell)) return;
        boolean lit = lamp.getValue(MineLampBlock.LIT);
        if (!lit && player.getRandom().nextInt(3) != 0) return;
        mine.setBlock(at, lamp.setValue(MineLampBlock.LIT, !lit), QUIETLY);
        if (lit) mine.playSound(null, at, Things.LAMP_POP, SoundSource.BLOCKS, 1f, 0.9f + player.getRandom().nextFloat() * 0.2f);
    }

    /** A lamp still burning in this cell or one next to it, that's allowed to go out. */
    public static BlockPos lampNear(ServerLevel mine, BlockPos from) {
        int floor = floor(from), cell = cell(from);
        if (floor < 0 || cell < 0) return null;
        MineState state = state(mine.getServer());
        BlockPos near = null;
        for (int other : new int[] {cell, cell - 1, cell + 1, cell - Maze.SIZE, cell + Maze.SIZE}) {
            if (other < 0 || other >= Maze.CELLS || keepsLight(state, floor, other)) continue;
            BlockPos at = lampAt(floor, other);
            if (!at.closerThan(from, 12) || !mine.isLoaded(at) || !mine.getBlockState(at).is(Things.MINE_LAMP) || !mine.getBlockState(at).getValue(MineLampBlock.LIT)) continue;
            if (near == null || at.distSqr(from) < near.distSqr(from)) near = at;
        }
        return near;
    }

    /** Puts one out. */
    public static void snuff(ServerLevel mine, BlockPos lamp) {
        mine.setBlock(lamp, mine.getBlockState(lamp).setValue(MineLampBlock.LIT, false), QUIETLY);
        mine.playSound(null, lamp, Things.LAMP_POP, SoundSource.BLOCKS, 1f, 1.1f);
    }

    /** A cell within three of the player's, theirs included. */
    private static int near(ServerPlayer player) {
        int cell = cell(player.blockPosition());
        int x = cell % Maze.SIZE + player.getRandom().nextInt(7) - 3, z = cell / Maze.SIZE + player.getRandom().nextInt(7) - 3;
        return cell < 0 || x < 0 || z < 0 || x >= Maze.SIZE || z >= Maze.SIZE ? -1 : z * Maze.SIZE + x;
    }

    /** Shuts a tunnel this player isn't looking at, one they've just come through if possible. False if none would do. */
    private static boolean shift(ServerPlayer player, MineState state, Trail trail) {
        ServerLevel mine = player.level();
        List<Integer> shut = new ArrayList<>(trail.tunnels);
        for (int i = 0; i < 6; i++) {
            int cell = near(player);
            if (cell < 0) continue;
            List<Integer> ways = Maze.tunnels(cell);
            shut.add(ways.get(player.getRandom().nextInt(ways.size())));
        }
        for (int tunnel : shut) if (shut(mine, state, trail.floor, tunnel)) return true;
        return false;
    }

    /** Fills a tunnel with rock, and opens another if it has to, where nobody can see either. False if nothing changed. */
    static boolean shut(ServerLevel mine, MineState state, int floor, int tunnel) {
        Maze maze = state.floors.get(floor);
        if (!maze.isOpen(tunnel) || !mayChange(mine, state, floor, tunnel)) return false;
        int opened = maze.swap(tunnel, t -> mayChange(mine, state, floor, t), true, new Random(mine.getRandom().nextLong()), state.stops(floor));
        if (opened == -2) return false;
        fill(mine, state, floor, tunnel, false);
        if (opened >= 0) fill(mine, state, floor, opened, true);
        state.save(mine);
        mine.playSound(null, tunnelMiddle(floor, tunnel), Things.ROCK_SHIFT, SoundSource.BLOCKS, 1.2f, 0.8f + mine.getRandom().nextFloat() * 0.3f);
        return true;
    }

    /** Whether a tunnel is out of everyone's sight, has nobody and nothing in it, and is still exactly as the mine left it. */
    static boolean mayChange(ServerLevel mine, MineState state, int floor, int tunnel) {
        BlockPos middle = tunnelMiddle(floor, tunnel);
        if (!mine.isLoaded(middle)) return false;
        AABB box = box(floor, tunnel);
        for (Player player : mine.players()) {
            if (box.inflate(CLEAR).contains(player.position())) return false;
            boolean east = tunnel < Maze.EAST;
            for (double end : new double[] {-1.6, 0, 1.6}) for (double side : new double[] {-1.2, 0, 1.2}) for (double up : new double[] {-0.9, 1.3}) {
                if (visible(player, Vec3.atCenterOf(middle).add(east ? end : side, up, east ? side : end))) return false;
            }
        }
        if (!mine.getEntities((Entity) null, box, e -> true).isEmpty()) return false;
        boolean open = state.floors.get(floor).isOpen(tunnel);
        for (BlockPos pos : BlockPos.betweenClosed(box.contract(0.1, 0.1, 0.1))) if (!mine.getBlockState(pos).equals(planned(state, floor, tunnel, pos, open))) return false;
        return true;
    }

    private static boolean visible(Player player, Vec3 point) {
        return Spots.ahead(player, point) > 0.2 && !Spots.blocked(player, point);
    }

    private static void fill(ServerLevel mine, MineState state, int floor, int tunnel, boolean open) {
        for (BlockPos pos : BlockPos.betweenClosed(box(floor, tunnel).contract(0.1, 0.1, 0.1))) mine.setBlock(pos, planned(state, floor, tunnel, pos, open), QUIETLY);
    }

    // ---------------------------------------------------------------- where things are

    /** The floor a block is on, or -1 on a ladder between two. */
    static int floor(BlockPos pos) {
        for (int i = 0; i < FLOORS; i++) if (pos.getY() >= FLOOR_Y[i] - 1 && pos.getY() <= FLOOR_Y[i] + 6) return i;
        return -1;
    }

    static int cell(BlockPos pos) {
        int x = Math.floorDiv(pos.getX(), PITCH), z = Math.floorDiv(pos.getZ(), PITCH);
        return x < 0 || z < 0 || x >= Maze.SIZE || z >= Maze.SIZE ? -1 : z * Maze.SIZE + x;
    }

    /** The block a player stands in, in the middle of a cell. */
    static BlockPos middle(int floor, int cell) {
        return new BlockPos(cell % Maze.SIZE * PITCH + PITCH / 2, FLOOR_Y[floor] + 1, cell / Maze.SIZE * PITCH + PITCH / 2);
    }

    static BlockPos lampAt(int floor, int cell) {
        return middle(floor, cell).above(2);
    }

    static BlockPos tunnelMiddle(int floor, int tunnel) {
        BlockPos from = middle(floor, Maze.from(tunnel)).above();
        return tunnel < Maze.EAST ? from.east(PITCH / 2) : from.south(PITCH / 2);
    }

    /** The three blocks each way that change. */
    private static AABB box(int floor, int tunnel) {
        BlockPos middle = tunnelMiddle(floor, tunnel);
        return AABB.encapsulatingFullBlocks(middle.offset(-1, -1, -1), middle.offset(1, 1, 1));
    }

    static boolean special(MineState state, int floor, int cell) {
        return cell == state.lift || cell == state.fakeLift[floor] || floor < BOTTOM && cell == state.down[floor] || floor > TOP && cell == state.down[floor - 1]
                || floor == BOTTOM && cell == state.grave;
    }

    /** The real lift and the place he died never go dark. */
    private static boolean keepsLight(MineState state, int floor, int cell) {
        return cell == state.lift || floor == BOTTOM && cell == state.grave;
    }

    /** What the mine puts at a block of a tunnel: rock, or air with a beam across. */
    static BlockState planned(MineState state, int floor, int tunnel, BlockPos pos, boolean open) {
        BlockPos middle = tunnelMiddle(floor, tunnel);
        boolean east = tunnel < Maze.EAST;
        if (!open) return rock(state, pos, 3);
        return pos.getY() == middle.getY() + 1 && (east ? pos.getX() == middle.getX() : pos.getZ() == middle.getZ())
                ? Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, east ? Direction.Axis.Z : Direction.Axis.X) : Blocks.AIR.defaultBlockState();
    }

    private static int hash(MineState state, BlockPos pos) {
        return new Random(state.seed ^ pos.asLong() * 0x9E3779B97F4A7C15L).nextInt(1000);
    }

    /** Rock, the more broken the higher the number. */
    private static BlockState rock(MineState state, BlockPos pos, int broken) {
        int n = hash(state, pos);
        return (n < broken * 200 ? Blocks.COBBLED_DEEPSLATE : n < broken * 200 + 120 ? Blocks.TUFF : Blocks.DEEPSLATE).defaultBlockState();
    }

    // ---------------------------------------------------------------- building it

    /** Cuts the whole mine out of the dimension's solid rock, once. */
    private record Digger(ServerLevel mine, MineState state) {
        void dig() {
            for (int x = 0; x <= Maze.SIZE * PITCH >> 4; x++) for (int z = 0; z <= Maze.SIZE * PITCH >> 4; z++) mine.getChunk(x, z);
            Random random = new Random(state.seed);
            for (int floor = 0; floor < FLOORS; floor++) {
                for (int cell = 0; cell < Maze.CELLS; cell++) cell(floor, cell, random);
                for (int tunnel = 0; tunnel < Maze.TUNNELS; tunnel++) {
                    BlockPos m = tunnelMiddle(floor, tunnel);
                    boolean east = tunnel < Maze.EAST;
                    line(m.offset(-1, -1, -1), m.offset(1, 1, 1), floor);
                    for (int side : new int[] {-2, 2}) for (int up = -1; up <= 1; up++) {        // props, let into the walls
                        set(m.offset(east ? 0 : side, up, east ? side : 0), Blocks.DARK_OAK_LOG.defaultBlockState());
                    }
                    fill(mine, state, floor, tunnel, state.floors.get(floor).isOpen(tunnel));
                }
            }
            lifts();
            for (int floor = 0; floor < BOTTOM; floor++) shaft(floor);
            grave();
        }

        private void set(BlockPos pos, BlockState what) {
            mine.setBlock(pos, what, QUIETLY);
        }

        private void set(BlockPos pos, Block what) {
            set(pos, what.defaultBlockState());
        }

        private void clear(BlockPos a, BlockPos b, int floor) {
            line(a, b, floor);
            for (BlockPos pos : BlockPos.betweenClosed(a, b)) set(pos, Blocks.AIR);
        }

        /** Roughens the rock round a hole, and leaves a little ore showing: more, and better, further down. */
        private void line(BlockPos a, BlockPos b, int floor) {
            for (BlockPos pos : BlockPos.betweenClosed(a.offset(-1, -1, -1), b.offset(1, 1, 1))) {
                if (!mine.getBlockState(pos).is(Blocks.DEEPSLATE)) continue;
                int n = hash(state, pos.above(1000));
                set(pos, n < 14 ? Blocks.DEEPSLATE_COAL_ORE.defaultBlockState() : n < 14 + 5 * floor ? Blocks.DEEPSLATE_IRON_ORE.defaultBlockState()
                        : n < 14 + 8 * floor ? Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState() : n < 14 + 9 * floor && floor == BOTTOM ? Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState()
                        : rock(state, pos, 1));
            }
        }

        private void cell(int floor, int cell, Random random) {
            BlockPos m = middle(floor, cell);
            boolean room = special(state, floor, cell) || random.nextInt(6) == 0;
            if (room) {
                clear(m.offset(-ROOM, 0, -ROOM), m.offset(ROOM, 2, ROOM), floor);
                if (!special(state, floor, cell)) for (int x : new int[] {-2, 2}) for (int z : new int[] {-2, 2}) {
                    if (random.nextInt(3) > 0) for (int y = 0; y < 3; y++) set(m.offset(x, y, z), Blocks.DARK_OAK_LOG);
                }
            } else {
                clear(m.offset(-1, 0, -1), m.offset(1, 2, 1), floor);
                for (int tunnel : Maze.tunnels(cell)) {         // the ends of its tunnels, whether or not they're open now
                    BlockPos way = tunnelMiddle(floor, tunnel).below().subtract(m);
                    int x = Integer.signum(way.getX()), z = Integer.signum(way.getZ());
                    BlockPos a = m.offset(x * 2, 0, z * 2), b = m.offset(x * 3, 0, z * 3);
                    clear(a.offset(-Math.abs(z), 0, -Math.abs(x)), b.offset(Math.abs(z), 2, Math.abs(x)), floor);
                }
            }
            set(lampAt(floor, cell), Things.MINE_LAMP.defaultBlockState().setValue(MineLampBlock.LIT, keepsLight(state, floor, cell)
                    || cell != state.fakeLift[floor] && random.nextInt(10) < 6 - floor));
            if (special(state, floor, cell)) return;
            Direction way = Direction.Plane.HORIZONTAL.getRandomDirection(mine.getRandom());
            BlockPos corner = m.offset(room ? ROOM : 1, 0, room ? -ROOM : -1);
            switch (random.nextInt(14)) {
                case 0, 1 -> {
                    set(corner, Blocks.BARREL);
                    if (mine.getBlockEntity(corner) instanceof BarrelBlockEntity barrel) for (int i = 0; i < 3 + random.nextInt(3); i++) barrel.setItem(random.nextInt(27), loot(floor, random));
                }
                case 2 -> set(corner, Things.MINERS_BAG.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, way));
                case 3, 4 -> set(corner.above(2), Blocks.COBWEB);
                case 5 -> set(corner, Things.COLD_LAMP.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, way));
                case 6 -> set(corner, Blocks.COBBLED_DEEPSLATE_SLAB);
                case 7, 8 -> {
                    BlockPos at = corner.above();
                    if (room || corner.getZ() < m.getZ()) {
                        // The corner's east side is rock in a room and in a narrow cell alike only at the corners.
                        if (mine.getBlockState(at.east()).isFaceSturdy(mine, at.east(), Direction.WEST)) {
                            set(at, (random.nextBoolean() ? Things.TALLY : Things.HAND).defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
                        }
                    }
                }
                default -> {}
            }
        }

        private static ItemStack loot(int floor, Random random) {
            Item[][] things = {{Items.TORCH, Items.COAL, Items.BREAD, Items.STRING, Items.CANDLE, Items.RAIL},
                    {Items.TORCH, Items.RAW_IRON, Items.BAKED_POTATO, Items.REDSTONE, Items.LAPIS_LAZULI, Items.LANTERN},
                    {Items.RAW_GOLD, Items.DIAMOND, Items.EMERALD, Items.GOLDEN_CARROT, Items.EXPERIENCE_BOTTLE, Items.TORCH}};
            Item item = things[floor][random.nextInt(6)];
            return new ItemStack(item, item == Items.DIAMOND || item == Items.LANTERN ? 1 : 1 + random.nextInt(floor == BOTTOM ? 3 : 5));
        }

        private void lifts() {
            for (int floor = 0; floor < FLOORS; floor++) for (boolean fake : new boolean[] {false, true}) {
                BlockPos m = middle(floor, fake ? state.fakeLift[floor] : state.lift);
                for (int x : new int[] {-2, 2}) for (int z : new int[] {-2, 2}) for (int y = 0; y < 3; y++) set(m.offset(x, y, z), Blocks.IRON_BARS);
                for (BlockPos pos : BlockPos.betweenClosed(m.offset(-1, -1, -1), m.offset(1, -1, 1))) set(pos, Blocks.DARK_OAK_PLANKS);
                set(m, fake ? Things.FALSE_BELL : Things.LIFT_BELL);
            }
        }

        /** A ladder down a hole, with a trapdoor over it so nobody falls in by accident. */
        private void shaft(int floor) {
            BlockPos top = middle(floor, state.down[floor]).offset(2, -1, 0), end = middle(floor + 1, state.down[floor]).offset(2, 0, 0);
            for (BlockPos pos = end; pos.getY() < top.getY(); pos = pos.above()) {
                set(pos.east(), pos.getY() <= end.getY() + 2 ? Blocks.DARK_OAK_LOG : Blocks.DEEPSLATE);
                for (Direction way : new Direction[] {Direction.WEST, Direction.NORTH, Direction.SOUTH}) if (pos.getY() > end.getY() + 2) set(pos.relative(way), Blocks.DEEPSLATE);
                set(pos, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
            }
            set(top.east(), Blocks.DARK_OAK_PLANKS);
            set(top, Blocks.DARK_OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.WEST).setValue(TrapDoorBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
        }

        /** Rubble in the back corners, clear of the tunnel between them, what's left of him against it, and his things. */
        private void grave() {
            BlockPos m = middle(BOTTOM, state.grave);
            for (int x : new int[] {-3, -2, 2, 3}) for (int y = 0; y < Math.abs(x); y++) set(m.offset(x, y, -ROOM), rock(state, m.offset(x, y, -ROOM), 3));
            set(m.offset(-1, 0, -2), Blocks.SKELETON_SKULL);
            set(m.offset(0, 0, -2), Things.CAIRN);
            set(m.offset(ROOM, 0, 1), Things.LOCKER.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
            set(m.offset(-ROOM, 0, 1), Things.TOOL_CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        }
    }
}
