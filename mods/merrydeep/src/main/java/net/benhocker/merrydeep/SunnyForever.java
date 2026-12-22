package net.benhocker.merrydeep;

import net.benhocker.merrydeep.entity.PuppetEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Gale Flatly's errand: up the rigging in weather boots, too heavy to float in, to polish five
 * smudges off the sun. At the fifth it goes out, the boots come off, and something that has taken the
 * sun's smile comes down the ropes after you.
 */
final class SunnyForever {
    private static final Mission M = Mission.SUNNY_FOREVER;
    private static final int POLISHED = 5;
    /** How long it hangs in front of you at the bottom, in ticks. */
    private static final int HELLO = 30;

    static final String[] INTRO = {
            "Good morning, good evening and good morning! Gale Flatly, weather. Today: sunny! Tomorrow: sunny! Friday: Friday!",
            "Small patch of concern. There are five smudges on the sun, and if the viewers see a smudge they'll call it a cloud.",
            "Up the ladder with you and give it a rub. Weather boots! Buckle up. You won't float in those. You may drop.",
    };
    private static final String[] BUSY = {
            "Currently: smudgy. The ladder's behind the stage, then along the walkway. Rub the marks right off.",
            "If you fall, it's soft. Everything's soft here. Up you go again!",
            "I've never been up there myself. It's always been sunny enough from here.",
    };
    private static final String[] DOWN = {
            "It's, er. It's SUNNY. It's sunny! Stay tuned! Come down! Come DOWN!",
    };
    static final String[] FINISHED = {
            "And we're back! Sunny! It was always sunny. Nobody saw anything, and neither did you.",
            "Take the lamp off my desk. I keep it on at night. There isn't a night. I keep it on.",
            "The crowd don't care for it. And this was behind the sun, humming. We were told not to look behind the sun.",
    };
    static final String[] AFTER = {
            "Tomorrow: sunny. After that: sunny. After that they hadn't written any more.",
            "Did it have the smile on? When you saw it? It only wants to be looked at. That's all any of us want.",
            "There's a warm front coming. There's a front coming. The fronts are coming off.",
    };

    private static PuppetEntity thing;
    private static int hello;

    private SunnyForever() {}

    static String[] busy(int step) {
        return step >= POLISHED ? DOWN : BUSY;
    }

    static boolean dark(ServerLevel level) {
        Progress p = Missions.progress(level);
        return p.isActive(M) && p.step(M) == POLISHED;
    }

    static void begin(ServerLevel level) {
        int step = Missions.progress(level).step(M);
        if (step == 0) for (BlockPos p : Backlot.SMUDGES) level.setBlock(p, Merrydeep.SMUDGE.defaultBlockState(), Town.FLAGS);
        if (step == POLISHED) Town.hangSun(level, slipped(level), true);
    }

    private static boolean slipped(ServerLevel level) {
        return ShowState.get(level.getServer()).decay() >= 1;
    }

    static void tick(ServerLevel level) {
        Progress p = Missions.progress(level);
        if (!p.isActive(M)) return;
        int step = p.step(M);
        if (step == POLISHED) {
            for (ServerPlayer player : level.players()) unbuckle(player);
            descend(level);
            return;
        }
        if (level.getGameTime() % 10 != 0) return;
        for (ServerPlayer player : level.players()) {
            Show.modifier(player, Attributes.GRAVITY, "weather_boots", 0.92, step < POLISHED);
            if (step > POLISHED) {
                Missions.guide(player, 74.5, Town.FLOOR + 4, 9.5, "Tell Gale it's sunny.");
                continue;
            }
            int left = POLISHED - step;
            String smudges = left + (left == 1 ? " smudge" : " smudges") + " on the sun. ";
            if (player.getY() >= Backlot.CATWALK) {
                Missions.hint(player, smudges + "Right-click to rub them off.");
                for (BlockPos s : Backlot.SMUDGES) {
                    if (level.getBlockState(s).is(Merrydeep.SMUDGE)) level.sendParticles(player, net.minecraft.core.particles.ParticleTypes.END_ROD, true, true, s.getX() + 0.6, s.getY() + 0.5, s.getZ() + 0.5, 1, 0.1, 0.2, 0.2, 0);
                }
            } else {
                Missions.guide(player, 81, Town.FLOOR + 3, 11.5, smudges + "The ladder's by the weather stage, " + Missions.blocks(player, 81, 11.5) + " blocks.");
            }
        }
    }

