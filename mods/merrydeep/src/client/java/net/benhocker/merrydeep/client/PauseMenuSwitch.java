package net.benhocker.merrydeep.client;

import net.benhocker.merrydeep.Show;
import net.benhocker.merrydeep.ShowState;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;

/** A "Merrydeep: On/Off" button in the pause menu's top-left corner, under Hollow Reef's, in single-player. */
public final class PauseMenuSwitch {
    private PauseMenuSwitch() {}

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof PauseScreen) || !client.hasSingleplayerServer()) return;
            boolean on = ShowState.get(client.getSingleplayerServer()).enabled();
            // Same width rule as Hollow Reef's button: stay clear of the centered menu in a small window.
            int w = Math.max(48, Math.min(110, width / 2 - 102 - 8));
            Component label = Component.literal((w < 100 ? "Merry: " : "Merrydeep: ") + (on ? "On" : "Off"));
            Screens.getWidgets(screen).add(Button.builder(label, button -> {
                IntegratedServer server = client.getSingleplayerServer();
                if (server == null) return;
                // Back to the game at once: the switch takes you somewhere else.
                client.gui.setScreen(null);
                server.execute(() -> Show.setEnabled(server, !on));
            }).bounds(4, 100, w, 20).build());
        });
    }
}
