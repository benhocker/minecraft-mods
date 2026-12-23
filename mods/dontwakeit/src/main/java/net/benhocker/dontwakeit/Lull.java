package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.benhocker.dontwakeit.entity.TownsfolkEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * Lull, the village over the mine: one in each world, on land no chunk of which existed before. Glad to see you by day. By
 * night they stand round the shaft and sing it to sleep, and anybody they catch watching goes down it.
 */
public final class Lull {
    public static final int PEOPLE = Village.HOUSES.stream().mapToInt(h -> h.people().size()).sum();
    /** How near a player has to come before it's built: well before they could see it. */
    private static final int BUILD = 320;
    /** Chunks each way from the middle one that the village touches. */
    private static final int CHUNKS = (Village.REACH >> 4) + 1;
    /** Ticks a chunk may have had somebody near it, and still count as untouched land. */
    private static final int USED = 1200;

    private static int tries, ready;
    private static final Set<UUID> FALLING = new HashSet<>();

    private Lull() {}

    static void forget() {
        tries = ready = 0;
        FALLING.clear();
    }

    /** Where a person would stand in the middle, over the shaft. */
    public static BlockPos middle(MinecraftServer server) {
        BlockPos site = LullState.get(server).site;
        return site == null ? BlockPos.ZERO : site.above();
    }

    /** Whether they've got their hoods up. */
    public static boolean cult(ServerLevel level) {
        long time = Haunt.clock(level.getServer()) % Haunt.DAY;
        return time >= 13000 && time < 23000 && HauntState.get(level.getServer()).enabled;
    }

    static boolean near(ServerPlayer player, int range) {
        LullState state = LullState.get(player.level().getServer());
        return state.built && Haunt.inOverworld(player) && apart(state.site, player.blockPosition()) < range;
    }

    private static double apart(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    // ---------------------------------------------------------------- finding a place and building it

    static void tick(MinecraftServer server) {
        LullState state = LullState.get(server);
        if (state.site == null) {
            look(server, state);
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!Haunt.inOverworld(player) || player.isSpectator()) continue;
            double far = apart(state.site, player.blockPosition());
            if (!state.built) {
                if (far < BUILD && raise(server, state)) return;
            } else if (far < 2.2 && player.getY() < state.site.getY() - 2) fall(player, "You fall for much longer than the hole is deep.");
        }
    }

