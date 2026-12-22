package net.benhocker.merrydeep.entity;

import net.benhocker.merrydeep.Merrydeep;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * One of the Audience: a felt fish person who stands by the path and waves when you come near.
 * The same class, as entity types that are never saved, is the face that appears in front of you, the
 * ones standing round you when the lights come back, and the one dressed as you.
 */
public class AudienceEntity extends PathfinderMob {
    public static final int VARIANTS = 4;
    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(AudienceEntity.class, EntityDataSerializers.INT);

    /** Not saved, so whatever happens they come back waving. */
    public enum Mood { CALM, FROZEN, STARING, HIDDEN }

    private static final EntityDataAccessor<Integer> MOOD =
            SynchedEntityData.defineId(AudienceEntity.class, EntityDataSerializers.INT);
    /** Client side: the moment the animation stopped at while frozen, or -1. */
    public float stoppedAt = -1;

    /** Where they stood before they started creeping, or null if they never have. */
    private Vec3 home;
    private int held;

    public AudienceEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new LookAtPlayerGoal(this, Player.class, 12f, 1f));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0);
        builder.define(MOOD, 0);
    }

    public Mood getMood() {
        return Mood.values()[this.entityData.get(MOOD)];
    }

    public void setMood(Mood mood) {
        this.entityData.set(MOOD, mood.ordinal());
    }

    @Override
    public boolean isEffectiveAi() {
        return super.isEffectiveAi() && getMood() == Mood.CALM;
    }

    @Override
    public boolean isPickable() {
        return false;   // nothing to do with them, and they'd get between you and things that matter
    }

    @Override
    public void tick() {
        super.tick();
        if (held > 0 && --held == 0 && getMood() == Mood.FROZEN) setMood(Mood.CALM);
        // Scares takes the extras away itself; this is for anything that stops it from getting there.
        if (getType() != Merrydeep.AUDIENCE && getType() != Merrydeep.AUDIENCE_SEATED && !level().isClientSide() && tickCount > 500) discard();
    }

    /** Holds still for a while, then goes on. */
    public void hold(int ticks) {
        if (getMood() != Mood.CALM) return;
        setMood(Mood.FROZEN);
        held = ticks;
    }

    public void leaveHome() {
        if (home == null) home = position();
    }

    public void goHome() {
        if (home != null) setPos(home);
        home = null;
    }

    public int getVariant() {
        return this.entityData.get(VARIANT);
    }

    public void setVariant(int variant) {
        this.entityData.set(VARIANT, variant);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Variant", getVariant());
        if (home != null) {
            output.putDouble("HomeX", home.x);
            output.putDouble("HomeY", home.y);
            output.putDouble("HomeZ", home.z);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(input.getIntOr("Variant", 0));
        double y = input.getDoubleOr("HomeY", -1);
        home = y < 0 ? null : new Vec3(input.getDoubleOr("HomeX", 0), y, input.getDoubleOr("HomeZ", 0));
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return false;
    }
}
