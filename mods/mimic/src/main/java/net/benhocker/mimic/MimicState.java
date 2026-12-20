package net.benhocker.mimic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/**
 * Everything the mimic remembers about one world, saved with the overworld (see {@link MimicWorld}).
 * Mutable: change a field, then call {@link MimicWorld#save} so it's written to disk.
 */
public final class MimicState {
	public static final int PHASE_UNSEEN = 1;
	public static final int PHASE_DOUBLE = 2;

	/** {@link #stage} when the double picks its own behaviour from how often it has come. */
	public static final int STAGE_AUTO = -1;

	public static final Codec<MimicState> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.listOf().fieldOf("name").forGetter(s -> s.name),
		Codec.INT.fieldOf("phase").forGetter(s -> s.phase),
		Codec.BOOL.optionalFieldOf("banished", false).forGetter(s -> s.banished),
		Codec.LONG.fieldOf("phase_at").forGetter(s -> s.phaseAt),
		Codec.LONG.optionalFieldOf("next_fake", 0L).forGetter(s -> s.nextFake),
		Codec.LONG.optionalFieldOf("next_double", 0L).forGetter(s -> s.nextDouble),
		Codec.INT.optionalFieldOf("encounters", 0).forGetter(s -> s.encounters),
		Codec.INT.optionalFieldOf("fooled", 0).forGetter(s -> s.fooled),
		Codec.INT.optionalFieldOf("stage", STAGE_AUTO).forGetter(s -> s.stage),
		BlockPos.CODEC.listOf().optionalFieldOf("fake_builds", List.of()).forGetter(s -> s.fakeBuilds),
		ItemStack.CODEC.listOf().optionalFieldOf("stolen", List.of()).forGetter(s -> s.stolen)
	).apply(i, MimicState::new));

	/** The mimic's true name, in four parts: one per name page. */
	public final List<String> name;
	public int phase;
	public boolean banished;
	/** Game time when the unseen phase ends and the double comes out. Falling for fakes pulls it closer. */
	public long phaseAt;
	/** Game time of the next fake sound, chat line or build. */
	public long nextFake;
	/** Game time before which the double won't show up again. */
	public long nextDouble;
	/** How many times the double has come; it gets bolder each time. */
	public int encounters;
	/** How many times a player fell for a fake. */
	public int fooled;
	/** Forced behaviour for the double (a {@code DoubleEntity.MODE_*}), or {@link #STAGE_AUTO}. */
	public int stage;
	/** Blocks the mimic placed. The mimic chestplate shows them. */
	public final List<BlockPos> fakeBuilds;
	/** What the double took from chests. Banishing it gives everything back. */
	public final List<ItemStack> stolen;

	MimicState(List<String> name, int phase, boolean banished, long phaseAt, long nextFake, long nextDouble,
			int encounters, int fooled, int stage, List<BlockPos> fakeBuilds, List<ItemStack> stolen) {
		this.name = List.copyOf(name);
		this.phase = phase;
		this.banished = banished;
		this.phaseAt = phaseAt;
		this.nextFake = nextFake;
		this.nextDouble = nextDouble;
		this.encounters = encounters;
		this.fooled = fooled;
		this.stage = stage;
		this.fakeBuilds = new ArrayList<>(fakeBuilds);
		this.stolen = new ArrayList<>(stolen.stream().map(ItemStack::copy).toList());
	}

	/** A fresh mimic for a world: a new name, phase 1, and a clock of about three days. */
	public static MimicState fresh(List<String> name, long now, long clock) {
		return new MimicState(name, PHASE_UNSEEN, false, now + clock, now + 2400, 0L, 0, 0, STAGE_AUTO, List.of(), List.of());
	}

	/** The name as it is written: "Velkamorith". */
	public String fullName() {
		return MimicName.join(this.name);
	}
}
