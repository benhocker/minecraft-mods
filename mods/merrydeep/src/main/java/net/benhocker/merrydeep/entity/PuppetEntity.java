package net.benhocker.merrydeep.entity;

import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.Missions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Everyone else in the cast: Coco, Mr. Thimble, Gale, the salon's customers, the runaway clocks, and
 * the two who only turn up when something is wrong. They stand where the errands put them; the
 * errands decide everything they do.
 */
public class PuppetEntity extends PathfinderMob {
    /** Moods for the customers. The others use 0 and 1. */
    public static final int WIG = 1, EMPTY = 2;
    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(PuppetEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(PuppetEntity.class, EntityDataSerializers.INT);

    public PuppetEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new LookAtPlayerGoal(this, Player.class, 10f, 1f) {
            @Override
            public boolean canUse() {
                return isGiver() && super.canUse();
            }
        });
    }

    /** Coco, Mr. Thimble or Gale. */
    public boolean isGiver() {
        return getType() == Merrydeep.COCO || getType() == Merrydeep.THIMBLE || getType() == Merrydeep.GALE;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0);
        builder.define(MOOD, 0);
    }

    public int getVariant() {
        return this.entityData.get(VARIANT);
    }

    public void setVariant(int variant) {
        this.entityData.set(VARIANT, variant);
    }

    public int getMood() {
        return this.entityData.get(MOOD);
    }

    public void setMood(int mood) {
        this.entityData.set(MOOD, mood);
    }

    /** Puts it somewhere, facing a way, all of it at once. */
    public void pose(double x, double y, double z, float yaw) {
        setPos(x, y, z);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) Missions.click(serverPlayer, this);
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean isPickable() {
        return super.isPickable() && getType() != Merrydeep.LAST_CARRIER && getType() != Merrydeep.ROPE_THING;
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
