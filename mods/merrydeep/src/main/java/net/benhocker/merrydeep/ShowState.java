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
 * Everything Merrydeep remembers about a world: the switch, whether the town is built, and how far
 * the pudding round has got. Saved with the Merrydeep dimension and synced to players in it.
 *
 * @param metNan    Nan has handed out the job
 * @param delivered puddings on doorsteps so far, 0 to 6
 * @param fuse      the round is finished: fuse handed over, sun slipped, an instrument missing
 */
public record ShowState(boolean enabled, boolean built, boolean metNan, int delivered, boolean fuse) {
    public static final ShowState NEW = new ShowState(false, false, false, 0, false);
    private static final Codec<ShowState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("enabled").forGetter(ShowState::enabled),
            Codec.BOOL.fieldOf("built").forGetter(ShowState::built),
            Codec.BOOL.fieldOf("met_nan").forGetter(ShowState::metNan),
            Codec.INT.fieldOf("delivered").forGetter(ShowState::delivered),
            Codec.BOOL.fieldOf("fuse").forGetter(ShowState::fuse)).apply(i, ShowState::new));
    public static final AttachmentType<ShowState> TYPE = AttachmentRegistry.create(Merrydeep.id("show"),
            b -> b.persistent(CODEC).syncWith(ByteBufCodecs.fromCodecWithRegistries(CODEC), AttachmentSyncPredicate.all()));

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
        return new ShowState(on, built, metNan, delivered, fuse);
    }

    public ShowState withBuilt() {
        return new ShowState(enabled, true, metNan, delivered, fuse);
    }

    public ShowState withDelivered(int count) {
        return new ShowState(enabled, built, true, count, fuse);
    }

    public ShowState withFuse() {
        return new ShowState(enabled, built, metNan, delivered, true);
    }
}
