package net.benhocker.merrydeep;

import java.util.List;

import net.benhocker.merrydeep.entity.AudienceEntity;
import net.benhocker.merrydeep.entity.PuppetEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Mr. Thimble's errand: five alarm clocks have run off down the street. Each one that's caught stops
 * the whole town for a moment, except for the last mail carrier, who is still walking, and who is
 * nearer every time.
 */
final class WrongOclock {
    private static final Mission M = Mission.WRONG_OCLOCK;
    /** How long the town stays stopped, in ticks. */
    static final int STOP = 70;
    /** How far off the last mail carrier is each time the town stops, in blocks. */
    static final double[] DISTANCE = {34, 24, 15, 8, 3.6};
    private static final double WALK = 0.035, FLEE = 0.17, TROT = 0.07;

    static final String[] INTRO = {
            "YOU! Hands! You've got HANDS! Mr. Thimble, clocks, no relation to the house. DON'T look down at me.",
            "I mend a clock ONE way. I PUNCH it. And FIVE of the cowards have legged it down the street!",
            "GRAB them! They'll stop when they're grabbed. Everything will. ONLY FOR A SECOND.",
    };
    static final String[] BUSY = {
            "Can you HEAR that? That's ringing! That's the sound of you NOT CATCHING CLOCKS!",
            "They run when you get close. So get close FASTER!",
            "When it all stops, don't you stop. And don't look up the street. It's a WASTE OF TIME.",
    };
    static final String[] FINISHED = {
            "FIVE! Ha! *whack* *whack* There! Right as rain! They all say six o'clock. It IS six o'clock. It's ALWAYS six o'clock!",
            "Take this one. Won't start, won't be punched. Hold it up and the crowd holds still. Three seconds! NO MORE!",
            "And THIS was jamming the mainspring. Ticks, doesn't it. ...You saw him, didn't you. He had your job.",
    };
    static final String[] AFTER = {
            "It's six o'clock! What do you MEAN, still?",
            "He was never late, the last one. Never late. Never ANYTHING, now.",
            "I punched the sundial once. FELT WONDERFUL.",
    };

    /** Ticks until the town starts again. */
    private static int left;
    private static PuppetEntity carrier;

    private WrongOclock() {}

    static boolean stopped() {
        return left > 0;
    }

    static void tick(ServerLevel level) {
        Progress p = Missions.progress(level);
        List<PuppetEntity> clocks = Missions.puppets(level, Merrydeep.RUNAWAY_CLOCK);
        if (!p.isActive(M)) {
            if (left > 0 || !clocks.isEmpty()) putAway(level);
            return;
        }
        if (left > 0) {
            standstill(level);
            return;
        }
        int loose = M.size - p.step(M);
        RandomSource random = level.getRandom();
        for (int i = clocks.size(); i < loose; i++) {
            Missions.spawn(level, Merrydeep.RUNAWAY_CLOCK, 10 + 16 * i + random.nextInt(8), Town.FLOOR + 1, random.nextInt(5) - 2, 0f).setVariant(i);
        }
        for (PuppetEntity clock : clocks) run(level, clock);
        if (level.getGameTime() % 10 != 0) return;
        for (ServerPlayer player : level.players()) {
            PuppetEntity near = clocks.stream().min((a, b) -> Double.compare(a.distanceToSqr(player), b.distanceToSqr(player))).orElse(null);
            if (near == null) Missions.hint(player, "That's all five. Go and tell Mr. Thimble.");
            else Missions.guide(player, near.getX(), near.getY() + 1.6, near.getZ(), loose + (loose == 1 ? " clock" : " clocks") + " loose. The nearest is "
                    + Missions.blocks(player, near.getX(), near.getZ()) + " blocks away. Catch it!");
        }
    }

