package net.benhocker.tallman.shapeshift;

import net.benhocker.tallman.ModContent;
import net.benhocker.tallman.Tallman;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/**
 * Wearing Tallman's top hat lets you borrow one of his shapes: a sheep, cow or wolf for 60 seconds,
 * then 3 minutes before the hat will do it again. Monsters ignore you. You shake, and you sound
 * wrong. Tallman always sees through it.
 */
public final class Shapeshift {
	private static final SoundEvent COW_AMBIENT = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.cow.ambient"));
	private static final SoundEvent WOLF_AMBIENT = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.wolf.ambient"));

	public static final int DURATION = 60 * 20;
	public static final int COOLDOWN = 3 * 60 * 20;

	public static final AttachmentType<ShapeshiftState> STATE = AttachmentRegistry.create(Tallman.id("shapeshift"),
		b -> b.persistent(ShapeshiftState.CODEC).syncWith(ShapeshiftState.STREAM_CODEC, AttachmentSyncPredicate.all()));

	private Shapeshift() {
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(ShapeshiftRequest.TYPE, ShapeshiftRequest.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ShapeshiftRequest.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> toggle(player));
		});
		ServerTickEvents.END_LEVEL_TICK.register(Shapeshift::tick);
	}

	public static boolean wearsTopHat(Player player) {
		return player.getItemBySlot(EquipmentSlot.HEAD).is(ModContent.TOP_HAT);
	}

	public static ShapeshiftState state(Player player) {
		ShapeshiftState state = player.getAttached(STATE);
		return state == null ? ShapeshiftState.NONE : state;
	}

	public static void toggle(ServerPlayer player) {
		ServerLevel level = player.level();
		long now = level.getGameTime();
		ShapeshiftState state = state(player);
		if (state.active()) {
			end(player, state);
			return;
		}
		if (!wearsTopHat(player)) {
			player.sendSystemMessage(Component.literal("Nothing happens. You'd need his hat.").withStyle(ChatFormatting.DARK_GRAY), true);
			return;
		}
		if (now < state.cooldownUntil()) {
			long seconds = (state.cooldownUntil() - now + 19) / 20;
			player.sendSystemMessage(Component.literal("The hat isn't ready. (" + seconds + " s)").withStyle(ChatFormatting.DARK_GRAY), true);
			return;
		}
		int form = 1 + level.getRandom().nextInt(3);
		player.setAttached(STATE, new ShapeshiftState(form, now + DURATION, now + DURATION + COOLDOWN));
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 0.4F);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), sound(form), SoundSource.PLAYERS, 1.0F, 0.45F);
	}

	private static void end(ServerPlayer player, ShapeshiftState state) {
		long now = player.level().getGameTime();
		// ending early still starts the full cooldown from now
		player.setAttached(STATE, new ShapeshiftState(0, 0L, Math.min(state.cooldownUntil(), now + COOLDOWN)));
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, 0.6F);
	}

	private static void tick(ServerLevel level) {
		long now = level.getGameTime();
		for (ServerPlayer player : level.players()) {
			ShapeshiftState state = state(player);
			if (!state.active()) {
				continue;
			}
			if (now >= state.until() || !wearsTopHat(player) || !player.isAlive()) {
				end(player, state);
				continue;
			}
			// monsters don't see a person here
			for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(40.0),
					m -> m instanceof Enemy && m.getTarget() == player)) {
				mob.setTarget(null);
			}
			// you sound wrong
			if (level.getRandom().nextInt(140) == 0) {
				level.playSound(null, player.getX(), player.getY(), player.getZ(), sound(state.form()), SoundSource.PLAYERS, 1.0F,
					0.35F + level.getRandom().nextFloat() * 0.2F);
			}
		}
	}

	static SoundEvent sound(int form) {
		return switch (form) {
			case 2 -> COW_AMBIENT;
			case 3 -> WOLF_AMBIENT;
			default -> SoundEvents.SHEEP_AMBIENT;
		};
	}
}
