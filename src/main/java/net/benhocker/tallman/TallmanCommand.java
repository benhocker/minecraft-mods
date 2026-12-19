package net.benhocker.tallman;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.benhocker.tallman.entity.TallmanEntity;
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
 * Testing helpers (cheats/op only):
 * <ul>
 *   <li>{@code /tallman spawn} - a normal Tallman 12 blocks in front of you</li>
 *   <li>{@code /tallman pose [sheep|cow|wolf]} - a frozen Tallman 5 blocks away that won't fade, to look at</li>
 *   <li>{@code /tallman clear} - remove every Tallman</li>
 *   <li>{@code /tallman forget} - wipe what he has learned about you</li>
 * </ul>
 */
public final class TallmanCommand {
	private TallmanCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(
			Commands.literal("tallman")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal("spawn").executes(c -> spawn(c, 12.0, false, TallmanEntity.DISGUISE_NONE)))
				.then(Commands.literal("pose")
					.executes(c -> spawn(c, 5.0, true, TallmanEntity.DISGUISE_NONE))
					.then(Commands.literal("sheep").executes(c -> spawn(c, 4.0, true, TallmanEntity.DISGUISE_SHEEP)))
					.then(Commands.literal("cow").executes(c -> spawn(c, 4.0, true, TallmanEntity.DISGUISE_COW)))
					.then(Commands.literal("wolf").executes(c -> spawn(c, 4.0, true, TallmanEntity.DISGUISE_WOLF))))
				.then(Commands.literal("clear").executes(TallmanCommand::clear))
				.then(Commands.literal("forget").executes(TallmanCommand::forget))
		);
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

	private static int forget(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer player = c.getSource().getPlayerOrException();
		player.setAttached(Tallman.TIMES_CAUGHT, 0);
		player.setAttached(Tallman.NEXT_VISIT, 0L);
		c.getSource().sendSuccess(() -> Component.literal("Tallman has forgotten everything he learned about you."), false);
		return 1;
	}
}
