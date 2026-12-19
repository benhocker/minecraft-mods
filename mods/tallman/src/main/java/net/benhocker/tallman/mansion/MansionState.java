package net.benhocker.tallman.mansion;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * Saved with the overworld. {@code center} is the middle of the grounds; its y is the ground
 * floor once {@code placed}. {@code locked} holds the doorway blocks that are slammed shut right
 * now, so they can be opened again even after a reload.
 */
public record MansionState(BlockPos center, boolean placed, boolean home, long nextToggle, List<BlockPos> locked, long nextRefill) {
	public static final Codec<MansionState> CODEC = RecordCodecBuilder.create(i -> i.group(
		BlockPos.CODEC.fieldOf("center").forGetter(MansionState::center),
		Codec.BOOL.fieldOf("placed").forGetter(MansionState::placed),
		Codec.BOOL.fieldOf("home").forGetter(MansionState::home),
		Codec.LONG.fieldOf("next_toggle").forGetter(MansionState::nextToggle),
		BlockPos.CODEC.listOf().optionalFieldOf("locked", List.of()).forGetter(MansionState::locked),
		Codec.LONG.optionalFieldOf("next_refill", 0L).forGetter(MansionState::nextRefill)
	).apply(i, MansionState::new));

	public MansionState(BlockPos center, boolean placed, boolean home, long nextToggle) {
		this(center, placed, home, nextToggle, List.of(), 0L);
	}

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
		return new MansionState(center, placed, home, nextToggle, locked, nextRefill);
	}

	public MansionState withLocked(List<BlockPos> locked) {
		return new MansionState(center, placed, home, nextToggle, List.copyOf(locked), nextRefill);
	}

	public MansionState withNextRefill(long nextRefill) {
		return new MansionState(center, placed, home, nextToggle, locked, nextRefill);
	}
}
