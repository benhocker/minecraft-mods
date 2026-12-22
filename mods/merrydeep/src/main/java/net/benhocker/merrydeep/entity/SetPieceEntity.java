package net.benhocker.merrydeep.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.benhocker.merrydeep.Merrydeep;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Something big that isn't really there: the face behind a front door, the hand in a pudding, the sun
 * coming down. Which one is the entity type; the client works out the rest from its age. Only for
 * show: it can't touch, block or be clicked, and the town's own blocks never change.
 */
public class SetPieceEntity extends Entity {
    /** Ticks from appearing to gone. The hand's is counted from when it comes out. */
    public static final int DOOR_LIFE = 27, HAND_LIFE = 28, SUN_FALL = 7, SUN_LIFE = 46, BAG_FALL = 5, BAG_LIFE = 44, CUTOUT_LIFE = 36;
    private static final int LONGEST = 200;
    private static final EntityDataAccessor<Integer> DETAIL = SynchedEntityData.defineId(SetPieceEntity.class, EntityDataSerializers.INT);

    public SetPieceEntity(EntityType<? extends SetPieceEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** For the door, which house. For the hand, how many ticks the pudding trembles first. */
    public int detail() {
        return this.entityData.get(DETAIL);
    }

    public void setDetail(int detail) {
        this.entityData.set(DETAIL, detail);
    }

    @Override
    public void tick() {
        super.tick();
        // Scares takes these away itself; this is for anything that stops it from getting there.
        if (!level().isClientSide() && tickCount > LONGEST && getType() != Merrydeep.SPOTLIGHT) discard();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DETAIL, 0);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }
}
