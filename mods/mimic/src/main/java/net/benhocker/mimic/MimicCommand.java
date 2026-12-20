package net.benhocker.mimic;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.benhocker.mimic.entity.DoubleEntity;
import net.benhocker.mimic.entity.DoubleSpawner;
import net.benhocker.mimic.haunt.Fakes;
import net.benhocker.mimic.haunt.Haunt;
import net.benhocker.mimic.item.NamePageItem;
import net.benhocker.mimic.item.ShrineMapItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /mimic enable|disable|status} work without cheats in your own world. The rest are
 * testing helpers and need cheats:
 * <ul>
 *   <li>{@code /mimic info} - phase, clock, name, visits</li>
 *   <li>{@code /mimic phase 1|2} - jump to a phase (2 brings the double soon)</li>
 *   <li>{@code /mimic fake steps|mining|door|chest|chat|build} - fake something near you now</li>
 *   <li>{@code /mimic double [watch|sabotage|hunt]} - bring the double now</li>
 *   <li>{@code /mimic stage auto|watch|sabotage|hunt} - fix what the double does on every visit</li>
 *   <li>{@code /mimic name} - say the world's mimic name</li>
 *   <li>{@code /mimic pages} - the four name pages</li>
 *   <li>{@code /mimic shrine [tp]} - where the nearest mirror shrine is; tp takes you to its porch</li>
 *   <li>{@code /mimic reset} - a brand-new mimic with a new name, back to phase 1</li>
 * </ul>
 */
