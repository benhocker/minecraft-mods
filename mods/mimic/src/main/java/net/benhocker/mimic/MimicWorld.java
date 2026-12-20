package net.benhocker.mimic;

import java.util.Random;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Where the world's {@link MimicState} lives: an attachment on the overworld. */
public final class MimicWorld {
	public static final AttachmentType<MimicState> STATE = AttachmentRegistry.create(
		Mimic.id("state"), b -> b.persistent(MimicState.CODEC));

	/** About three in-game days before the double comes out, give or take half a day. */
	public static final long CLOCK = 3 * 24000L;
	public static final long CLOCK_SPREAD = 12000L;
	/** Falling for a fake takes this much off the clock (a fifth of a day). */
	public static final long FOOLED_COST = 4800L;

	private MimicWorld() {
	}

	/** The world's mimic, made the first time it's asked for. */
	public static MimicState get(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		MimicState state = overworld.getAttached(STATE);
		if (state == null) {
			state = fresh(overworld);
			overworld.setAttached(STATE, state);
		}
		return state;
	}

	public static MimicState get(ServerLevel anyLevel) {
		return get(anyLevel.getServer());
	}

	public static MimicState fresh(ServerLevel overworld) {
		Random random = new Random(overworld.getSeed() ^ System.nanoTime());
		long clock = CLOCK + (long) ((random.nextDouble() * 2.0 - 1.0) * CLOCK_SPREAD);
		return MimicState.fresh(MimicName.generate(random), overworld.getGameTime(), clock);
	}

	/** Write changes to disk. */
	public static void save(MinecraftServer server, MimicState state) {
		server.overworld().setAttached(STATE, state);
	}

	/** Forget everything and start a new mimic, with a new name. */
	public static MimicState reset(MinecraftServer server) {
		MimicState state = fresh(server.overworld());
		save(server, state);
		return state;
	}
}
