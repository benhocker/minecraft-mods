package net.benhocker.tallman.shapeshift;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A player's borrowed shape: {@code form} is 0 (none), 1 sheep, 2 cow or 3 wolf, the same numbers
 * Tallman uses for his own disguises.
 */
public record ShapeshiftState(int form, long until, long cooldownUntil) {
	public static final ShapeshiftState NONE = new ShapeshiftState(0, 0L, 0L);

	public static final Codec<ShapeshiftState> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("form").forGetter(ShapeshiftState::form),
		Codec.LONG.fieldOf("until").forGetter(ShapeshiftState::until),
		Codec.LONG.fieldOf("cooldown_until").forGetter(ShapeshiftState::cooldownUntil)
	).apply(i, ShapeshiftState::new));

	public static final StreamCodec<ByteBuf, ShapeshiftState> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, ShapeshiftState::form,
		ByteBufCodecs.VAR_LONG, ShapeshiftState::until,
		ByteBufCodecs.VAR_LONG, ShapeshiftState::cooldownUntil,
		ShapeshiftState::new);

	public boolean active() {
		return form != 0;
	}
}
