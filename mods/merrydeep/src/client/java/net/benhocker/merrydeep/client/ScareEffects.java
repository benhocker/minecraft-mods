package net.benhocker.merrydeep.client;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import net.benhocker.merrydeep.Busy;
import net.benhocker.merrydeep.Config;
import net.benhocker.merrydeep.Cue;
import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.ShowState;
import net.benhocker.merrydeep.Town;
import net.benhocker.merrydeep.Wick;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;

/** The client's half of the scares: the stings, the music cutting out, the color slips, and telling the server when a menu is up. */
public final class ScareEffects {
    public static final Identifier SLIP = Merrydeep.id("slip"), DRAINED = Merrydeep.id("drained"), EMERGENCY = Merrydeep.id("emergency"), THEATER = Merrydeep.id("theater");
    /** With flashing on, a slip is on for five ticks in every ten: two a second, under the three that are unsafe. */
    private static final int FLICKER = 10;
    private static final List<SoundEvent> SOUNDS = Stream.concat(Merrydeep.STINGS.stream(), Stream.of(Merrydeep.LAUGH, Merrydeep.LAUGH_WRONG,
            Merrydeep.ROPE_CREAK, Merrydeep.FELT_DRAG, Merrydeep.STUDIO_HUM, Merrydeep.WHISPER, Merrydeep.CLOCK_STOP)).toList();
    /** Without flashing the lights fade: down over this many ticks, and up over twice as many. */
    private static final int FADE = 14;

    private static int cut, slip, hush;
    /** How long the slip has been going. Counted from its start, or it could begin mid-flicker and fit in a third. */
    private static int slipping;
    /** How long the lights are out for, and how long they have been. */
    private static int black, dark;
    private static ClientLevel told;
    private static boolean toldBusy;
    private static SoundInstance sting;

    private ScareEffects() {}

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Cue.TYPE, (cue, context) -> play(context.client(), cue));
        ClientTickEvents.END_CLIENT_TICK.register(ScareEffects::tick);
        HudElementRegistry.addLast(Merrydeep.id("blackout"), g -> {
            float alpha = darkness(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
            if (alpha > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), ARGB.color(Math.round(alpha * 255), 0));
        });
    }

    private static void play(Minecraft client, Cue cue) {
        switch (cue.kind()) {
            case MUSIC_CUT -> cut = Math.max(cut, cue.ticks());
            case COLOR_SLIP -> {
                if (slip == 0) slipping = 0;
                slip = Math.max(slip, cue.ticks());
            }
            case STING -> sting(client, Merrydeep.STINGS.get(cue.ticks()));
            case BLACKOUT -> lightsOut(cue.ticks());
            case BLACKOUT_AGAIN -> {
                if (Config.get().flashing()) lightsOut(cue.ticks());
            }
            case HUSH -> {
                if (hush == 0) client.getSoundManager().stop(null, null);
                hush = cue.ticks();
            }
            case CLEAR -> clear(client);
        }
    }

    private static void lightsOut(int ticks) {
        black = ticks;
        dark = 0;
    }

    /** The files peak just under full scale, so the volume here is the limit itself. */
    private static void sting(Minecraft client, SoundEvent sound) {
        float volume = Config.get().scareVolume();
        sting = new SimpleSoundInstance(sound.location(), SoundSource.HOSTILE, volume, 1f, SoundInstance.createUnseededRandom(),
                false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        if (volume > 0) client.getSoundManager().play(sting);
    }

    private static void clear(Minecraft client) {
        cut = slip = black = hush = 0;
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
        slipping++;
        if (cut > 0) cut--;
        if (slip > 0) slip--;
        if (hush > 0) hush--;
        if (black > 0 && ++dark >= (Config.get().flashing() ? black : black + 2 * FADE)) black = 0;
    }

    public static boolean musicCut() {
        return cut > 0 || hush > 0;
    }

    /** Whether a sound has to keep to itself. */
    public static boolean hushed(SoundInstance sound) {
        return hush > 0 && !sound.getIdentifier().equals(Merrydeep.LAUGH_WRONG.location());
    }

    /** How dark it is: 0 not at all, 1 pitch black. Off and on again like a switch or, without flashing, one slow fade. */
    public static float darkness(float partialTicks) {
        if (black == 0) return 0;
        if (Config.get().flashing()) return 1;
        float t = dark + partialTicks;
        return Math.clamp(t < black ? t / FADE : 1 - (t - black) / (2 * FADE), 0, 1);
    }

    /** Whether the picture is slipped right now. Without flashing it goes once and comes back once. */
    public static boolean slipped() {
        return slip > 0 && (!Config.get().flashing() || slipping % FLICKER < FLICKER / 2);
    }

    /** Whether the last episode is over, and everyone can put their smile down. */
    public static boolean calm() {
        Minecraft client = Minecraft.getInstance();
        return client.level != null && client.level.getAttachedOrElse(ShowState.TYPE, ShowState.NEW).calm();
    }

    /** What's been done to the picture as a whole: the color drains at two fuses, and it's emergency lighting at four. */
    public static List<Identifier> looks() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !client.level.dimension().equals(Merrydeep.LEVEL)) return List.of();
        int decay = client.level.getAttachedOrElse(ShowState.TYPE, ShowState.NEW).decay();
        List<Identifier> looks = new ArrayList<>();
        if (client.player != null && (client.player.getX() > Town.STREET_END + 12 || Wick.behind(client.player))) looks.add(THEATER);     // its own lighting
        else if (decay >= 2 && !calm()) looks.add(decay >= 4 ? EMERGENCY : DRAINED);
        if (slipped()) looks.add(SLIP);
        return looks;
    }

    /** For tests: the last sting played, or null. */
    public static SoundInstance lastSting() {
        return sting;
    }
}
