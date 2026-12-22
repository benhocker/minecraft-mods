package net.benhocker.dontwakeit.entity;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** As much of the sleeper as anybody sees: one eye, set in the rock. It opens, looks, and shuts. Never saved. */
public class EyeEntity extends Entity {
    /** When it opens, when it starts to shut, and when it's gone, in ticks. */
    public static final int OPENS = 18, SHUTS = 80, GONE = 100;

    public EyeEntity(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && tickCount > GONE) discard();
    }

    /** 0 shut to 1 wide open. */
    public static float open(float age) {
        return Math.clamp(Math.min((age - OPENS) / 5, (GONE - 4 - age) / 12), 0, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}
}
