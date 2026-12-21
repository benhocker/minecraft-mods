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

    static Component label(boolean on, boolean shortName) {
        return Component.literal((shortName ? "Reef: " : "Hollow Reef: ") + (on ? "On" : "Off"));
    }

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof PauseScreen) || !client.hasSingleplayerServer()) return;
            boolean[] state = {HollowSwitch.enabled()};
            // Fit in the gap left of the centered menu buttons (204 wide), so it never covers
            // "Back to Game" in a small window. Narrow windows get a shorter label.
            int w = Math.max(48, Math.min(110, width / 2 - 102 - 8));
            boolean shortName = w < 100;
            Screens.getWidgets(screen).add(Button.builder(label(state[0], shortName), button -> {
                IntegratedServer server = client.getSingleplayerServer();
                if (server == null) return;
                boolean on = state[0] = !state[0];
                server.execute(() -> HollowReef.setEnabled(server, on));
                button.setMessage(label(on, shortName));
            }).bounds(4, 76, w, 20).build());
        });
    }
}
