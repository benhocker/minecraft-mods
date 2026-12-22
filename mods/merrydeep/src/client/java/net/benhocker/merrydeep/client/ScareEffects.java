package net.benhocker.merrydeep.client;

import java.util.List;

import net.benhocker.merrydeep.Busy;
import net.benhocker.merrydeep.Config;
import net.benhocker.merrydeep.Cue;
import net.benhocker.merrydeep.Merrydeep;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** The client's half of the scares: the stings, the music cutting out, the color slips, and telling the server when a menu is up. */
public final class ScareEffects {
    public static final Identifier SLIP = Merrydeep.id("slip");
    /** With flashing on, a slip is on for five ticks in every ten: two a second, under the three that are unsafe. */
    private static final int FLICKER = 10;
    private static final List<SoundEvent> SOUNDS = List.of(Merrydeep.LAUGH, Merrydeep.LAUGH_WRONG, Merrydeep.ROPE_CREAK,
            Merrydeep.FELT_DRAG, Merrydeep.STUDIO_HUM, Merrydeep.WHISPER, Merrydeep.STING_FACE, Merrydeep.STING_MAILBOX);

    private static int cut, slip, clock;
    private static ClientLevel told;
    private static boolean toldBusy;
    private static SoundInstance sting;

    private ScareEffects() {}

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Cue.TYPE, (cue, context) -> play(context.client(), cue));
        ClientTickEvents.END_CLIENT_TICK.register(ScareEffects::tick);
    }

    private static void play(Minecraft client, Cue cue) {
        switch (cue.kind()) {
            case MUSIC_CUT -> cut = Math.max(cut, cue.ticks());
            case COLOR_SLIP -> slip = Math.max(slip, cue.ticks());
            case FACE_STING -> sting(client, Merrydeep.STING_FACE);
            case MAILBOX_STING -> sting(client, Merrydeep.STING_MAILBOX);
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
        cut = slip = 0;
        for (SoundEvent sound : SOUNDS) client.getSoundManager().stop(sound.location(), null);
    }

    private static void tick(Minecraft client) {
        if (client.level == null || !client.level.dimension().equals(Merrydeep.LEVEL)) {
            if (told != null) clear(client);
            told = null;
            return;
        }
        boolean busy = client.gui.screen() != null || TitleCardHud.showing() != null || client.isPaused();
        if ((client.level != told || busy != toldBusy) && ClientPlayNetworking.canSend(Busy.TYPE)) {
            ClientPlayNetworking.send(new Busy(busy));
            told = client.level;
            toldBusy = busy;
        }
        if (client.isPaused()) return;
        clock++;
        if (cut > 0) cut--;
        if (slip > 0) slip--;
    }

    public static boolean musicCut() {
        return cut > 0;
    }

    /** Whether the picture is slipped right now. Without flashing it goes once and comes back once. */
    public static boolean slipped() {
        return slip > 0 && (!Config.get().flashing() || clock % FLICKER < FLICKER / 2);
    }

    /** For tests: the last sting played, or null. */
    public static SoundInstance lastSting() {
        return sting;
    }
}
