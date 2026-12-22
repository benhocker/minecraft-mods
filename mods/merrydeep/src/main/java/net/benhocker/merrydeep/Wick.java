package net.benhocker.merrydeep;

import static net.benhocker.merrydeep.Town.FLOOR;

import java.util.List;

import net.benhocker.merrydeep.entity.PuppetEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The part nobody has to find: five lost letters, the gap in the plywood they go in, and the electrician
 * who comes out when they've all been posted. Wick shows you round behind the set, and holds the
 * emergency door at the Big Applause, once.
 */
public final class Wick {
    public static final int LETTERS = 5;
    /** Behind the counter, behind Nan's cart, behind the salon, at the end of the walkway, behind the Pudding Molds. */
    public static final BlockPos[] SPOTS = {new BlockPos(-15, FLOOR + 1, 6), new BlockPos(31, FLOOR + 1, 10), new BlockPos(36, FLOOR + 1, -20),
            new BlockPos(81, Backlot.CATWALK + 1, -8), new BlockPos(62, FLOOR + 1, 21)};
    /** Behind the wall: the room, and the gap that becomes the way in. */
    public static final int WEST = Town.STREET_END + 1, EAST = WEST + 10, NORTH = 5, SOUTH = 30, HIGH = 10;
    public static final BlockPos GAP = new BlockPos(Town.STREET_END, FLOOR + 2, 7);
    private static final int HOME = 9, END = 28, PATH = WEST + 3;
    private static final double PACE = 0.14;
    /** Lamps along the wall, that come on as Wick gets to them. */
    private static final int[] LAMPS = {8, 14, 20, 26};
    static final int SHY = 1, HOLDING = 2;

    private static final String[][] PAGES = {
            {"CASTING CALL\n\nWanted for a cheerful undersea program:\n\n- one manatee, motherly\n- one worm, talkative\n- one shrimp, any temper\n- one flounder, optimistic",
                    "Also wanted: townspeople. No lines. Must be able to smile for long periods.\n\nWe will provide the smiles."},
            {"MEMO\nTo: Wardrobe\n\nThe smiles are lovely. Everyone agrees.\n\nCould they come off at night?",
                    "Reply from Wardrobe:\n\nThey could on Monday."},
            {"EPISODE 41\nProduction log\n\n9:00 Everyone in places.\n9:10 Mail carrier delivers a letter on camera. It isn't in the script.",
                    "9:11 The cast read it.\n9:12 The cast stop.\n9:40 We are still filming. Nobody has blinked.\n\n10:00 New mail carrier hired."},
            {"Dear Merrydeep,\n\nI am six. I watch every day. Yesterday you waved and I waved and you kept waving.",
                    "My TV was not plugged in.\n\nPlease say hi to the light fish at the back. Nobody ever does.\n\nLove, a viewer"},
            {"To whoever finds the rest,\n\nI only do the lights. I'm not in it. I asked them to turn it off and they laughed, and then they couldn't stop.",
                    "I've posted what I could out through the gap, and the current took it.\n\nIf you find them all, put them back. Then I'll know it's safe to come out.\n\nW."}};

    private static final String[] HELLO = {"Oh! Oh, no. You came in. You, um. You posted them. All five.",
            "I'm Wick. I do the lights. I was never in it. I'm a bit much to look at, they said.", "Mind the ropes. You can follow my light. I don't mind being followed, if I know about it."};
    private static final String[] CHAT = {"Those seats are for the live audience. We never had a live audience.",
            "The sea's darker back here. They only painted the front.", "I knew the mail carrier before you. And the one before that.",
            "They clap at the big shell every night. I've counted. It's always the same clap."};
    private static final String DOOR = "This is the emergency door. It comes out in the big shell. If it goes badly in there, I'll have it open for you. Once. The hinge only has one more in it.";
    private static final String HINGE = "That was the hinge going. Sorry. You looked like you needed it.";
    private static final String[] AFTER = {"It's off. I switched it off at the wall as well, to be sure. You can hear the sea. I'd never heard it.",
            "Nan came round the back with soup. She said hi. She just said it, like that.", "I might put one lamp out in the street. Just one. For people walking home."};

