package net.benhocker.merrydeep;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The client says whether a menu or title card is up, which only it knows. Nothing scary happens then. */
public record Busy(boolean busy) implements CustomPacketPayload {
    public static final Type<Busy> TYPE = new Type<>(Merrydeep.id("busy"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Busy> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, Busy::busy, Busy::new);

    @Override
    public Type<Busy> type() {
        return TYPE;
    }
}
