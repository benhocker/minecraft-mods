package net.benhocker.tallman.mansion;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;

/**
 * Saved with the overworld. {@code center} is the middle of the grounds; its y is the ground
 * floor once {@code placed}.
 */
public record MansionState(BlockPos center, boolean placed, boolean home, long nextToggle) {
	public static final Codec<MansionState> CODEC = RecordCodecBuilder.create(i -> i.group(
		BlockPos.CODEC.fieldOf("center").forGetter(MansionState::center),
		Codec.BOOL.fieldOf("placed").forGetter(MansionState::placed),
		Codec.BOOL.fieldOf("home").forGetter(MansionState::home),
		Codec.LONG.fieldOf("next_toggle").forGetter(MansionState::nextToggle)
	).apply(i, MansionState::new));

	/** World position of the template's corner. */
	public BlockPos origin() {
		return new BlockPos(
			center.getX() - MansionLayout.SIZE_X / 2,
			center.getY() - MansionLayout.GROUND,
			center.getZ() - MansionLayout.SIZE_Z / 2);
	}

	public BlockPos toWorld(BlockPos templatePos) {
		return origin().offset(templatePos);
	}

	public MansionState withHome(boolean home, long nextToggle) {
		return new MansionState(center, placed, home, nextToggle);
	}
}