    private static PuppetEntity wick;
    private static boolean met;
    private static int holding;

    private Wick() {}

    // ---------------------------------------------------------------- the letters

    /** Puts out whatever should be there and isn't. Safe to do again and again. */
    static void place(ServerLevel level) {
        ShowState state = ShowState.get(level.getServer());
        Town t = new Town(level, false);
        for (int i = 0; i < LETTERS; i++) {
            Block now = level.getBlockState(SPOTS[i]).getBlock();
            if (state.found(i) ? now == Merrydeep.LOST_LETTER : now == Town.WATER) t.set(SPOTS[i].getX(), SPOTS[i].getY(), SPOTS[i].getZ(), state.found(i) ? Town.WATER : Merrydeep.LOST_LETTER);
        }
        if (state.wick()) {
            if (!level.getBlockState(new BlockPos(PATH, FLOOR + 4, SOUTH + 1)).is(Merrydeep.EXIT_SIGN)) room(t);
            t.fill(GAP.getX(), FLOOR + 1, GAP.getZ() - 1, GAP.getX(), FLOOR + 3, GAP.getZ() + 1, Town.WATER);
        } else if (!level.getBlockState(GAP).is(Merrydeep.MAIL_GAP)) {
            t.fill(GAP.getX(), FLOOR + 1, GAP.getZ() - 1, GAP.getX(), FLOOR + 3, GAP.getZ() + 1, Merrydeep.PLYWOOD);
            t.set(GAP.getX(), GAP.getY(), GAP.getZ(), Merrydeep.MAIL_GAP);
        }
        t.fill(GAP.getX() - 4, FLOOR + 1, GAP.getZ() - 1, GAP.getX() - 1, FLOOR + 3, GAP.getZ() + 1, Town.WATER);     // coral grows anywhere
    }

