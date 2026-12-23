package net.benhocker.dontwakeit.entity;

import java.util.Comparator;
import java.util.List;

import net.benhocker.dontwakeit.Mine;
import net.benhocker.dontwakeit.Monsters;
import net.benhocker.dontwakeit.Things;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/**
 * What comes up out of the dark besides him, and these can be killed. Each has something it can't help: the given can't stand
 * light, the snuffer can't leave a torch alone, and the foreman can't see. Never saved, so none outlives the evening.
 */
public class PitEntity extends PathfinderMob implements Enemy {
    /** Health, speed, harm, how often it may do it, and how much worse a blow is when you've got it where you want it. */
    public enum Kind {
        GIVEN(20, 0.23, 4, 25, 2), SNUFFER(8, 0.34, 2, 30, 3), FOREMAN(44, 0.24, 7, 35, 3);

        final double health, speed;
        final float harm, weak;
        final int rest;

        Kind(double health, double speed, float harm, int rest, float weak) {
            this.health = health;
            this.speed = speed;
            this.harm = harm;
            this.rest = rest;
            this.weak = weak;
        }
    }

    private static final EntityDataAccessor<Integer> FACE = SynchedEntityData.defineId(PitEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HELPLESS = SynchedEntityData.defineId(PitEntity.class, EntityDataSerializers.BOOLEAN);
    /** Light this strong hurts the given. How long a torch keeps a snuffer busy, and how long the foreman remembers a noise. */
    private static final int BRIGHT = 9, CHEWS = 90, REMEMBERS = 70;
    /** How long any of them has before it goes back down. */
    private static final int LASTS = 20 * 240;

    /** They stand there for a moment first, so you can hear what's coming. */
    private int still = 40;
    private int age, rest, repath, chewing, bolt, heard;
    private Vec3 noise;

    public PitEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        xpReward = switch (kind()) {
            case GIVEN -> 8;
            case SNUFFER -> 5;
            case FOREMAN -> 25;
        };
    }

