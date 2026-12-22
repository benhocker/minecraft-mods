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

/** What's remembered about Lull and every other village it has reached, saved with the overworld. Change a field, then {@link #save}. */
final class LullState {
    /**
     * A door with a black line on it.
     *
     * @param door  the lower half of the door
     * @param mark  where the line is
     * @param yours whether the player drew it
     * @param due   the overworld clock time from which somebody may be gone
     */
    record Door(BlockPos door, BlockPos mark, boolean yours, long due) {
        static final Codec<Door> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("door").forGetter(Door::door), BlockPos.CODEC.fieldOf("mark").forGetter(Door::mark),
                Codec.BOOL.fieldOf("yours").forGetter(Door::yours), Codec.LONG.fieldOf("due").forGetter(Door::due)).apply(i, Door::new));

        Door until(long due) {
            return new Door(door, mark, yours, due);
        }
    }

    /** A village it has found, and the clock time before which it won't draw on another door there. */
    record Reached(BlockPos at, long drawAt) {
        static final Codec<Reached> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("at").forGetter(Reached::at), Codec.LONG.fieldOf("draw_at").forGetter(Reached::drawAt)).apply(i, Reached::new));
    }

    private static final Codec<LullState> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.optionalFieldOf("site").forGetter(s -> Optional.ofNullable(s.site)),
            Codec.BOOL.optionalFieldOf("built", false).forGetter(s -> s.built),
            Codec.INT.listOf().optionalFieldOf("gone", List.of()).forGetter(s -> s.gone),
            Codec.BOOL.optionalFieldOf("met", false).forGetter(s -> s.met),
            Door.CODEC.listOf().optionalFieldOf("doors", List.of()).forGetter(s -> s.doors),
            Reached.CODEC.listOf().optionalFieldOf("reached", List.of()).forGetter(s -> s.reached)).apply(i, LullState::new));

    static final AttachmentType<LullState> TYPE = AttachmentRegistry.create(DontWakeIt.id("lull"), b -> b.persistent(CODEC));

    /** The ground block in the middle of Lull. Its height means nothing until it's built. */
    BlockPos site;
    boolean built;
    /** Houses with nobody left in them. */
    final List<Integer> gone;
    /** Whether the Reverend has handed over the chalk. */
    boolean met;
    final List<Door> doors;
    final List<Reached> reached;

    private LullState(Optional<BlockPos> site, boolean built, List<Integer> gone, boolean met, List<Door> doors, List<Reached> reached) {
        this.site = site.orElse(null);
        this.built = built;
        this.gone = new ArrayList<>(gone);
        this.met = met;
        this.doors = new ArrayList<>(doors);
        this.reached = new ArrayList<>(reached);
    }

    static void register() {}

    static LullState get(MinecraftServer server) {
        LullState state = server.overworld().getAttached(TYPE);
        if (state == null) {
            state = new LullState(Optional.empty(), false, List.of(), false, List.of(), List.of());
            state.save(server);
        }
        return state;
    }

    void save(MinecraftServer server) {
        server.overworld().setAttached(TYPE, this);
    }
}
