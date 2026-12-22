package net.benhocker.merrydeep.client;

import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.ShowState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Loops the town theme while you're in Merrydeep, with an instrument missing for every fuse that's out. */
public final class TownMusic {
    private static final float VOLUME = 0.7f;
    private static Loop playing;
    private static int retry;

    private TownMusic() {}

    private static final class Loop extends AbstractTickableSoundInstance {
        private final SoundEvent event;

        Loop(SoundEvent event) {
            super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.event = event;
            this.looping = true;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = VOLUME;
        }

        /** A scare can cut it off; it keeps running underneath and comes back in time. */
        @Override
        public void tick() {
            this.volume = ScareEffects.musicCut() ? 0f : VOLUME;
        }
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(TownMusic::tick);
    }

    private static void tick(Minecraft client) {
        SoundEvent want = null;
        if (client.level != null && client.level.dimension().equals(Merrydeep.LEVEL)) {
            ShowState state = client.level.getAttachedOrElse(ShowState.TYPE, ShowState.NEW);
            want = state.calm() ? Merrydeep.OFF_AIR_MUSIC : Merrydeep.MUSIC.get(Math.clamp(state.progress().fuses(), 0, Merrydeep.MUSIC.size() - 1));
        }
        if (playing != null && playing.event != want) {
            client.getSoundManager().stop(playing);
            playing = null;
            retry = 0;
        }
        if (want == null || client.isPaused() || --retry > 0) return;
        retry = 40;  // look again every two seconds, in case the volume was at zero or sounds reloaded
        if (playing != null && client.getSoundManager().isActive(playing)) return;
        client.getMusicManager().stopPlaying();
        playing = new Loop(want);
        client.getSoundManager().play(playing);
    }

    /** The track playing now, or null. */
    public static SoundEvent track() {
        return playing != null && Minecraft.getInstance().getSoundManager().isActive(playing) ? playing.event : null;
    }
}
