package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;

/**
 * What the haunting remembers about one world, saved with the overworld. Every place it reaches (the base, the mine, the
 * village, the nightmares) shares the one wakefulness level. Mutable: change a field, then call {@link #save}.
 */
public final class HauntState {
    public static final int MOST = 1000;

    private static final Codec<HauntState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("enabled", false).forGetter(s -> s.enabled),
            Codec.BOOL.optionalFieldOf("awake", false).forGetter(s -> s.awake),
            Codec.INT.optionalFieldOf("wake", 0).forGetter(s -> s.wake),
            Codec.LONG.optionalFieldOf("quiet_until", 0L).forGetter(s -> s.quietUntil),
            Codec.LONG.optionalFieldOf("next_catch", 0L).forGetter(s -> s.nextCatch),
            Codec.INT.optionalFieldOf("signs", 0).forGetter(s -> s.signs),
            Codec.INT.optionalFieldOf("sign_in", 0).forGetter(s -> s.signIn),
            Codec.INT.optionalFieldOf("bait_in", Bait.FIRST).forGetter(s -> s.baitIn),
            BlockPos.CODEC.optionalFieldOf("bait").forGetter(s -> Optional.ofNullable(s.bait)),
            BlockPos.CODEC.listOf().optionalFieldOf("marks", List.of()).forGetter(s -> s.marks),
            Codec.LONG.optionalFieldOf("rolled_night", -1L).forGetter(s -> s.rolledNight),
            Codec.LONG.optionalFieldOf("hunt_at", -1L).forGetter(s -> s.huntAt),
            Codec.LONG.optionalFieldOf("next_nightmare", 0L).forGetter(s -> s.nextNightmare)).apply(i, HauntState::new));

    public static final AttachmentType<HauntState> TYPE = AttachmentRegistry.create(DontWakeIt.id("haunt"), b -> b.persistent(CODEC));

    /** Off until somebody turns it on in this world. */
    public boolean enabled;
    /** Something has been taken, or somewhere has been entered, that shouldn't have been. */
    public boolean awake;
    /** How close the sleeper is to waking, 0 to {@link #MOST}. */
    public int wake;
    /** Bought peace: nothing happens until the overworld's clock gets here. */
    public long quietUntil;
    /** Game time before which nobody is caught again outside the mine. */
    public long nextCatch;
    /** How many signs there have been at the base. Each is a little closer than the last. */
    public int signs;
    /** Ticks of play left before the next sign, and the next thing left lying about. */
    public int signIn, baitIn;
    public BlockPos bait;
    /** Decals the haunting has put in the overworld, oldest first, so they can be taken away again. */
    public final List<BlockPos> marks;
    /** The last day whose night has been decided, and the overworld clock time he comes, or -1. */
    public long rolledNight, huntAt;
    /** Overworld clock time before which sleep is only sleep. */
    public long nextNightmare;

    private HauntState(boolean enabled, boolean awake, int wake, long quietUntil, long nextCatch, int signs, int signIn, int baitIn,
            Optional<BlockPos> bait, List<BlockPos> marks, long rolledNight, long huntAt, long nextNightmare) {
        this.enabled = enabled;
        this.awake = awake;
        this.wake = wake;
        this.quietUntil = quietUntil;
        this.nextCatch = nextCatch;
        this.signs = signs;
        this.signIn = signIn;
        this.baitIn = baitIn;
        this.bait = bait.orElse(null);
        this.marks = new ArrayList<>(marks);
        this.rolledNight = rolledNight;
        this.huntAt = huntAt;
        this.nextNightmare = nextNightmare;
    }

    /** Loads this class while the game starts. Any later, and a world opens before TYPE exists and what it saved is thrown away. */
    static void register() {}

    public static HauntState get(MinecraftServer server) {
        HauntState state = server.overworld().getAttached(TYPE);
        if (state == null) {
            state = new HauntState(false, false, 0, 0, 0, 0, 0, Bait.FIRST, Optional.empty(), List.of(), -1, -1, 0);
            state.save(server);
        }
        return state;
    }

    public void save(MinecraftServer server) {
        server.overworld().setAttached(TYPE, this);
    }

    /** How bad things are: 0 to 4. */
    public int level() {
        return Math.min(4, wake / (MOST / 5));
    }
}
