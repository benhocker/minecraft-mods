package net.benhocker.dontwakeit.client;

import net.benhocker.dontwakeit.Reveal;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.Level;

/** Draws what the miner's tools show you, through the walls, for a few seconds. */
public final class Outlines {
    private static Reveal showing;
    private static Level level;
    private static int left;

    private Outlines() {}

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Reveal.TYPE, (reveal, context) -> {
            showing = reveal;
            level = context.client().level;
            left = Reveal.LASTS;
        });
        ClientTickEvents.END_LEVEL_TICK.register(world -> {
            if (showing == null) return;
            if (level != world || --left <= 0) {
                showing = null;
                return;
            }
            // The game is collecting gizmos while it ticks, and draws them until the next one.
            for (int i = 0; i < showing.at().size(); i++) {
                int alpha = Math.min(255, left * 13), color = showing.colors().get(i) & 0xFFFFFF | alpha << 24;        // the last second fades out
                Gizmos.cuboid(showing.at().get(i), GizmoStyle.strokeAndFill(color, 2.5f, color & 0xFFFFFF | alpha / 6 << 24)).setAlwaysOnTop();
            }
        });
    }

    /** For tests: how many boxes are up. */
    public static int count() {
        return showing == null ? 0 : showing.at().size();
    }
}
