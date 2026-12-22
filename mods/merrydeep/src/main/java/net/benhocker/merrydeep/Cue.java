package net.benhocker.merrydeep;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Tells one player's client to do something to the picture or sound, usually for a number of ticks. */
public record Cue(Kind kind, int ticks) implements CustomPacketPayload {
    public enum Kind {
        /** The band stops, and picks up where it would have been. */
        MUSIC_CUT,
        /** The colors slip out of register. */
        COLOR_SLIP,
        /** The sting for a big scare: here the number is its place in Scares.SCARES. */
        STING,
        /** The lights go out. */
        BLACKOUT,
        /** The lights go out again. Skipped by anyone who has turned flashing off. */
        BLACKOUT_AGAIN,
        /** Not a sound, not even your own footsteps. Said again and again for as long as it lasts. */
        HUSH,
        /** Stop all of it, sounds included. */
        CLEAR
    }

    public static final Type<Cue> TYPE = new Type<>(Merrydeep.id("cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Cue> CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(i -> Kind.values()[i], Kind::ordinal), Cue::kind, ByteBufCodecs.VAR_INT, Cue::ticks, Cue::new);

    @Override
    public Type<Cue> type() {
        return TYPE;
    }

    static void send(ServerPlayer player, Kind kind, int ticks) {
        if (ServerPlayNetworking.canSend(player, TYPE)) ServerPlayNetworking.send(player, new Cue(kind, ticks));
    }
}
