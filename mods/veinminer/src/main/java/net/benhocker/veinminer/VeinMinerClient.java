package net.benhocker.veinminer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;

/** A "Vein Miner: On/Off" button in the pause menu's top-left corner, under Tallman's, in single-player. */
public class VeinMinerClient implements ClientModInitializer {
	static Component label(boolean on) {
		return Component.literal("Vein Miner: " + (on ? "On" : "Off"));
	}

	@Override
	public void onInitializeClient() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof PauseScreen) || !client.hasSingleplayerServer()) {
				return;
			}
			boolean[] state = {VeinSwitch.enabled()};
			Screens.getWidgets(screen).add(Button.builder(label(state[0]), button -> {
				IntegratedServer server = client.getSingleplayerServer();
				if (server == null) {
					return;
				}
				boolean on = state[0] = !state[0];
				server.execute(() -> VeinMiner.setEnabled(on));
				button.setMessage(label(on));
			}).bounds(4, 28, 110, 20).build());
		});
	}
}
