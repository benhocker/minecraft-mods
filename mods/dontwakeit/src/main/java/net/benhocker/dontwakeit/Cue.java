package net.benhocker.dontwakeit;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Tells one player's game to do something to the picture or sound. */
public record Cue(Kind kind, int value) implements CustomPacketPayload {
    public enum Kind {
        /** Everything goes black, for this many ticks. */
        BLACKOUT,
        /** The noise for a jump scare: here the number is its place in Things.STINGS. */
        STING,
        /** Stop all of it, sounds included. */
        CLEAR
    }

    public static final Type<Cue> TYPE = new Type<>(DontWakeIt.id("cue"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Cue> CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(i -> Kind.values()[i], Kind::ordinal), Cue::kind, ByteBufCodecs.VAR_INT, Cue::value, Cue::new);

    @Override
    public Type<Cue> type() {
        return TYPE;
    }

    static void send(ServerPlayer player, Kind kind, int value) {
        if (ServerPlayNetworking.canSend(player, TYPE)) ServerPlayNetworking.send(player, new Cue(kind, value));
    }
}