    public static AttributeSupplier.Builder createAttributes(Kind kind) {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, kind.health).add(Attributes.MOVEMENT_SPEED, kind.speed).add(Attributes.FOLLOW_RANGE, 40)
                .add(Attributes.STEP_HEIGHT, 1).add(Attributes.KNOCKBACK_RESISTANCE, kind == Kind.FOREMAN ? 0.8 : 0).add(Attributes.ATTACK_DAMAGE, kind.harm);
    }

    public Kind kind() {
        return getType() == Things.SNUFFER ? Kind.SNUFFER : getType() == Things.FOREMAN ? Kind.FOREMAN : Kind.GIVEN;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FACE, 0);
        builder.define(HELPLESS, false);
    }

    /** Whose face it has, and something to carry. */
    public void dress(int face) {
        entityData.set(FACE, face);
        if (kind() != Kind.SNUFFER) setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(kind() == Kind.FOREMAN ? Items.IRON_SHOVEL : random.nextInt(3) == 0 ? Items.IRON_PICKAXE : Items.STONE_PICKAXE));
    }

    public int face() {
        return Math.floorMod(entityData.get(FACE), TownsfolkEntity.FACES);
    }

    /** Where you want it: in the light, busy with a torch, or listening to nothing. */
    public boolean helpless() {
        return entityData.get(HELPLESS);
    }

    // ---------------------------------------------------------------- what they do

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        rest--;
        if (++age > LASTS || !Monsters.welcome(level, this)) {
            sink(level);
            return;
        }
        LivingEntity prey = prey(level);
        entityData.set(HELPLESS, switch (kind()) {
            case GIVEN -> dazzled(level);
            case SNUFFER -> chewing > 0;
            case FOREMAN -> heard <= 0;
        });
        if (still > 0 && --still > 0) return;
        // When he comes himself, they stop where they are and look at the floor.
        if (prey instanceof ServerPlayer player && Monsters.waits(player)) {
            getNavigation().stop();
            return;
        }
        switch (kind()) {
            case GIVEN -> go(prey, helpless() ? 0.55 : 1);
            case SNUFFER -> snuff(level, prey);
            case FOREMAN -> listen(level, prey);
        }
        if (prey != null && rest <= 0 && chewing <= 0 && (kind() != Kind.FOREMAN || heard > 0) && isWithinMeleeAttackRange(prey) && hasLineOfSight(prey)) strike(level, prey);
    }

    /** Whoever's nearest: a player, or one of the ones helping them who has got in the way. */
    private LivingEntity prey(ServerLevel level) {
        LivingEntity near = null;
        for (ServerPlayer player : level.players()) if (canAttack(player) && distanceTo(player) < 40 && (near == null || distanceTo(player) < distanceTo(near))) near = player;
        if (getLastHurtByMob() instanceof HelperEntity helper && canAttack(helper) && distanceTo(helper) < 6 && (near == null || distanceTo(helper) < distanceTo(near))) near = helper;
        setTarget(near);
        return near;
    }

    /** Peaceful or not. They're the reason for the mod's own kind of harm. */
    @Override
    public boolean canAttack(LivingEntity target) {
        return target.canBeSeenAsEnemy() && target.isAlive() && (target instanceof Player || target instanceof HelperEntity helper && !helper.isHollow());
    }

    private void go(LivingEntity prey, double pace) {
        if (prey == null) return;
        getLookControl().setLookAt(prey, 30, 30);
        if (--repath > 0) return;
        repath = 8 + random.nextInt(5);
        getNavigation().moveTo(prey, pace);
    }

    /** Lamps, torches in the wall, or one in your hand. Not the sky: they only come when that's dark. */
    private boolean dazzled(ServerLevel level) {
        if (level.getBrightness(LightLayer.BLOCK, blockPosition()) >= BRIGHT) return true;
        for (Player player : level.players()) if (distanceTo(player) < 5 && !player.isSpectator()) for (InteractionHand hand : InteractionHand.values()) if (Monsters.light(player.getItemInHand(hand))) return true;
        return false;
    }

    /** A torch thrown down is the best thing it's ever seen. After that, lamps. After that, ankles. */
    private void snuff(ServerLevel level, LivingEntity prey) {
        if (chewing > 0) {
            getNavigation().stop();
            if (--chewing % 6 == 0) {
                level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.2, getZ(), 2, 0.15, 0.05, 0.15, 0.01);
                level.playSound(null, blockPosition(), Things.CHITTER, SoundSource.HOSTILE, 0.5f, 1.5f);
            }
            return;
        }
        // Only one somebody threw: never what's fallen from a player who died.
        ItemEntity torch = level.getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(12, 4, 12), e -> e.getItem().is(Items.TORCH) && e.getOwner() instanceof Player).stream()
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (torch != null) {
            if (distanceTo(torch) < 1.2) {
                ItemStack left = torch.getItem().copy();
                left.shrink(1);
                if (left.isEmpty()) torch.discard();
                else torch.setItem(left);
                chewing = CHEWS;
                bolt = 0;
            } else if (--repath <= 0) {
                repath = 5;
                getNavigation().moveTo(torch, 1.2);
            }
            return;
        }
        if (bolt > 0) {
            if (--bolt % 15 == 14 && prey != null) {
                Vec3 to = DefaultRandomPos.getPosAway(this, 10, 4, prey.position());
                if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 1.25);
            }
            return;
        }
        BlockPos lamp = Mine.in(this) ? Mine.lampNear(level, blockPosition()) : null;
        if (lamp == null) {
            go(prey, 1);
        } else if (lamp.closerToCenterThan(position(), 3.2)) {
            Mine.snuff(level, lamp);
        } else if (--repath <= 0) {
            repath = 10;
            if (!getNavigation().moveTo(lamp.getX() + 0.5, lamp.getY() - 2, lamp.getZ() + 0.5, 1.1)) go(prey, 1);
        }
    }

    /** It goes to where the last noise was. Standing still makes none, and nor does creeping. */
    private void listen(ServerLevel level, LivingEntity prey) {
        heard--;
        if (prey != null && noisy(prey)) {
            if (heard <= 0) level.playSound(null, blockPosition(), Things.WHISTLE, SoundSource.HOSTILE, 1.6f, 1.15f);
            heard = REMEMBERS;
            noise = prey.position();
        }
        if (heard > 0) {
            getLookControl().setLookAt(noise.x, noise.y + 1.4, noise.z);
            if (--repath <= 0) {
                repath = 8;
                getNavigation().moveTo(noise.x, noise.y, noise.z, 1.25);
            }
        } else if (getNavigation().isDone() && --repath <= 0) {
            repath = 40 + random.nextInt(40);
            Vec3 to = DefaultRandomPos.getPos(this, 8, 3);
            if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 0.6);
        }
    }

    private boolean noisy(LivingEntity prey) {
        if (!(prey instanceof ServerPlayer player)) return true;
        double far = distanceTo(player);
        if (getLastHurtByMob() == player && tickCount - getLastHurtByMobTimestamp() < 10) return true;
        return !player.isCrouching() && player.getKnownMovement().horizontalDistanceSqr() > 1e-3 && far < (player.isSprinting() ? 30 : 18);
    }

    private void strike(ServerLevel level, LivingEntity prey) {
        rest = kind().rest;
        swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        prey.hurtServer(level, Things.hurt(this), Monsters.harm(level, kind().harm));
        if (kind() == Kind.SNUFFER) bolt = 45;
    }

    // ---------------------------------------------------------------- what's done to them

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean weak = helpless() && source.getEntity() != null;
        if (weak) {
            damage *= kind().weak;
            level.sendParticles(ParticleTypes.CRIT, getX(), getY(0.7), getZ(), 14, 0.3, 0.3, 0.3, 0.3);
            level.sendParticles(ParticleTypes.SMOKE, getX(), getY(0.7), getZ(), 10, 0.2, 0.3, 0.2, 0.02);
        }
        if (!super.hurtServer(level, source, damage)) return false;
        still = 0;
        chewing = 0;
        if (kind() == Kind.FOREMAN && source.getEntity() instanceof LivingEntity by) {
            heard = REMEMBERS;
            noise = by.position();
        }
        return true;
    }

    /** Back into the ground, with nothing to show for it. */
    public void sink(ServerLevel level) {
        if (isRemoved()) return;
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY(0.4), getZ(), 14, 0.3, 0.3, 0.3, 0.01);
        level.playSound(null, blockPosition(), Things.DUST, SoundSource.HOSTILE, 0.7f, 1.1f);
        discard();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return chewing > 0 ? null : warning(kind());
    }

    /** What you hear first. */
    public static SoundEvent warning(Kind kind) {
        return switch (kind) {
            case GIVEN -> Things.DRAG;
            case SNUFFER -> Things.CHITTER;
            case FOREMAN -> Things.WHISTLE;
        };
    }

    @Override
    public int getAmbientSoundInterval() {
        return kind() == Kind.FOREMAN ? 200 : 90;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return kind() == Kind.SNUFFER ? Things.CHITTER : Things.BREATH;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return kind() == Kind.SNUFFER ? Things.LAMP_POP : Things.DUST;
    }

    @Override
    public float getVoicePitch() {
        return (kind() == Kind.FOREMAN ? 0.8f : 1) * super.getVoicePitch();
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (kind() == Kind.SNUFFER) super.playStepSound(pos, state);
        else playSound(Things.STEP, kind() == Kind.FOREMAN ? 0.9f : 0.35f, kind() == Kind.FOREMAN ? 0.75f : 1.2f);
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    public static List<PitEntity> all(ServerLevel level) {
        List<PitEntity> all = new java.util.ArrayList<>();
        for (EntityType<PitEntity> type : List.of(Things.GIVEN, Things.SNUFFER, Things.FOREMAN)) all.addAll(level.getEntities(type, Entity::isAlive));
        return all;
    }
}
