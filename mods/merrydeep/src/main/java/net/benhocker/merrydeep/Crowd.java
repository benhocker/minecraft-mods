package net.benhocker.merrydeep;

import net.benhocker.merrydeep.entity.AudienceEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** The Audience once two fuses are out: nearer whenever nobody's looking. They don't do anything when they get there. */
final class Crowd {
    private static final double RANGE = 30, SPEED = 0.09, NEAR = 2.4, LAMP = 9;

    private Crowd() {}

    static void tick(ServerLevel level) {
        boolean creeping = Missions.progress(level).fuses() >= 2;
        boolean calm = Finale.calm(level);
        for (AudienceEntity a : level.getEntities(Merrydeep.AUDIENCE, e -> true)) {
            if (calm) {
                a.goHome();
                continue;
            }
            ServerPlayer player = Missions.nearest(level, a);
            if (player == null || a.getMood() != AudienceEntity.Mood.CALM) continue;
            double dx = player.getX() - a.getX(), dz = player.getZ() - a.getZ(), distance = Math.hypot(dx, dz);
            boolean lamp = player.isHolding(Merrydeep.SUN_LAMP);
            boolean watched = Missions.watched(level, a);
            if (distance > RANGE || Town.inPostOffice(player)) {
                if (!watched) a.goHome();
                continue;
            }
            // They'll back away from the lamp whether you're looking or not.
            if (watched && !(lamp && distance < LAMP) || !creeping && !lamp || Missions.scaring(player) || Scares.running(player) != null) continue;
            double go = creeping ? Creep.step(distance, SPEED, NEAR, lamp ? LAMP : 0) : distance < LAMP ? -Math.min(SPEED, LAMP - distance) : 0;
            if (Math.abs(go) < 1e-3) continue;
            a.leaveHome();
            Vec3 step = new Vec3(dx, 0, dz).scale(go / Math.max(distance, 0.01));
            if (!slide(level, a, step) && !slide(level, a, new Vec3(step.x, 0, 0))) slide(level, a, new Vec3(0, 0, step.z));
            float yaw = Missions.yaw(dx, dz);
            a.setYRot(yaw);
            a.setYBodyRot(yaw);
            a.setYHeadRot(yaw);
            if (go > 0 && level.getRandom().nextInt(260) == 0) {
                Scares.hear(player, Merrydeep.FELT_DRAG, SoundSource.AMBIENT, a.position(), 0.5f, 1.2f);
            }
        }
    }

    private static boolean slide(ServerLevel level, AudienceEntity a, Vec3 step) {
        if (step.lengthSqr() < 1e-6 || !level.noCollision(a, a.getBoundingBox().move(step))) return false;
        a.setPos(a.position().add(step));
        return true;
    }

    /** Mr. Thimble's clock: everyone in earshot holds still. */
    static void hold(ServerLevel level, ServerPlayer player, int ticks) {
        for (AudienceEntity a : level.getEntities(Merrydeep.AUDIENCE, e -> e.distanceToSqr(player) < RANGE * RANGE)) a.hold(ticks);
    }
}
