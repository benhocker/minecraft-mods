package net.benhocker.mimic.client;

import net.benhocker.mimic.Mimic;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class MimicClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Mimic.DOUBLE, DoubleRenderer::new);
		ClientTickEvents.END_LEVEL_TICK.register(DoubleBodies::tick);
		PauseMenuSwitch.init();
	}
}
