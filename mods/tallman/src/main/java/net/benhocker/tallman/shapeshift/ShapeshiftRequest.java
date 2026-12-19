package net.benhocker.tallman.shapeshift;

import net.benhocker.tallman.Tallman;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sent by the client when the shapeshift key is pressed. */
public record ShapeshiftRequest() implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<ShapeshiftRequest> TYPE = new CustomPacketPayload.Type<>(Tallman.id("shapeshift"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ShapeshiftRequest> CODEC = StreamCodec.unit(new ShapeshiftRequest());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