    static void polish(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.level();
        Progress p = Missions.progress(level);
        if (!p.isActive(M) || p.step(M) >= POLISHED) return;
        level.setBlock(pos, Town.WATER.defaultBlockState(), Town.FLAGS);
        level.playSound(null, pos, SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 1f, 1.3f);
        int step = p.step(M) + 1;
        Missions.step(level, M, step);
        if (step == 3) Missions.narrate(level, "This close, the smile is only on one side of the paint.");
        if (step < POLISHED) return;
        Town.hangSun(level, slipped(level), true);
        for (ServerPlayer each : level.players()) {
            Scares.hush(each);
            Scares.hear(each, Merrydeep.CLOCK_STOP, SoundSource.AMBIENT, each.getEyePosition(), 1f, 0.6f);
        }
        Missions.narrate(level, "The sun goes out. The boots come unbuckled. Above you, on the ropes, something shifts its weight.");
    }

    /** From the sun going out until everyone who was up there is down. */
    private static void descend(ServerLevel level) {
        ServerPlayer player = level.players().stream().filter(p -> !p.isSpectator()).max((a, b) -> Double.compare(a.getY(), b.getY())).orElse(null);
        if (player == null) return;
        long time = level.getGameTime();
        for (ServerPlayer each : level.players()) {
            if (time % 20 != 0) continue;
            each.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, true, false, false));
            Cue.send(each, Cue.Kind.MUSIC_CUT, 40);
            Missions.hint(each, "The sun is out. Get down.");
        }
        if (hello > 0) {
            if (--hello == 0) sunrise(level);
            return;
        }
        boolean down = player.getY() < Town.FLOOR + 1.6;
        if (down && Town.inPostOffice(player)) {
            sunrise(level);     // woke up there: nothing followed you in
            return;
        }
        if (thing == null || thing.isRemoved()) {
            thing = Missions.spawn(level, Merrydeep.ROPE_THING, player.getX(), player.getY() + 12, player.getZ(), 0f);
        }
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        if (down) {
            // Nose to nose, upside down, on the end of its rope.
            thing.setMood(1);
            thing.pose(player.getX() + look.x * 1.7, player.getY() + 0.4, player.getZ() + look.z * 1.7, player.getYRot() + 180f);
            hello = HELLO;
            Scares.sting(player, Scares.LAUGHS);
            return;
        }
        // Always above, and always a little less far above.
        double gap = Math.max(3.2, 12 - thing.tickCount * 0.035);
        double x = thing.getX() + (player.getX() + look.x - thing.getX()) * 0.12;
        double z = thing.getZ() + (player.getZ() + look.z - thing.getZ()) * 0.12;
        thing.pose(x, Math.min(thing.getY() + 0.1, player.getY() + gap), z, Missions.yaw(player.getX() - x, player.getZ() - z));
        if (time % 45 == 0) Scares.hear(player, Merrydeep.ROPE_CREAK, SoundSource.AMBIENT, thing.position(), 1f, 0.8f);
    }

    private static void sunrise(ServerLevel level) {
        dismiss(level);
        Missions.step(level, M, M.size);
        for (ServerPlayer player : level.players()) Scares.hear(player, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.AMBIENT, player.getEyePosition(), 1f, 1.5f);
        Missions.narrate(level, "The sun comes back on. It's smiling. It's always been smiling.");
    }

    /** Lights on, nothing on the ropes. */
    private static void dismiss(ServerLevel level) {
        hello = 0;
        if (thing != null) thing.discard();
        thing = null;
        Town.hangSun(level, slipped(level), false);
        for (ServerPlayer player : level.players()) player.removeEffect(MobEffects.DARKNESS);
    }

    static void putAway(ServerLevel level) {
        level.players().forEach(SunnyForever::unbuckle);
        if (dark(level)) dismiss(level);
    }

    static void clearSmudges(ServerLevel level) {
        for (BlockPos p : Backlot.SMUDGES) level.setBlock(p, Town.WATER.defaultBlockState(), Town.FLAGS);
    }

    static void unbuckle(ServerPlayer player) {
        Show.modifier(player, Attributes.GRAVITY, "weather_boots", 0, false);
    }

    /** Neither the boots nor the dark go with you. */
    static void leave(ServerPlayer player) {
        unbuckle(player);
        if (dark(player.level())) player.removeEffect(MobEffects.DARKNESS);
    }

    static void forget() {
        thing = null;
        hello = 0;
    }
}
