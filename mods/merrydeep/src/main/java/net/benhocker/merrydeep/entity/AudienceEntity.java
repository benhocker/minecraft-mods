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
        return super.isPickable() && getType() == Merrydeep.AUDIENCE;
    }

    @Override
    public void tick() {
        super.tick();
        // Scares takes the extras away itself; this is for anything that stops it from getting there.
        if (getType() != Merrydeep.AUDIENCE && !level().isClientSide() && tickCount > 500) discard();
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
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(input.getIntOr("Variant", 0));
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
