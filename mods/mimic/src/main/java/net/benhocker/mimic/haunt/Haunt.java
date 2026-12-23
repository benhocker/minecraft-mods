package net.benhocker.mimic.haunt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.benhocker.mimic.Mimic;
import net.benhocker.mimic.MimicState;
import net.benhocker.mimic.MimicWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Phase 1, the unseen mimic: every minute or two it fakes something of yours near one player.
 * Each fake leaves a {@link Lure}; walking up to it, opening the door it opened or answering its
 * chat line counts as falling for it, and pulls the double's arrival closer.
 */
public final class Haunt {
	public enum Kind { SOUND, DOOR, BUILD, CHAT }

	/** Something the player might fall for: get within {@code radius} of {@code pos} before {@code expires}. */
	public record Lure(Kind kind, BlockPos pos, double radius, long expires) {
	}

	private record Task(long at, Runnable run) {
	}

	private static final Map<UUID, List<Lure>> LURES = new HashMap<>();
	private static final List<Task> TASKS = new ArrayList<>();

	private Haunt() {
	}

	public static void clear() {
		LURES.clear();
		TASKS.clear();
	}

	public static void tick(MinecraftServer server) {
		long now = server.overworld().getGameTime();
		runTasks(now);
		MimicState state = MimicWorld.get(server);
		if (state.banished) {
			LURES.clear();
			return;
		}
		if (now % 10 == 0) {
			checkLures(server, state, now);
		}
		if (now % 20 == 0) {
			Marks.tick(server, state);
		}
		if (state.phase == MimicState.PHASE_UNSEEN && now >= state.phaseAt) {
			comeOut(server, state, now);
		}
		if (now >= state.nextFake) {
			ServerPlayer target = pickPlayer(server);
			if (target != null) {
				Fakes.any(target, state);
			}
			RandomSource random = server.overworld().getRandom();
			state.nextFake = now + (state.phase == MimicState.PHASE_UNSEEN ? 1200 + random.nextInt(1800) : 2400 + random.nextInt(2400));
			MimicWorld.save(server, state);
		}
	}

	/** The clock ran out: the double is coming. Everyone hears a mirror crack, and "they" say so. */
	public static void comeOut(MinecraftServer server, MimicState state, long now) {
		state.phase = MimicState.PHASE_DOUBLE;
		state.nextDouble = now + 600 + server.overworld().getRandom().nextInt(1200);
		MimicWorld.save(server, state);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.connection.send(new ClientboundSoundPacket(SoundEvents.GLASS.breakSound().orElseThrow(),
				SoundSource.AMBIENT, player.getX(), player.getY() + 1.0, player.getZ(), 1.0F, 0.5F, player.getRandom().nextLong()));
			Fakes.chat(player, "i'm coming out now", false);
		}
		Mimic.LOGGER.info("The mimic has come out (phase 2).");
	}

	static @Nullable ServerPlayer pickPlayer(MinecraftServer server) {
		List<ServerPlayer> players = server.getPlayerList().getPlayers().stream()
			.filter(p -> !p.isSpectator() && p.isAlive() && !MineLink.busy(p))
			.toList();
		return players.isEmpty() ? null : players.get(server.overworld().getRandom().nextInt(players.size()));
	}

	// ---------------------------------------------------------------- scheduling

	/** Run {@code run} after {@code delay} ticks (used for footsteps one after another, a door shutting later...). */
	static void later(ServerPlayer player, int delay, Consumer<ServerPlayer> run) {
		long at = player.level().getServer().overworld().getGameTime() + delay;
		TASKS.add(new Task(at, () -> {
			if (!player.isRemoved() && player.isAlive()) {
				run.accept(player);
			}
		}));
	}

	private static void runTasks(long now) {
		if (TASKS.isEmpty()) {
			return;
		}
		List<Task> due = new ArrayList<>();
		for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
			Task task = it.next();
			if (task.at() <= now) {
				due.add(task);
				it.remove();
			}
		}
		due.forEach(t -> t.run().run());
	}

	// ---------------------------------------------------------------- lures

	static void addLure(ServerPlayer player, Kind kind, BlockPos pos, double radius, int lasts) {
		long now = player.level().getServer().overworld().getGameTime();
		LURES.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).add(new Lure(kind, pos.immutable(), radius, now + lasts));
	}

	public static List<Lure> lures(ServerPlayer player) {
		return List.copyOf(LURES.getOrDefault(player.getUUID(), List.of()));
	}

	private static void checkLures(MinecraftServer server, MimicState state, long now) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			List<Lure> lures = LURES.get(player.getUUID());
			if (lures == null) {
				continue;
			}
			for (Iterator<Lure> it = lures.iterator(); it.hasNext(); ) {
				Lure lure = it.next();
				if (now > lure.expires()) {
					it.remove();
				} else if (lure.kind() != Kind.CHAT
						&& player.position().distanceToSqr(Vec3.atCenterOf(lure.pos())) < lure.radius() * lure.radius()) {
					it.remove();
					fooled(player, state, lure);
				}
			}
		}
		// fake builds that are gone (broken, burnt, replaced) are forgotten
		state.fakeBuilds.removeIf(pos -> server.overworld().isLoaded(pos) && server.overworld().getBlockState(pos).isAir());
	}

	/** The player fell for it. Quietly, something breathes out. The double is a little closer now. */
	static void fooled(ServerPlayer player, MimicState state, Lure lure) {
		MinecraftServer server = player.level().getServer();
		state.fooled++;
		if (state.phase == MimicState.PHASE_UNSEEN) {
			long now = server.overworld().getGameTime();
			state.phaseAt = Math.max(now + 200, state.phaseAt - MimicWorld.FOOLED_COST);
		}
		MimicWorld.save(server, state);
		BlockPos at = lure.pos();
		player.connection.send(new ClientboundSoundPacket(SoundEvents.SOUL_ESCAPE, SoundSource.AMBIENT,
			at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, 0.6F, 0.6F, player.getRandom().nextLong()));
		Mimic.LOGGER.info("{} fell for a fake {} (fooled {} times).", player.getName().getString(), lure.kind(), state.fooled);
	}

	/** Answering a fake chat line counts as falling for it. */
	public static void onChat(ServerPlayer player) {
		removeLure(player, l -> l.kind() == Kind.CHAT);
	}

	/** Opening (or closing) the door the mimic opened. */
	public static void onUseBlock(ServerPlayer player, BlockPos pos) {
		BlockState state = player.level().getBlockState(pos);
		BlockPos lower = state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
		removeLure(player, l -> l.kind() == Kind.DOOR && l.pos().equals(lower));
	}

	/** Breaking one of its builds. */
	public static void onBreak(ServerPlayer player, BlockPos pos) {
		MimicState state = MimicWorld.get(player.level().getServer());
		if (state.fakeBuilds.remove(pos)) {
			MimicWorld.save(player.level().getServer(), state);
			removeLure(player, l -> l.kind() == Kind.BUILD && l.pos().closerThan(pos, 4.0));
		}
	}

	private static void removeLure(ServerPlayer player, java.util.function.Predicate<Lure> which) {
		List<Lure> lures = LURES.get(player.getUUID());
		if (lures == null) {
			return;
		}
		MimicState state = MimicWorld.get(player.level().getServer());
		for (Iterator<Lure> it = lures.iterator(); it.hasNext(); ) {
			Lure lure = it.next();
			if (which.test(lure)) {
				it.remove();
				if (!state.banished) {
					fooled(player, state, lure);
				}
				return;
			}
		}
	}
}
