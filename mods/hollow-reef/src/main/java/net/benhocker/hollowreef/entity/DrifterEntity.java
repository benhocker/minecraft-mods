package net.benhocker.hollowreef.entity;

import java.util.EnumSet;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * The Drifter: an original stalker. It only closes the distance while you are not looking at it,
 * freezes when you are, and hits hard once it reaches you. Toned down on Ben's ask: slow, short
 * sighted, slow to react, and it stays on the seabed: it can't swim up, won't chase you up onto
 * a roof, and no longer teleports behind you.
 */
public class DrifterEntity extends Monster {

    public DrifterEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        // Treat water as ordinary ground so it can walk the reef floor.
        this.setPathfindingMalus(PathType.WATER, 0.0f);
    }

    public static AttributeSupplier.Builder createDrifterAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new StalkGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        // Has to actually see you, and only looks around every few seconds.
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 60, true, false, null));
    }

    /** Never swims upward, so it can't rise out of the water onto roofs. It walks the seabed. */
    @Override
    protected void jumpInLiquid(java.util.List<net.minecraft.core.Holder<net.minecraft.world.level.material.Fluid>> fluids) {
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    /** True if the player's view cone contains this entity and nothing blocks the line of sight. */
    public boolean isWatchedBy(Player player) {
        Vec3 look = player.getViewVector(1.0f).normalize();
        Vec3 toMe = new Vec3(
                this.getX() - player.getX(),
                this.getEyeY() - player.getEyeY(),
                this.getZ() - player.getZ()).normalize();
        return look.dot(toMe) > 0.6 && player.hasLineOfSight(this);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PHANTOM_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PHANTOM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PHANTOM_DEATH;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    /** Moves toward the target only while unobserved, attacks in melee range. */
    static class StalkGoal extends Goal {
        static final int REACTION_TICKS = 30;
        private final DrifterEntity mob;
        private int attackCooldown;
        private int unseenTicks;

        StalkGoal(DrifterEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return mob.getTarget() instanceof Player target && target.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
            unseenTicks = 0;
        }

        @Override
        public void tick() {
            if (!(mob.getTarget() instanceof Player target)) return;

            if (attackCooldown > 0) attackCooldown--;

            double distSq = mob.distanceToSqr(target);
            boolean watched = mob.isWatchedBy(target);
            mob.getLookControl().setLookAt(target, 30.0f, 30.0f);

            if (watched && distSq > 9.0) {
                // Frozen while observed.
                mob.getNavigation().stop();
                unseenTicks = 0;
                return;
            }

            // Slow on the uptake: a second and a half after you look away before it moves.
            unseenTicks++;
            if (unseenTicks < REACTION_TICKS) return;

            // You're up on a roof or a ledge: it waits below instead of climbing after you.
            if (target.getY() > mob.getY() + 2.0) {
                mob.getNavigation().stop();
                return;
            }
            mob.getNavigation().moveTo(target, 1.0);

            if (distSq <= 4.0 && attackCooldown <= 0 && mob.level() instanceof ServerLevel level) {
                attackCooldown = 30;
                mob.swingForAttack(InteractionHand.MAIN_HAND);
                mob.doHurtTarget(level, target);
            }
        }
    }
}
