package net.benhocker.hollowreef.entity;

import net.benhocker.hollowreef.dialogue.Dialogue;
import net.benhocker.hollowreef.dialogue.Talker;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A fish with opinions. Lives in the diner aquarium. Swims like a cod (vanilla fish movement);
 * can't be scooped into a bucket, right-click talks instead.
 */
public class TalkingFishEntity extends AbstractFish implements Talker {
    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(TalkingFishEntity.class, EntityDataSerializers.INT);

    public TalkingFishEntity(EntityType<? extends AbstractFish> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createFishAttributes() {
        return AbstractFish.createAttributes()
                .add(Attributes.MAX_HEALTH, 6.0);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 6.0f));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0);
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
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return false;
    }

    @Override
    public ItemStack getBucketItemStack() {
        return ItemStack.EMPTY;
    }

    @Override
    protected SoundEvent getFlopSound() {
        return SoundEvents.COD_FLOP;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!level().isClientSide()) {
            player.sendSystemMessage(Dialogue.format(persona(), Dialogue.line(persona(), player, getRandom())));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public Dialogue.Persona persona() {
        return Dialogue.fish(getVariant());
    }

    @Override
    public RandomSource talkRandom() {
        return getRandom();
    }
}