    /** Up and down the middle of the street, and away from anyone who comes close. Slower than you, just. */
    private static void run(ServerLevel level, PuppetEntity clock) {
        ServerPlayer player = Missions.nearest(level, clock);
        double away = player == null ? 99 : Math.hypot(clock.getX() - player.getX(), clock.getZ() - player.getZ());
        if (away < 1.1 && Math.abs(player.getY() - clock.getY()) < 1.5) {
            stop(player, clock);
            return;
        }
        boolean flee = away < 7;
        double dir = Math.sin(Math.toRadians(clock.getYRot())) > 0 ? -1 : 1;                           // which way it's going, along x
        if (flee) dir = clock.getX() >= player.getX() ? 1 : -1;
        double x = clock.getX() + dir * (flee ? FLEE : TROT);
        if (x < 1.5 || x > Town.STREET_END - 2) {
            dir = -dir;
            x = Math.clamp(x, 1.5, Town.STREET_END - 2);
        }
        double z = 2.2 * Math.sin((clock.tickCount + clock.getId() * 40) * 0.045);
        clock.setMood(flee ? 1 : 0);
        clock.pose(x, Town.FLOOR + 1, z, dir > 0 ? -90f : 90f);
        if ((clock.tickCount + clock.getId() * 13) % 50 == 0) {
            level.playSound(null, clock.blockPosition(), Merrydeep.CLOCK_RING, SoundSource.NEUTRAL, flee ? 1f : 0.7f, 0.9f + 0.08f * clock.getVariant());
        }
    }

    static void stop(ServerPlayer player, PuppetEntity clock) {
        ServerLevel level = player.level();
        Progress p = Missions.progress(level);
        if (left > 0 || !p.isActive(M) || p.step(M) >= M.size) return;
        int caught = p.step(M);
        clock.discard();
        Missions.step(level, M, caught + 1);
        left = STOP;
        level.players().forEach(Scares::hush);     // first: it would set them going again
        for (AudienceEntity a : level.getEntities(Merrydeep.AUDIENCE, e -> true)) a.setMood(AudienceEntity.Mood.FROZEN);
        for (ServerPlayer each : level.players()) {
            Cue.send(each, Cue.Kind.MUSIC_CUT, STOP);
            Scares.hear(each, Merrydeep.CLOCK_STOP, SoundSource.NEUTRAL, each.getEyePosition(), 0.9f, 1f);
        }
        Missions.hint(player, "Got it. Everything stops.");

        // Ahead of the player, so he's seen, and always on the street.
        double ahead = Math.sin(Math.toRadians(player.getYRot())) > 0 ? -1 : 1;
        double x = player.getX() + ahead * DISTANCE[caught];
        if (x < 0.5 || x > Town.STREET_END - 1) x = player.getX() - ahead * DISTANCE[caught];
        double z = Math.clamp(player.getZ(), -2.5, 2.5);
        carrier = Missions.spawn(level, Merrydeep.LAST_CARRIER, x, Town.FLOOR + 1, z, Missions.yaw(player.getX() - x, player.getZ() - z));
    }

    private static void standstill(ServerLevel level) {
        left--;
        ServerPlayer player = carrier == null ? null : Missions.nearest(level, carrier);
        if (player != null && left > 0) {
            double dx = player.getX() - carrier.getX(), dz = player.getZ() - carrier.getZ(), distance = Math.hypot(dx, dz);
            double go = Creep.step(distance, WALK, 1.3, 0) / Math.max(distance, 0.01);
            carrier.pose(carrier.getX() + dx * go, Town.FLOOR + 1, carrier.getZ() + dz * go, Missions.yaw(dx, dz));
            if (left % 14 == 0) Scares.hear(player, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, carrier.position(), 1f, 0.6f);
        }
        if (left > 0) return;
        start(level);
        int caught = Missions.progress(level).step(M);
        if (caught == 3) Missions.narrate(level, "He's wearing your uniform.");
        if (caught == M.size) Missions.narrate(level, "He was close enough to hand you something. His bag was empty.");
    }

    /** Everything goes again, all at once. */
    private static void start(ServerLevel level) {
        left = 0;
        if (carrier != null) carrier.discard();
        carrier = null;
        for (AudienceEntity a : level.getEntities(Merrydeep.AUDIENCE, e -> true)) a.setMood(AudienceEntity.Mood.CALM);
        for (ServerPlayer player : level.players()) Scares.hear(player, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.NEUTRAL, player.getEyePosition(), 1f, 0.7f);
    }

    static void putAway(ServerLevel level) {
        if (left > 0) start(level);
        Missions.puppets(level, Merrydeep.RUNAWAY_CLOCK).forEach(PuppetEntity::discard);
    }

    static void forget() {
        left = 0;
        carrier = null;
    }
}
