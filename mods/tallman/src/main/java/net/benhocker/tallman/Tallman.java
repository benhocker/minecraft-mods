package net.benhocker.tallman;

import com.mojang.serialization.Codec;
import net.benhocker.tallman.chat.TallmanChat;
import net.benhocker.tallman.entity.TallmanEntity;
import net.benhocker.tallman.entity.TallmanSpawner;
import net.benhocker.tallman.item.PocketWatchTicker;
import net.benhocker.tallman.mansion.MansionManager;
import net.benhocker.tallman.shapeshift.Shapeshift;
import net.benhocker.tallman.world.HauntedPlaceCleanup;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Tallman implements ModInitializer {
	public static final String MOD_ID = "tallman";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final ResourceKey<EntityType<?>> TALLMAN_KEY = ResourceKey.create(Registries.ENTITY_TYPE, id("tallman"));

	public static final EntityType<TallmanEntity> TALLMAN = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		TALLMAN_KEY,
		EntityType.Builder.of(TallmanEntity::new, MobCategory.MONSTER)
			.sized(TallmanEntity.TALL_WIDTH, TallmanEntity.TALL_HEIGHT)
			.eyeHeight(TallmanEntity.TALL_HEIGHT * 0.87F)
			.clientTrackingRange(12)
			.notInPeaceful()
			.build(TALLMAN_KEY)
	);

	/**
	 * How many times this player has caught Tallman (stared him down or hit him).
	 * This is what he "learns" from: the higher it is, the warier he gets.
	 */
	public static final AttachmentType<Integer> TIMES_CAUGHT = AttachmentRegistry.create(
		id("times_caught"), b -> b.persistent(Codec.INT).initializer(() -> 0).copyOnDeath()
	);

	/** Game time before which Tallman will not come back for this player. */
	public static final AttachmentType<Long> NEXT_VISIT = AttachmentRegistry.create(
		id("next_visit"), b -> b.persistent(Codec.LONG).initializer(() -> 0L).copyOnDeath()
	);

	@Override
	public void onInitialize() {
		ModContent.init();
		MansionManager.init();
		Shapeshift.init();
		HauntedPlaceCleanup.init();
		TallmanChat.init();
		FabricDefaultAttributeRegistry.register(TALLMAN, TallmanEntity.createAttributes());
		// switched off (/tallman disable), he doesn't come, and the mansion isn't built or run
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (ModSwitch.enabled()) {
				TallmanSpawner.tick(level);
				MansionManager.tick(level);
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(PocketWatchTicker::tick);
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> TallmanCommand.register(dispatcher));
		LOGGER.info("Tallman is watching.");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