public final class MimicCommand {
	private MimicCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> fake = cheat("fake");
		for (Fakes.Type type : Fakes.Type.values()) {
			String name = type.name().toLowerCase(java.util.Locale.ROOT);
			fake.then(Commands.literal(name).executes(c -> fake(c, type)));
		}
		LiteralArgumentBuilder<CommandSourceStack> spawn = cheat("double").executes(c -> spawn(c, -1));
		LiteralArgumentBuilder<CommandSourceStack> stage = cheat("stage")
			.then(Commands.literal("auto").executes(c -> stage(c, MimicState.STAGE_AUTO)));
		for (int mode = 0; mode < DoubleEntity.MODE_NAMES.length; mode++) {
			int m = mode;
			spawn.then(Commands.literal(DoubleEntity.MODE_NAMES[mode]).executes(c -> spawn(c, m)));
			stage.then(Commands.literal(DoubleEntity.MODE_NAMES[mode]).executes(c -> stage(c, m)));
		}
		dispatcher.register(
			Commands.literal("mimic")
				.then(Commands.literal("enable").executes(c -> setEnabled(c, true)))
				.then(Commands.literal("disable").executes(c -> setEnabled(c, false)))
				.then(Commands.literal("status").executes(MimicCommand::status))
				.then(cheat("info").executes(MimicCommand::info))
				.then(cheat("phase")
					.then(Commands.literal("1").executes(c -> phase(c, MimicState.PHASE_UNSEEN)))
					.then(Commands.literal("2").executes(c -> phase(c, MimicState.PHASE_DOUBLE))))
				.then(fake)
				.then(spawn)
				.then(stage)
				.then(cheat("clear").executes(MimicCommand::clear))
				.then(cheat("name").executes(MimicCommand::name))
				.then(cheat("pages").executes(MimicCommand::pages))
				.then(cheat("shrine")
					.executes(c -> shrine(c, false))
					.then(Commands.literal("tp").executes(c -> shrine(c, true))))
				.then(cheat("reset").executes(MimicCommand::reset))
		);
	}

	static LiteralArgumentBuilder<CommandSourceStack> cheat(String name) {
		return Commands.literal(name).requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
	}

	/** Checked when run (requires() only takes vanilla permission checks): the owner of a single-player world, or an op. */
	private static boolean canSwitch(CommandSourceStack source) {
		if (Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS).test(source)) {
			return true;
		}
		ServerPlayer player = source.getPlayer();
		return player != null && source.getServer().isSingleplayerOwner(player.nameAndId());
	}

	private static int setEnabled(CommandContext<CommandSourceStack> c, boolean on) {
		if (!canSwitch(c.getSource())) {
			c.getSource().sendFailure(Component.literal("Only the world's owner or an op can switch the mimic on or off."));
			return 0;
		}
		MimicSwitch.set(c.getSource().getServer(), on);
		c.getSource().sendSuccess(() -> Component.literal(on
			? "The mimic is on. Listen carefully."
			: "The mimic is off: no fakes, no double, until you turn it back on."), true);
		return 1;
	}

	private static int status(CommandContext<CommandSourceStack> c) {
		c.getSource().sendSuccess(() -> Component.literal("The mimic is " + (MimicSwitch.enabled() ? "on." : "off.")
			+ " Switch with /mimic enable or /mimic disable, or the button in the pause menu."), false);
		return 1;
	}

	private static int info(CommandContext<CommandSourceStack> c) {
		MinecraftServer server = c.getSource().getServer();
		MimicState s = MimicWorld.get(server);
		long now = server.overworld().getGameTime();
		String text;
		if (s.banished) {
			text = "The mimic " + s.fullName() + " is banished from this world.";
		} else if (s.phase == MimicState.PHASE_UNSEEN) {
			text = String.format("Phase 1 (unseen). The double comes out in %.2f in-game days. Fooled %d times. Next fake in %ds.",
				(s.phaseAt - now) / 24000.0, s.fooled, Math.max(0, (s.nextFake - now) / 20));
		} else {
			long wait = Math.max(0, (s.nextDouble - now) / 20);
			text = String.format("Phase 2 (the double). Visits so far: %d, stage %s. Next visit possible in %ds. Fooled %d times. Holding %d stolen stacks.",
				s.encounters, s.stage == MimicState.STAGE_AUTO ? "auto" : DoubleEntity.MODE_NAMES[s.stage], wait, s.fooled, s.stolen.size());
		}
		c.getSource().sendSuccess(() -> Component.literal(text), false);
		return 1;
	}

	private static int phase(CommandContext<CommandSourceStack> c, int phase) {
		MinecraftServer server = c.getSource().getServer();
		MimicState s = MimicWorld.get(server);
		long now = server.overworld().getGameTime();
		s.banished = false;
		if (phase == MimicState.PHASE_DOUBLE) {
			Haunt.comeOut(server, s, now);
			s.nextDouble = now + 100;
		} else {
			s.phase = MimicState.PHASE_UNSEEN;
			s.phaseAt = now + MimicWorld.CLOCK;
			s.nextFake = now + 200;
		}
		MimicWorld.save(server, s);
		c.getSource().sendSuccess(() -> Component.literal(phase == MimicState.PHASE_DOUBLE
			? "Phase 2: the double will come within a few minutes (or use /mimic double)."
			: "Phase 1: unseen. The clock is back to 3 days."), false);
		return 1;
	}

	private static int fake(CommandContext<CommandSourceStack> c, Fakes.Type type) throws CommandSyntaxException {
		ServerPlayer player = c.getSource().getPlayerOrException();
		boolean exact = Fakes.run(player, type);
		c.getSource().sendSuccess(() -> Component.literal("Faked " + type.name().toLowerCase(java.util.Locale.ROOT)
			+ (exact ? "." : " (couldn't here, so footsteps instead).")), false);
		return 1;
	}

	private static int spawn(CommandContext<CommandSourceStack> c, int mode) throws CommandSyntaxException {
		ServerPlayer player = c.getSource().getPlayerOrException();
		MimicState s = MimicWorld.get(c.getSource().getServer());
		int m = mode >= 0 ? mode : DoubleSpawner.pickMode(s, player.level(), player);
		DoubleEntity copy = DoubleSpawner.spawnFor(player, m);
		if (copy == null) {
			c.getSource().sendFailure(Component.literal("No room for the double around here."));
			return 0;
		}
		c.getSource().sendSuccess(() -> Component.literal("Your double is here (" + DoubleEntity.MODE_NAMES[m] + "), "
			+ Math.round(copy.distanceTo(player)) + " blocks away."), false);
		return 1;
	}

	private static int stage(CommandContext<CommandSourceStack> c, int stage) {
		MinecraftServer server = c.getSource().getServer();
		MimicState s = MimicWorld.get(server);
		s.stage = stage;
		MimicWorld.save(server, s);
		c.getSource().sendSuccess(() -> Component.literal(stage == MimicState.STAGE_AUTO
			? "The double chooses for itself again (watch, then sabotage, then hunt)."
			: "Every visit, the double will " + DoubleEntity.MODE_NAMES[stage] + "."), false);
		return 1;
	}

	private static int clear(CommandContext<CommandSourceStack> c) {
		int removed = 0;
		for (ServerLevel level : c.getSource().getServer().getAllLevels()) {
			for (DoubleEntity d : level.getEntities(Mimic.DOUBLE, e -> true)) {
				d.vanish(false);
				removed++;
			}
		}
		int n = removed;
		c.getSource().sendSuccess(() -> Component.literal("Sent away " + n + " double" + (n == 1 ? "." : "s.")), false);
		return removed;
	}

	private static int name(CommandContext<CommandSourceStack> c) {
		MimicState s = MimicWorld.get(c.getSource().getServer());
		c.getSource().sendSuccess(() -> Component.literal("This world's mimic is called " + s.fullName()
			+ " (" + String.join(" + ", s.name) + "). Write it on a sign near the double."), false);
		return 1;
	}

	private static int pages(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer player = c.getSource().getPlayerOrException();
		for (int page = 1; page <= MimicName.PARTS; page++) {
			ItemStack stack = NamePageItem.page(page);
			player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
		}
		c.getSource().sendSuccess(() -> Component.literal("Four name pages. Right-click each to read it."), false);
		return 1;
	}

	/** The nearest mirror shrine: its porch on the surface, worked out from the structure's bounding box. */
	private static int shrine(CommandContext<CommandSourceStack> c, boolean tp) throws CommandSyntaxException {
		ServerPlayer player = c.getSource().getPlayerOrException();
		ServerLevel overworld = c.getSource().getServer().overworld();
		BlockPos from = player.level() == overworld ? player.blockPosition() : BlockPos.ZERO;
		BlockPos found = overworld.findNearestMapStructure(ShrineMapItem.SHRINES, from, 100, false);
		if (found == null) {
			c.getSource().sendFailure(Component.literal("No mirror shrine within 1600 blocks."));
			return 0;
		}
		BlockPos porch = found;
		BoundingBox box = shrineBox(overworld, found);
		if (box != null) {
			// stand above the shrine's centre; the porch is a few steps away
			porch = new BlockPos((box.minX() + box.maxX()) / 2, box.minY() + 16, (box.minZ() + box.maxZ()) / 2);
		}
		BlockPos at = porch;
		if (tp) {
			overworld.getChunk(at.getX() >> 4, at.getZ() >> 4); // load it fully, or the heightmap is empty
			player.teleportTo(overworld, at.getX() + 0.5, overworld.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()), at.getZ() + 0.5, java.util.Set.of(), player.getYRot(), 0.0F, true);
		}
		int dist = (int) Math.sqrt(from.distSqr(new BlockPos(at.getX(), from.getY(), at.getZ())));
		c.getSource().sendSuccess(() -> Component.literal("Nearest mirror shrine: x " + at.getX() + ", z " + at.getZ()
			+ " (" + dist + " blocks)." + (tp ? "" : " /mimic shrine tp takes you there.")), false);
		return 1;
	}

	/** The bounding box of the mirror shrine that findNearestMapStructure reported at {@code found}, or null. */
	public static BoundingBox shrineBox(ServerLevel overworld, BlockPos found) {
		Structure structure = overworld.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(Mimic.id("mirror_shrine"));
		if (structure == null) {
			return null;
		}
		StructureStart start = overworld.getChunk(found.getX() >> 4, found.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(structure);
		return start == null || start.getPieces().isEmpty() ? null : start.getBoundingBox();
	}

	private static int reset(CommandContext<CommandSourceStack> c) {
		clear(c);
		Haunt.clear();
		MimicState s = MimicWorld.reset(c.getSource().getServer());
		c.getSource().sendSuccess(() -> Component.literal("A new mimic, " + s.fullName() + ", in phase 1."), false);
		return 1;
	}
}
