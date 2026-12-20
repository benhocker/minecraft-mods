package net.benhocker.hollowreef.entity;

import net.benhocker.hollowreef.HollowReef;
import net.benhocker.hollowreef.dialogue.Dialogue;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A diner customer: walks to a seat, orders one dish, waits until served, pays in emeralds
 * when handed the right item, then walks back out.
 */
public class DinerCustomerEntity extends PathfinderMob {
    public static final int ORDER_BURGER = 0;
    public static final int ORDER_PATTY = 1;

    private static final int STATE_SEATING = 0;
    private static final int STATE_WAITING = 1;
    private static final int STATE_LEAVING = 2;

    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(DinerCustomerEntity.class, EntityDataSerializers.INT);

    private int order = ORDER_BURGER;
    private int state = STATE_SEATING;
    private int stateTicks;
    private int nameTimer;
    private BlockPos seat = BlockPos.ZERO;
    private BlockPos exit = BlockPos.ZERO;

    public DinerCustomerEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createCustomerAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25);
    }

    public void init(int order, int variant, BlockPos seat, BlockPos exit) {
        this.order = order;
        this.seat = seat;
        this.exit = exit;
        setVariant(variant);
        setCustomNameVisible(true);
        updateName();
    }

    public BlockPos getSeat() {
        return seat;
    }

    public int getVariant() {
        return this.entityData.get(VARIANT);
    }

    public void setVariant(int variant) {
        this.entityData.set(VARIANT, variant);
    }

    private Item wanted() {
        return order == ORDER_BURGER ? HollowReef.REEF_BURGER : HollowReef.COOKED_PATTY;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 6.0f));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0);
    }

    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return false;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        stateTicks++;

        if (state == STATE_SEATING) {
            walkTo(seat);
            if (distanceToSqr(seat.getX() + 0.5, seat.getY(), seat.getZ() + 0.5) < 2.25) {
                state = STATE_WAITING;
                stateTicks = 0;
                getNavigation().stop();
            } else if (stateTicks > 300) {
                // Stuck: snap to the seat so the order isn't lost.
                teleportTo(seat.getX() + 0.5, seat.getY(), seat.getZ() + 0.5);
            }
        } else if (state == STATE_WAITING) {
            // No patience timer: customers wait until served.
        } else {
            walkTo(exit);
            if (stateTicks > 600
                    || distanceToSqr(exit.getX() + 0.5, exit.getY(), exit.getZ() + 0.5) < 4.0) {
                discard();
                return;
            }
        }

        if (++nameTimer >= 20) {
            nameTimer = 0;
            updateName();
        }
    }

    private void walkTo(BlockPos target) {
        if (this.tickCount % 10 == 0) {
            getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0);
        }
    }

    private void updateName() {
        MutableComponent name;
        if (state == STATE_WAITING) {
            name = Component.literal("Wants: ").append(wanted().getName(new ItemStack(wanted())));
        } else if (state == STATE_LEAVING) {
            name = Component.literal("Leaving");
        } else {
            name = Component.literal("Customer");
        }
        setCustomName(name);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide()) return InteractionResult.SUCCESS;

        if (state != STATE_WAITING) {
            player.sendSystemMessage(Dialogue.format("Customer",
                    state == STATE_SEATING ? "Just getting settled in..." : "Too late. I'm leaving."));
            return InteractionResult.SUCCESS;
        }

        ItemStack held = player.getMainHandItem();
        if (!held.is(wanted())) {
            player.sendSystemMessage(Dialogue.format("Customer",
                    "I ordered the " + new ItemStack(wanted()).getHoverName().getString()
                            + ". Hold it in your hand and click me."));
            return InteractionResult.SUCCESS;
        }

        held.shrink(1);
        int pay = order == ORDER_BURGER ? 2 : 1;
        boolean tip = getRandom().nextInt(4) == 0;
        if (tip) pay++;
        ItemStack emeralds = new ItemStack(Items.EMERALD, pay);
        if (!player.getInventory().add(emeralds)) {
            player.drop(emeralds, false, Prediction.SERVER_ONLY);
        }
        player.giveExperiencePoints(order == ORDER_BURGER ? 6 : 3);
        if (order == ORDER_BURGER) {
            // A served burger counts toward waking the Head Cook, same as eating one.
            player.awardStat(Stats.ITEM_USED.get(HollowReef.REEF_BURGER));
        }
        player.sendSystemMessage(Dialogue.format("Customer",
                tip ? "Delicious! Keep the extra. (+" + pay + " emeralds)" : "Perfect. (+" + pay + " emeralds)"));

        state = STATE_LEAVING;
        stateTicks = 0;
        updateName();
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Variant", getVariant());
        output.putInt("Order", order);
        output.putInt("State", state);
        output.putLong("Seat", seat.asLong());
        output.putLong("Exit", exit.asLong());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(input.getIntOr("Variant", 0));
        order = input.getIntOr("Order", ORDER_BURGER);
        state = input.getIntOr("State", STATE_SEATING);
        seat = BlockPos.of(input.getLongOr("Seat", 0L));
        exit = BlockPos.of(input.getLongOr("Exit", 0L));
        setCustomNameVisible(true);
    }
}
