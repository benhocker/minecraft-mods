package net.benhocker.hollowreef.client;

import net.benhocker.hollowreef.HollowReef;
import net.benhocker.hollowreef.HollowSwitch;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;

/** A "Hollow Reef: On/Off" button in the pause menu's top-left corner, under The Mimic's, in single-player. */
public final class PauseMenuSwitch {
    private PauseMenuSwitch() {}

    static Component label(boolean on) {
        return Component.literal("Hollow Reef: " + (on ? "On" : "Off"));
    }

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof PauseScreen) || !client.hasSingleplayerServer()) return;
            boolean[] state = {HollowSwitch.enabled()};
            Screens.getWidgets(screen).add(Button.builder(label(state[0]), button -> {
                IntegratedServer server = client.getSingleplayerServer();
                if (server == null) return;
                boolean on = state[0] = !state[0];
                server.execute(() -> HollowReef.setEnabled(server, on));
                button.setMessage(label(on));
            }).bounds(4, 76, 110, 20).build());
        });
    }
}
