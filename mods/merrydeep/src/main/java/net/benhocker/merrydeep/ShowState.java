package net.benhocker.merrydeep;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Everything Merrydeep remembers about a world: the switch, the town, and the errands. Saved with the
 * Merrydeep dimension and synced to players in it.
 *
 * @param built  which town is standing: 0 for none, 1 for the one with only Nan in it, 2 for all four neighbors
 * @param decay  how many fuses' worth of falling apart has been done to it
 * @param finale which cue the last episode has got to: see Finale
 * @param mail   the lost letters, and what came of them
 */
public record ShowState(boolean enabled, int built, int decay, Progress progress, int finale, int mail) {
    public static final int CURRENT_TOWN = 2;
    public static final ShowState NEW = new ShowState(false, 0, 0, Progress.NONE, 0, 0);
    /** In mail: a bit for each lost letter found, then one for each posted, then whether Wick's door has been used. */
    static final int ALL_FOUND = (1 << Wick.LETTERS) - 1, SAVED = 1 << 2 * Wick.LETTERS;
    private static final Codec<ShowState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("enabled").forGetter(ShowState::enabled),
            Codec.BOOL.fieldOf("built").forGetter(s -> s.built > 0),
            Codec.INT.optionalFieldOf("town", 1).forGetter(ShowState::built),
            Codec.INT.optionalFieldOf("decay", -1).forGetter(ShowState::decay),
            Progress.CODEC.forGetter(ShowState::progress),
            Codec.INT.optionalFieldOf("finale", 0).forGetter(ShowState::finale),
            Codec.INT.optionalFieldOf("mail", 0).forGetter(ShowState::mail)).apply(i, (enabled, built, town, decay, progress, finale, mail) ->
                    // Older worlds: the only thing that could have happened to the town was the sun slipping.
                    new ShowState(enabled, built ? town : 0, decay >= 0 ? decay : progress.fuses(), progress, finale, mail)));
    public static final AttachmentType<ShowState> TYPE = AttachmentRegistry.create(Merrydeep.id("show"),
            b -> b.persistent(CODEC).syncWith(ByteBufCodecs.fromCodecWithRegistries(CODEC), AttachmentSyncPredicate.all()));

    /** Loads this class while the game starts. Left until it's first needed, a world opens before TYPE exists, and what it saved is thrown away. */
    static void register() {}

    public static ServerLevel level(MinecraftServer server) {
        return server.getLevel(Merrydeep.LEVEL);
    }

    public static ShowState get(MinecraftServer server) {
        ServerLevel level = level(server);
        return level == null ? NEW : level.getAttachedOrElse(TYPE, NEW);
    }

    public void save(MinecraftServer server) {
        level(server).setAttached(TYPE, this);
    }

    public ShowState withEnabled(boolean on) {
        return new ShowState(on, built, decay, progress, finale, mail);
    }

    public ShowState withBuilt(int town) {
        return new ShowState(enabled, town, decay, progress, finale, mail);
    }

    public ShowState withDecay(int stage) {
        return new ShowState(enabled, built, stage, progress, finale, mail);
    }

    public ShowState with(Progress p) {
        return new ShowState(enabled, built, decay, p, finale, mail);
    }

    public ShowState withFinale(int cue) {
        return new ShowState(enabled, built, decay, progress, cue, mail);
    }

    public ShowState withMail(int letters) {
        return new ShowState(enabled, built, decay, progress, finale, letters);
    }

    boolean found(int letter) {
        return (mail >> letter & 1) != 0;
    }

    /** Every letter has been posted, so Wick is about. */
    public boolean wick() {
        return (mail >> Wick.LETTERS & ALL_FOUND) == ALL_FOUND;
    }

    /** Wick has already held the door once in this showing. */
    boolean saved() {
        return (mail & SAVED) != 0;
    }

    /** Off the air for good, and none the worse for it. */
    public boolean calm() {
        return finale == Finale.OFF_THE_AIR;
    }
}