    static void pickUp(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.level();
        int i = List.of(SPOTS).indexOf(pos);
        if (i < 0) return;
        ShowState state = ShowState.get(level.getServer());
        if (!state.found(i)) {
            state.withMail(state.mail() | 1 << i).save(level.getServer());
            Show.give(player, Show.book(title(i), "Unknown", PAGES[i]));
            int found = Integer.bitCount(ShowState.get(level.getServer()).mail() & ShowState.ALL_FOUND);
            Missions.hint(player, "A lost letter. " + found + " of " + LETTERS + ".");
            if (found == 1) player.sendSystemMessage(Component.literal("It's addressed to \"the gap in the plywood, end of the street\".").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        level.setBlock(pos, Town.WATER.defaultBlockState(), Town.FLAGS);
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1f, 0.9f);
    }

    private static String title(int i) {
        return "Lost Letter " + (i + 1) + " of " + LETTERS;
    }

    private static boolean isLetter(ItemStack stack) {
        WrittenBookContent book = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        return book != null && book.title().raw().startsWith("Lost Letter ");
    }

    /** In they go. Ones you've found but dropped somewhere count too, or they could be lost for good. */
    static void post(ServerPlayer player) {
        ServerLevel level = player.level();
        ShowState state = ShowState.get(level.getServer());
        int found = state.mail() & ShowState.ALL_FOUND, posted = state.mail() >> LETTERS & ShowState.ALL_FOUND;
        if (found == posted) {
            Missions.hint(player, posted == 0 ? "A gap, just wide enough for a letter. Somebody's breathing behind it." : posted + " of " + LETTERS + " posted. Somebody's waiting for the rest.");
            return;
        }
        player.getInventory().clearOrCountMatchingItems(Wick::isLetter, false, 64, player.inventoryMenu.getCraftSlots());
        state.withMail(state.mail() | found << LETTERS).save(level.getServer());
        level.playSound(null, GAP, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1f, 0.6f);
        if (found != ShowState.ALL_FOUND) {
            Missions.narrate(level, "Something takes it, very gently. A small light comes on behind the gap. Somebody reads, and sniffs, and the light goes out. (" + Integer.bitCount(found) + " of " + LETTERS + ")");
            return;
        }
        place(level);
        level.playSound(null, GAP, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 1.5f, 0.6f);
        Missions.narrate(level, "The light comes on, and stays on. Somebody unscrews the plywood from the other side, one careful screw at a time.");
    }

    /** For the command: all posted, or none of it ever happened. */
    static void all(ServerLevel level, boolean posted) {
        ShowState.get(level.getServer()).withMail(posted ? ShowState.ALL_FOUND | ShowState.ALL_FOUND << LETTERS : 0).save(level.getServer());
        forget();
        place(level);
    }

    // ---------------------------------------------------------------- behind the set

    public static boolean behind(Entity e) {
        return e.getX() > WEST - 0.2 && e.getX() < EAST + 1 && e.getZ() > NORTH - 0.2 && e.getZ() < SOUTH + 1 && e.getY() < FLOOR + HIGH;
    }

    /** Where nobody has ever sat: two rows, facing the back of a wall. */
    static List<Vec3> seats() {
        return java.util.stream.IntStream.rangeClosed(0, 13).filter(i -> i / 2 != 5).mapToObj(i -> new Vec3(EAST - 3 + i % 2 * 2 + 0.5, FLOOR + 1.5, 14.5 + i / 2 * 2)).toList();
    }

    private static void room(Town t) {
        Block black = Town.felt(DyeColor.BLACK);
        t.fill(WEST, FLOOR, NORTH - 1, EAST + 1, FLOOR, SOUTH + 1, Merrydeep.PLYWOOD);
        t.fill(WEST, FLOOR + 1, NORTH - 1, EAST + 1, FLOOR + HIGH, NORTH - 1, black);
        t.fill(WEST, FLOOR + 1, SOUTH + 1, EAST + 1, FLOOR + HIGH, SOUTH + 1, black);
        t.fill(EAST + 1, FLOOR + 1, NORTH, EAST + 1, FLOOR + HIGH, SOUTH, black);
        t.fill(WEST, FLOOR + HIGH, NORTH, EAST, FLOOR + HIGH, SOUTH, black);
        for (Vec3 seat : seats()) {
            t.set((int) seat.x, FLOOR + 1, (int) seat.z, Merrydeep.CLAM_SEAT);
            t.set((int) seat.x + 1, FLOOR + 1, (int) seat.z, Town.felt(DyeColor.RED));
        }
        RandomSource random = RandomSource.create(5);
        for (int i = 0; i < 22; i++) {                          // cut off at all heights, and none low enough to walk into
            int x = WEST + random.nextInt(EAST - WEST), z = NORTH + 1 + random.nextInt(SOUTH - NORTH - 1);
            t.fill(x, FLOOR + 4 + random.nextInt(4), z, x, FLOOR + HIGH - 1, z, Merrydeep.ROPE);
        }
        DyeColor[] flats = {DyeColor.LIGHT_BLUE, DyeColor.YELLOW, DyeColor.PINK};
        for (int i = 0; i < flats.length; i++) t.fill(EAST - 4 + i * 2, FLOOR + 1, NORTH + i, EAST - 3 + i * 2, FLOOR + 4 + i, NORTH + i, Town.paint(flats[i]));    // spare sky
        t.fill(PATH - 1, FLOOR + 1, SOUTH + 1, PATH + 1, FLOOR + 3, SOUTH + 1, Merrydeep.EMERGENCY_DOOR);
        t.set(PATH, FLOOR + 4, SOUTH + 1, Merrydeep.EXIT_SIGN);
    }

    // ---------------------------------------------------------------- Wick

    static void tick(ServerLevel level) {
        ShowState state = ShowState.get(level.getServer());
        if (level.getGameTime() % 15 == 0) {
            for (int i = 0; i < LETTERS; i++) {
                Vec3 at = Vec3.atCenterOf(SPOTS[i]);
                if (!state.found(i)) for (ServerPlayer p : level.players()) if (p.distanceToSqr(at) < 14 * 14) level.sendParticles(p, ParticleTypes.WAX_OFF, false, false, at.x, at.y + 0.3, at.z, 2, 0.3, 0.3, 0.3, 0);
            }
        }
        ServerPlayer near = level.players().stream().filter(p -> !p.isSpectator()).findFirst().orElse(null);
        if (!state.wick() || near == null) return;
        if (wick == null || wick.isRemoved()) wick = Missions.spawn(level, Merrydeep.WICK, PATH + 0.5, FLOOR + 1, HOME, 90f);
        near = Missions.nearest(level, wick);
        if (level.getGameTime() % 6 == 0) {
            Vec3 lamp = wick.position().add(Vec3.directionFromRotation(0, wick.getYRot()).scale(0.75)).add(0, 1.5, 0);
            level.sendParticles(ParticleTypes.GLOW, lamp.x, lamp.y, lamp.z, 1, 0.12, 0.12, 0.12, 0);
        }
        if (holding > 0) {
            holding--;
            if (holding == 0) wick.pose(PATH + 0.5, FLOOR + 1, HOME, 90f);
            return;
        }
        // Always a little way ahead of you, and home again when you go.
        double to = behind(near) ? Math.clamp(near.getZ() + 4, HOME, END) : HOME, z = wick.getZ() + Math.clamp(to - wick.getZ(), -PACE, PACE);
        boolean going = Math.abs(to - wick.getZ()) > PACE;
        wick.pose(PATH + 0.5, FLOOR + 1, z, going ? to > z ? 0f : 180f : Missions.yaw(near.getX() - wick.getX(), near.getZ() - z));
        int mood = !met && near.distanceTo(wick) < 9 ? SHY : 0;
        if (wick.getMood() != mood) wick.setMood(mood);
        for (int lamp : LAMPS) {
            Block want = z > lamp - 2 ? Blocks.SEA_LANTERN : Town.paint(DyeColor.GRAY);
            BlockPos at = new BlockPos(WEST, FLOOR + 5, lamp);
            if (!level.getBlockState(at).is(want)) {
                level.setBlock(at, want.defaultBlockState(), Town.FLAGS);
                level.playSound(null, at, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.6f, 0.7f);
            }
        }
    }

    static void talk(ServerPlayer player) {
        ServerLevel level = player.level();
        ShowState state = ShowState.get(level.getServer());
        level.playSound(null, player.blockPosition(), SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.NEUTRAL, 0.6f, 1.3f);
        if (!met) for (String line : HELLO) say(player, line);
        else if (state.calm()) say(player, AFTER[level.getRandom().nextInt(AFTER.length)]);
        else if (wick != null && wick.getZ() > END - 3) say(player, state.saved() ? HINGE : DOOR);
        else say(player, CHAT[level.getRandom().nextInt(CHAT.length)]);
        met = true;
    }

    static void say(ServerPlayer player, String line) {
        player.sendSystemMessage(Component.literal("Wick: ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(line).withStyle(ChatFormatting.WHITE)));
    }

    /** At the emergency door in the clam, for as long as it takes. */
    static void hold(ServerLevel level, Vec3 at, float yaw, int ticks) {
        if (wick == null || wick.isRemoved()) wick = Missions.spawn(level, Merrydeep.WICK, at.x, at.y, at.z, yaw);
        wick.pose(at.x, at.y, at.z, yaw);
        wick.setMood(HOLDING);
        holding = ticks;
    }

    static void forget() {
        if (wick != null) wick.discard();
        wick = null;
        met = false;
        holding = 0;
    }
}