    /** Tries one place a tick, further out and less fussy as it goes on, until one will do. */
    private static void look(MinecraftServer server, LullState state) {
        ServerLevel level = server.overworld();
        RandomSource random = level.getRandom();
        BlockPos spawn = level.getRespawnData().pos();
        double angle = random.nextDouble() * Math.TAU, far = 600 + random.nextDouble() * (300 + 4 * tries++);
        int x = spawn.getX() + (int) (Math.cos(angle) * far), z = spawn.getZ() + (int) (Math.sin(angle) * far);
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z)) || !flat(level, x, z, tries < 80 ? 6 : tries < 240 ? 12 : 24) || !untouched(level, x, z)) return;
        BlockPos other = level.findNearestMapStructure(StructureTags.VILLAGE, new BlockPos(x, 64, z), 1, false);
        if (other != null && apart(other, new BlockPos(x, 0, z)) < 160) return;
        state.site = new BlockPos(x, 0, z);
        state.save(server);
        tries = 0;
    }

    private static boolean flat(ServerLevel level, int x, int z, int most) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        RandomState noise = level.getChunkSource().randomState();
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int dx = -30; dx <= 30; dx += 30) for (int dz = -30; dz <= 30; dz += 30) {
            int top = generator.getFirstOccupiedHeight(x + dx, z + dz, Heightmap.Types.WORLD_SURFACE_WG, level, noise);
            if (top < level.getSeaLevel() || top > generator.getFirstOccupiedHeight(x + dx, z + dz, Heightmap.Types.OCEAN_FLOOR_WG, level, noise)) return false;
            low = Math.min(low, top);
            high = Math.max(high, top);
            if (high - low > most) return false;
        }
        return true;
    }

    /** Whether not one chunk of it has ever been made. */
    private static boolean untouched(ServerLevel level, int x, int z) {
        for (int cx = -CHUNKS; cx <= CHUNKS; cx++) for (int cz = -CHUNKS; cz <= CHUNKS; cz++) {
            ChunkPos chunk = new ChunkPos((x >> 4) + cx, (z >> 4) + cz);
            if (level.getChunkSource().hasChunk(chunk.x(), chunk.z())) return false;
            if (level.getChunkSource().chunkMap.read(chunk).join().filter(tag -> tag.getStringOr("Status", "").endsWith("full")).isPresent()) return false;
        }
        return true;
    }

    /** Has the land made, one chunk a tick, and then puts the village on it. True once it's up. */
    private static boolean raise(MinecraftServer server, LullState state) {
        ServerLevel level = server.overworld();
        int across = 2 * CHUNKS + 1, cx = state.site.getX() >> 4, cz = state.site.getZ() >> 4;
        if (ready < across * across) {
            level.getChunk(cx - CHUNKS + ready % across, cz - CHUNKS + ready / across);
            ready++;
            return false;
        }
        ready = 0;
        for (int i = 0; i < across * across; i++) if (level.getChunk(cx - CHUNKS + i % across, cz - CHUNKS + i / across).getInhabitedTime() > USED) {
            state.site = null;          // somebody's been living here while the mod was off: it isn't ours to flatten
            state.save(server);
            return false;
        }
        state.site = state.site.atY(Village.ground(level, state.site.getX(), state.site.getZ()));
        new Village(level, state.site).build();
        for (int i = 0; i < Village.HOUSES.size(); i++) if (Village.HOUSES.get(i).people().isEmpty()) state.gone.add(i);
        state.built = true;
        state.save(server);
        people(level, state);
        write(server, state);
        for (ServerPlayer player : level.players()) if (apart(state.site, player.blockPosition()) < Village.REACH) arrive(player);
        return true;
    }

    /** Straight there, for testing, building it first if need be. */
    static boolean visit(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        LullState state = LullState.get(server);
        for (int i = 0; i < 600 && state.site == null; i++) look(server, state);
        for (int i = 0; i < 200 && state.site != null && !state.built; i++) raise(server, state);
        if (state.built) arrive(player);
        return state.built;
    }

    private static void arrive(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        BlockPos gate = gate(server);
        player.teleportTo(server.overworld(), gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5, Set.of(), 180, 0, true);
    }

    /** Somewhere to stand by the road in. */
    private static BlockPos gate(MinecraftServer server) {
        BlockPos gate = Village.gate(LullState.get(server).site);
        server.overworld().getChunk(gate);
        return Spots.surface(server.overworld(), gate.getX(), gate.getZ());
    }

    private static void people(ServerLevel level, LullState state) {
        int place = 0;
        for (int house = 0; house < Village.HOUSES.size(); house++) for (String name : Village.HOUSES.get(house).people()) {
            TownsfolkEntity person = Things.TOWNSFOLK.create(level, EntitySpawnReason.EVENT);
            if (person == null) continue;
            BlockPos at = Village.HOUSES.get(house).step(state.site);
            person.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
            person.settle(house, place, place % TownsfolkEntity.FACES, name);
            level.addFreshEntity(person);
            place++;
        }
    }

    // ---------------------------------------------------------------- who's left

    static List<TownsfolkEntity> living(ServerLevel level, int house) {
        return List.copyOf(level.getEntities(Things.TOWNSFOLK, p -> p.isAlive() && p.house() == house));
    }

    /** The house whose front door this is, or -1. */
    static int houseAt(LullState state, BlockPos door) {
        if (state.built) for (int i = 0; i < Village.HOUSES.size(); i++) if (Village.HOUSES.get(i).door(state.site).equals(door)) return i;
        return -1;
    }

    public static boolean given(MinecraftServer server, int house) {
        return LullState.get(server).gone.contains(house);
    }

    static int left(LullState state) {
        int left = 0;
        for (int i = 0; i < Village.HOUSES.size(); i++) if (!state.gone.contains(i)) left += Village.HOUSES.get(i).people().size();
        return left;
    }

    static void empty(MinecraftServer server, LullState state, int house) {
        living(server.overworld(), house).forEach(TownsfolkEntity::discard);
        state.gone.add(house);
        state.save(server);
        write(server, state);
    }

    /** The sign at the gate and the list in the chapel, brought up to date. */
    private static void write(MinecraftServer server, LullState state) {
        ServerLevel level = server.overworld();
        if (level.getBlockEntity(Village.sign(state.site)) instanceof SignBlockEntity sign) {
            List<Component> lines = List.of(Component.literal("LULL"), Component.literal("All are kept"), Component.empty(), Component.literal(left(state) + " souls"));
            sign.setText(new SignText(lines, lines, DyeColor.WHITE, false), SignTextSlot.FRONT);
            sign.setWaxed(true);
        }
        if (!(level.getBlockEntity(Village.lectern(state.site)) instanceof LecternBlockEntity lectern)) return;
        MutableComponent page = Component.literal("THOSE GIVEN,\nTHOSE TO GIVE\n\n").append(given("S. Marrow")).append(given("M. Marrow")).append(given("Pip Marrow")).append(given("The Sextons"));
        MutableComponent rest = Component.empty();
        for (int i = 0; i < Village.HOUSES.size(); i++) for (String name : Village.HOUSES.get(i).people()) rest.append(state.gone.contains(i) ? given(name) : Component.literal(name + "\n"));
        String you = server.getPlayerList().getPlayers().isEmpty() ? "You" : server.getPlayerList().getPlayers().getFirst().getName().getString();
        rest.append(Component.literal("\n" + you + "\n"));
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("The List"), "Rev. Ames", 0,
                List.of(Filterable.passThrough(page), Filterable.passThrough(rest)), true));
        lectern.setBook(book);
        lectern.setChanged();
    }

    private static Component given(String name) {
        return Component.literal(name + "\n").withStyle(ChatFormatting.STRIKETHROUGH);
    }

    // ---------------------------------------------------------------- meeting them

    public static void talk(ServerPlayer player, TownsfolkEntity person) {
        MinecraftServer server = player.level().getServer();
        LullState state = LullState.get(server);
        HauntState haunt = HauntState.get(server);
        person.getLookControl().setLookAt(player);
        if (person.look() != TownsfolkEntity.Look.DAY) {
            Haunt.tell(player, person.getName().getString() + " only smiles, and goes on humming.");
            return;
        }
        if (haunt.enabled && person.place() == 0 && !state.met) {
            state.met = true;
            state.save(server);
            player.getInventory().placeItemBackInInventory(new ItemStack(Things.BLACK_CHALK, 2), Prediction.SERVER_ONLY);
            say(player, person, "You've heard it, then. We all have. It only wants company. One line, on a door, after dark, and go home. It needn't be a door here. By morning there's a gift on the step and a good long quiet.");
            return;
        }
        List<String> lines = new ArrayList<>(List.of("Lovely day. It's always a lovely day.", "You'll stay for the singing? No. No, best be off by dark.", "Mind the shaft. The rail's only for show.",
                "We don't dig any more. There's no need to go bothering it.", "Marrow? He was very brave about it. After the first day."));
        if (state.gone.size() > 2) lines.addAll(List.of("Such a kindness you did us. We've put the kettle on their stove.", "We know it was you. We don't mind. Somebody has to.", "Quieter street, now. Nicer."));
        if (haunt.awake && !Haunt.quiet(server)) lines.addAll(List.of("Did you feel that? In your feet? Best somebody sees to it.", "The Reverend has chalk, if you've run out."));
        if (person.place() == 0 && haunt.enabled && player.getInventory().countItem(Things.BLACK_CHALK) == 0 && state.doors.stream().noneMatch(LullState.Door::yours)) {
            player.getInventory().placeItemBackInInventory(new ItemStack(Things.BLACK_CHALK), Prediction.SERVER_ONLY);
            say(player, person, "Another piece, then. You're getting the hang of it.");
            return;
        }
        say(player, person, lines.get(player.getRandom().nextInt(lines.size())));
    }

    private static void say(ServerPlayer player, TownsfolkEntity person, String line) {
        player.sendSystemMessage(Component.literal(person.getName().getString() + ": ").withStyle(ChatFormatting.GOLD).append(Component.literal(line).withStyle(ChatFormatting.GRAY)));
    }

    /** They have you. Nothing's taken and nothing hurts: it's only a long way down. */
    public static void push(ServerPlayer player) {
        fall(player, "Hands, gentle ones, a great many of them. Then nothing under your feet.");
    }

    private static void fall(ServerPlayer player, String words) {
        MinecraftServer server = player.level().getServer();
        if (!HauntState.get(server).enabled || !FALLING.add(player.getUUID())) return;
        player.stopRiding();
        player.resetFallDistance();
        Cue.send(player, Cue.Kind.BLACKOUT, 50);
        Haunt.hear(player, Things.CAUGHT, player.position(), 1f, 1f);
        Haunt.later(server, 14, () -> {
            FALLING.remove(player.getUUID());
            if (player.isRemoved() || !player.isAlive() || !Haunt.inOverworld(player)) return;
            Mine.drag(player);
            // The way back up comes out by the road, not in the middle of them.
            player.setAttached(Mine.WAY_OUT, GlobalPos.of(Level.OVERWORLD, gate(server)));
            Haunt.rouse(player);
            Haunt.tell(player, words);
        });
    }

    /** Roughly where it is from here, for anybody reading his letters, or null if nobody knows yet. */
    public static Optional<String> bearing(ServerPlayer player) {
        LullState state = LullState.get(player.level().getServer());
        if (state.site == null || !Haunt.inOverworld(player)) return Optional.empty();
        double far = apart(state.site, player.blockPosition());
        if (far < 60) return Optional.of("You're standing in it.");
        String[] ways = {"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};
        double angle = Math.toDegrees(Math.atan2(state.site.getZ() - player.getZ(), state.site.getX() - player.getX()));
        return Optional.of("It's addressed from Lull. That would be about " + Math.max(1, Math.round(far / 50)) * 50 + " blocks " + ways[Math.floorMod(Math.round(angle / 45), 8)] + " of here.");
    }
}
