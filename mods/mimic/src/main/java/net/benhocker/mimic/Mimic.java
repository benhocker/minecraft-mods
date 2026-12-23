package net.benhocker.mimic;

import net.benhocker.mimic.entity.DoubleEntity;
import net.benhocker.mimic.entity.DoubleSpawner;
import net.benhocker.mimic.haunt.Haunt;
import net.benhocker.mimic.haunt.MineLink;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Mimic implements ModInitializer {
	public static final String MOD_ID = "mimic";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final ResourceKey<EntityType<?>> DOUBLE_KEY = ResourceKey.create(Registries.ENTITY_TYPE, id("double"));

	/** The mimic once it shows itself: it wears your skin. Player-sized. */
	public static final EntityType<DoubleEntity> DOUBLE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		DOUBLE_KEY,
		EntityType.Builder.of(DoubleEntity::new, MobCategory.MONSTER)
			.sized(0.6F, 1.8F)
			.eyeHeight(1.62F)
			.clientTrackingRange(10)
			.build(DOUBLE_KEY)
	);

	@Override
	public void onInitialize() {
		ModContent.init();
		MineLink.init();
		FabricDefaultAttributeRegistry.register(DOUBLE, DoubleEntity.createAttributes());
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (MimicSwitch.enabled()) {
				Haunt.tick(server);
				DoubleSpawner.tick(server);
			}
		});
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> Haunt.onChat(sender));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (player instanceof ServerPlayer serverPlayer) {
				Haunt.onUseBlock(serverPlayer, hit.getBlockPos());
			}
			return InteractionResult.PASS;
		});
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer serverPlayer) {
				Haunt.onBreak(serverPlayer, pos);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> Haunt.clear());
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> MimicCommand.register(dispatcher));
		LOGGER.info("The mimic is listening.");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
