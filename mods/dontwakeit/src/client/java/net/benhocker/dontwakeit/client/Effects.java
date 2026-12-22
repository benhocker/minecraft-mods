package net.benhocker.dontwakeit.client;

import net.benhocker.dontwakeit.Busy;
import net.benhocker.dontwakeit.Config;
import net.benhocker.dontwakeit.Cue;
import net.benhocker.dontwakeit.DontWakeIt;
import net.benhocker.dontwakeit.Things;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;

/** The client's half of the scares: the stings, the lights going out, and telling the server when a menu is up. */
public final class Effects {
    /** Coming back from black always fades. Without flashing, so does going. */
    private static final int FADE = 12;

    private static int black, dark;
    private static ClientLevel told;
    private static boolean toldBusy;
    private static SoundInstance sting;

    private Effects() {}

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Cue.TYPE, (cue, context) -> play(context.client(), cue));
        ClientTickEvents.END_CLIENT_TICK.register(Effects::tick);
        HudElementRegistry.addLast(DontWakeIt.id("blackout"), g -> {
            float alpha = darkness(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
            if (alpha > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), ARGB.color(Math.round(alpha * 255), 0));
        });
    }

    private static void play(Minecraft client, Cue cue) {
        switch (cue.kind()) {
            case BLACKOUT -> {
                black = cue.value();
                dark = 0;
            }
            case STING -> sting(client, Things.STINGS.get(cue.value()));
            case CLEAR -> clear(client);
        }
    }

    /** The files peak just under full scale, so the volume here is the limit itself. */
    private static void sting(Minecraft client, SoundEvent sound) {
        float volume = Config.get().scareVolume();
        sting = new SimpleSoundInstance(sound.location(), SoundSource.HOSTILE, volume, 1f, SoundInstance.createUnseededRandom(),
                false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        if (volume > 0) client.getSoundManager().play(sting);
    }

    private static void clear(Minecraft client) {
        black = 0;
        for (SoundEvent sound : Things.STINGS) client.getSoundManager().stop(sound.location(), null);
    }

    private static void tick(Minecraft client) {
        if (client.level == null) {
            if (told != null) clear(client);
            told = null;
            return;
        }
        boolean busy = client.gui.screen() != null || client.isPaused();
        if ((client.level != told || busy != toldBusy) && ClientPlayNetworking.canSend(Busy.TYPE)) {
            ClientPlayNetworking.send(new Busy(busy));
            told = client.level;
            toldBusy = busy;
        }
        if (!client.isPaused() && black > 0 && ++dark >= black + 2 * FADE) black = 0;
    }

    /** How dark it is: 0 not at all, 1 pitch black. */
    public static float darkness(float partialTicks) {
        if (black == 0) return 0;
        float t = dark + partialTicks;
        if (t < black) return Config.get().flashing() ? 1 : Math.min(1, t / FADE);
        return Math.clamp(1 - (t - black) / (2 * FADE), 0, 1);
    }

    /** For tests: the last sting played, or null. */
    public static SoundInstance lastSting() {
        return sting;
    }
}
