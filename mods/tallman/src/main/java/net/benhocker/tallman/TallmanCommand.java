package net.benhocker.tallman;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.benhocker.tallman.chat.TallmanChat;
import net.benhocker.tallman.entity.TallmanEntity;
import net.benhocker.tallman.mansion.MansionLayout;
import net.benhocker.tallman.mansion.MansionManager;
import net.benhocker.tallman.mansion.MansionState;
import net.benhocker.tallman.mansion.TrophyLocator;
import net.minecraft.world.item.Item;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

/**
 * {@code /tallman enable}, {@code /tallman disable} and {@code /tallman status} switch him on and off
 * (no cheats needed in your own world). Testing helpers (cheats/op only):
 * <ul>
 *   <li>{@code /tallman spawn} - a normal Tallman 12 blocks in front of you</li>
 *   <li>{@code /tallman pose [sheep|cow|wolf]} - a frozen Tallman 5 blocks away that won't fade, to look at</li>
 *   <li>{@code /tallman clear} - remove every Tallman</li>
 *   <li>{@code /tallman forget} - wipe what he has learned about you</li>
 *   <li>{@code /tallman whisper} - make him whisper something above your hotbar now</li>
 * </ul>
 */
public final class TallmanCommand {
	private TallmanCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(
			Commands.literal("tallman")
				.then(Commands.literal("enable").executes(c -> setEnabled(c, true)))
				.then(Commands.literal("disable").executes(c -> setEnabled(c, false)))
				.then(Commands.literal("status").executes(TallmanCommand::status))
				.then(cheat("spawn").executes(c -> spawn(c, 12.0, false, TallmanEntity.DISGUISE_NONE)))
				.then(cheat("pose")
					.executes(c -> spawn(c, 5.0, true, TallmanEntity.DISGUISE_NONE))
					.then(Commands.literal("sheep").executes(c -> spawn(c, 4.0, true, TallmanEntity.DISGUISE_SHEEP)))
					.then(Commands.literal("cow").executes(c -> spawn(c, 4.0, true, TallmanEntity.DISGUISE_COW)))
					.then(Commands.literal("wolf").executes(c -> spawn(c, 4.0, true, TallmanEntity.DISGUISE_WOLF))))
				.then(cheat("clear").executes(TallmanCommand::clear))
				.then(cheat("forget").executes(TallmanCommand::forget))
				.then(cheat("whisper").executes(c -> {
					TallmanChat.whisper(c.getSource().getPlayerOrException());
					return 1;
				}))
				.then(cheat("mansion")
					.executes(TallmanCommand::mansionInfo)
					.then(Commands.literal("tp").executes(TallmanCommand::mansionTp)))
				// cheat and testing helper: where are his top hat and pocket watch right now?
				.then(cheat("locate")
					.then(Commands.literal("hat").executes(c -> locate(c, ModContent.TOP_HAT, "top hat")))
					.then(Commands.literal("watch").executes(c -> locate(c, ModContent.POCKET_WATCH, "pocket watch"))))
				.then(cheat("home")
					.then(Commands.literal("on").executes(c -> home(c, true)))
					.then(Commands.literal("off").executes(c -> home(c, false))))
		);
	}

	/** Cheat and testing subcommands need cheats (op). */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> cheat(String name) {
		return Commands.literal(name).requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
	}

	/** Checked when run (not with requires(), which must be a vanilla permission check). Turning him on and off works without cheats in your own single-player world, or for ops. */
	private static boolean canSwitch(CommandSourceStack source) {
		if (Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS).test(source)) {
			return true;
		}
		ServerPlayer player = source.getPlayer();
		return player != null && source.getServer().isSingleplayerOwner(player.nameAndId());
	}

	private static int setEnabled(CommandContext<CommandSourceStack> c, boolean on) {
		if (!canSwitch(c.getSource())) {
			c.getSource().sendFailure(Component.literal("Only the world's owner or an op can switch Tallman on or off."));
			return 0;
		}
		ModSwitch.set(c.getSource().getServer(), on);
		c.getSource().sendSuccess(() -> Component.literal(on
			? "Tallman is on. He'll find you."
			: "Tallman is off. He's gone, and won't spawn, talk or build until you turn him back on."), true);
		return 1;
	}

	private static int status(CommandContext<CommandSourceStack> c) {
		c.getSource().sendSuccess(() -> Component.literal("Tallman is " + (ModSwitch.enabled() ? "on." : "off.")
			+ " Switch with /tallman enable or /tallman disable, or the button in the pause menu."), false);
		return 1;
	}

	private static int spawn(CommandContext<CommandSourceStack> c, double distance, boolean frozen, int disguise) throws CommandSyntaxException {
		ServerPlayer player = c.getSource().getPlayerOrException();
		ServerLevel level = player.level();
		Vec3 look = player.getViewVector(1.0F);
		Vec3 flat = new Vec3(look.x, 0.0, look.z);
		flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : flat.normalize();
		Vec3 pos = player.position().add(flat.scale(distance));

		TallmanEntity tallman = Tallman.TALLMAN.create(level, EntitySpawnReason.COMMAND);
		if (tallman == null) {
			return 0;
		}
		float yaw = (float) (Mth.atan2(-flat.z, -flat.x) * Mth.RAD_TO_DEG) - 90.0F;
		tallman.snapTo(pos.x, player.getY(), pos.z, yaw, 0.0F);
		tallman.setYHeadRot(yaw);
		tallman.yBodyRot = yaw;
		if (frozen) {
			tallman.setNoAi(true);
			tallman.setPersistenceRequired();
		}
		tallman.forceDisguise(disguise);
		level.addFreshEntity(tallman);
		c.getSource().sendSuccess(() -> Component.literal(frozen
			? "Tallman is posing. He won't move or fade. /tallman clear to remove him."
			: "Tallman is here. Stare at him to make him leave."), false);
		return 1;
	}

	private static int clear(CommandContext<CommandSourceStack> c) {
		int removed = 0;
		for (ServerLevel level : c.getSource().getServer().getAllLevels()) {
			for (TallmanEntity tallman : level.getEntities(Tallman.TALLMAN, e -> true)) {
				tallman.discard();
				removed++;
			}
		}
		int count = removed;
		c.getSource().sendSuccess(() -> Component.literal("Removed " + count + " Tallman."), false);
		return removed;
	}

	/** Where the mansion is; in a world that has none yet, build one near you. */
	private static int mansionInfo(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerLevel overworld = c.getSource().getServer().overworld();
		MansionState state = MansionManager.state(overworld);
		if (state == null || !state.placed()) {
			ServerPlayer player = c.getSource().getPlayerOrException();
			if (player.level() != overworld) {
				c.getSource().sendFailure(Component.literal("The mansion can only stand in the Overworld."));
				return 0;
			}
			MansionState built = MansionManager.buildNear(overworld, player);
			if (built == null) {
				c.getSource().sendFailure(Component.literal("Couldn't build the mansion."));
				return 0;
			}
			BlockPos at = built.center();
			c.getSource().sendSuccess(() -> Component.literal("Tallman's mansion now stands at x " + at.getX() + ", z " + at.getZ()
				+ ", just ahead of you."), false);
			return 1;
		}
		BlockPos at = state.center();
		c.getSource().sendSuccess(() -> Component.literal("Tallman's mansion: x " + at.getX() + ", z " + at.getZ()
			+ (state.home() ? " (he's home)" : " (he's out)") + ". /tallman mansion tp takes you to the gate."), false);
		return 1;
	}

	private static int mansionTp(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer player = c.getSource().getPlayerOrException();
		ServerLevel overworld = c.getSource().getServer().overworld();
		MansionState state = MansionManager.state(overworld);
		if (state == null) {
			return 0;
		}
		if (!state.placed()) {
			state = MansionManager.build(overworld, state);
			if (state == null) {
				return 0;
			}
		}
		BlockPos gate = state.toWorld(MansionLayout.GATE);
		player.teleportTo(overworld, gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5, java.util.Set.of(), 0.0F, 0.0F, true);
		return 1;
	}

	private static int locate(CommandContext<CommandSourceStack> c, Item item, String name) {
		Component answer = TrophyLocator.locate(c.getSource().getServer().overworld(), item, name);
		c.getSource().sendSuccess(() -> answer, false);
		return 1;
	}

	private static int home(CommandContext<CommandSourceStack> c, boolean home) {
		boolean ok = MansionManager.forceHome(c.getSource().getServer().overworld(), home);
		c.getSource().sendSuccess(() -> Component.literal(ok ? (home ? "Tallman is going home." : "Tallman is going out.") : "No mansion yet."), false);
		return ok ? 1 : 0;
	}

	private static int forget(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer player = c.getSource().getPlayerOrException();
		player.setAttached(Tallman.TIMES_CAUGHT, 0);
		player.setAttached(Tallman.NEXT_VISIT, 0L);
		c.getSource().sendSuccess(() -> Component.literal("Tallman has forgotten everything he learned about you."), false);
		return 1;
	}
}
