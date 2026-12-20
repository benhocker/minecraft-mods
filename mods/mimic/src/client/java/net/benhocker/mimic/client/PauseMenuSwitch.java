package net.benhocker.mimic.client;

import net.benhocker.mimic.MimicSwitch;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;

/** A "Mimic: On/Off" button in the top-left corner of the pause menu (below Tallman's and Vein Miner's), in single-player. */
public final class PauseMenuSwitch {
	private PauseMenuSwitch() {
	}

	static Component label(boolean on) {
		return Component.literal("Mimic: " + (on ? "On" : "Off"));
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof PauseScreen) || !client.hasSingleplayerServer()) {
				return;
			}
			boolean[] state = {MimicSwitch.enabled()};
			Screens.getWidgets(screen).add(Button.builder(label(state[0]), button -> {
				IntegratedServer server = client.getSingleplayerServer();
				if (server == null) {
					return;
				}
				boolean on = state[0] = !state[0];
				server.execute(() -> MimicSwitch.set(server, on));
				button.setMessage(label(on));
			}).bounds(4, 52, 110, 20).build());
		});
	}
}
