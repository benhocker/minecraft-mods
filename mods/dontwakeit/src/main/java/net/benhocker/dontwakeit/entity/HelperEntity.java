package net.benhocker.dontwakeit.entity;

import java.util.EnumSet;
import java.util.UUID;

import net.benhocker.dontwakeit.Haunt;
import net.benhocker.dontwakeit.HelpState.Member;
import net.benhocker.dontwakeit.Helpers;
import net.benhocker.dontwakeit.Spots;
import net.benhocker.dontwakeit.Things;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Somebody who looks like another player. Only a body for a {@link Member}: who they are, and everything they carry, is kept
 * there. Never saved.
 */
public class HelperEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> WHO = SynchedEntityData.defineId(HelperEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HOLLOW = SynchedEntityData.defineId(HelperEntity.class, EntityDataSerializers.BOOLEAN);
    /** Ticks it looks at you for before it goes. */
    public static final int STARES = 34;
    private static final int LOSES_INTEREST = 1800;
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private Member member;
    private UUID friend;
    /** Where it's taking you, if it is, and for how long it's been trying. */
    private BlockPos lead;
    private int led, stared, sore;

    public HelperEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        getNavigation().setCanOpenDoors(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.33).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.ATTACK_DAMAGE, 1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        goalSelector.addGoal(2, new Lead());
        goalSelector.addGoal(3, new AvoidEntityGoal<>(this, Creeper.class, 6, 1.1, 1.3));
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(5, new Follow());
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8, 0.04f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false, (target, level) -> threatens(target)));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(WHO, 0);
        builder.define(HOLLOW, false);
    }

    public void is(Member member, ServerPlayer friend) {
        this.member = member;
        this.friend = friend.getUUID();
        entityData.set(WHO, member.who);
        setCustomName(Component.literal(member.name()));
        setCustomNameVisible(true);
        dress();
    }

    public Member member() {
        return member;
    }

    public int who() {
        return entityData.get(WHO);
    }

    public boolean isHollow() {
        return entityData.get(HOLLOW);
    }

    /** It isn't pretending any more, and in a moment it isn't there. */
    public void hollow() {
        entityData.set(HOLLOW, true);
        lead = null;
        getNavigation().stop();
        setNoAi(true);
    }

    private ServerPlayer friend() {
        return friend != null && level().getPlayerByUUID(friend) instanceof ServerPlayer player && player.isAlive() && !player.isSpectator() ? player : null;
    }

    // ---------------------------------------------------------------- what they do

    /** Things that want to hurt you, or would if they saw you. Only the game's own: other mods' monsters have rules of their own. */
    private boolean threatens(LivingEntity target) {
        ServerPlayer player = friend();
        if (!(target instanceof Mob mob)) return false;
        boolean angry = player != null && mob.getTarget() == player || mob.getTarget() == this;
        return angry || target instanceof Enemy && !(target instanceof NeutralMob) && distanceTo(target) < 12 && (player == null || player.distanceTo(target) < 14);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && target instanceof Mob && !(target instanceof HelperEntity) && !(target instanceof Creeper) && !isHollow() && lead == null && target.getMaxHealth() <= 100
                && BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getNamespace().equals("minecraft");
    }

    /** After you, not on top of you, and never left behind. */
    private final class Follow extends Goal {
        private int repath, lost;

        Follow() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            ServerPlayer player = friend();
            return member != null && member.waiting == null && player != null && distanceTo(player) > 5;
        }

        @Override
        public boolean canContinueToUse() {
            ServerPlayer player = friend();
            return member.waiting == null && player != null && distanceTo(player) > 3;
        }

        @Override
        public void stop() {
            getNavigation().stop();
            lost = 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            ServerPlayer player = friend();
            double far = distanceTo(player);
            getLookControl().setLookAt(player, 10, getMaxHeadXRot());
            if (--repath > 0) return;
            repath = 10;
            boolean way = getNavigation().moveTo(player, far > 8 ? 1.25 : 1) && getNavigation().getPath().canReach();
            lost = way && far < 24 ? 0 : lost + 10;
            if (far > 40 || lost > 60 && !Spots.seen(player, getEyePosition())) catchUp(player);
        }

        private void catchUp(ServerPlayer player) {
            BlockPos at = Spots.stand(player.level(), player, 4, 14, 100, true);
            if (at == null) return;
            lost = 0;
            teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            getNavigation().stop();
        }
    }

    /** Ahead of you, and not too far ahead. */
    private final class Lead extends Goal {
        Lead() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return lead != null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            ServerPlayer player = friend();
            if (player == null || ++led > LOSES_INTEREST) {
                lead = null;
                if (player != null) Helpers.gaveUp(player, member);
                return;
            }
            double far = distanceTo(player);
            boolean there = lead.closerToCenterThan(position(), 2.5);
            if (there || far > 14) {
                getNavigation().stop();
                getLookControl().setLookAt(player, 30, 30);
                if (there && far < 9 && hasLineOfSight(player)) Helpers.turn(player, member, true);
            } else if (led % 10 == 0 || getNavigation().isDone()) {
                getNavigation().moveTo(lead.getX() + 0.5, lead.getY(), lead.getZ() + 0.5, 0.95);
            }
        }
    }

    public boolean leading() {
        return lead != null;
    }

    /** Starts off towards somewhere. False if there's no way there. */
    public boolean lead(BlockPos to) {
        var path = getNavigation().createPath(to, 1);
        if (path == null || !path.canReach()) return false;
        lead = to;
        led = 0;
        setTarget(null);
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel)) return;
        if (isHollow()) {
            ServerPlayer player = friend();
            if (player != null) lookAt(player, 180, 180);
            if (++stared > STARES) discard();
        } else if (!isDeadOrDying() && (member == null || member.body != this && tickCount > 1)) {
            discard();      // left over from somewhere
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount % 20 == 0) dress();
        if (tickCount % 80 == 0) heal(1);
    }

    // shortcut: what they wear and wield is a copy of what's in the bag, so it never wears out; damage the bag's own if that feels like cheating
    /** The best of what's in their bag, on. */
    private void dress() {
        for (EquipmentSlot slot : WORN) wear(slot, true);
        wear(EquipmentSlot.MAINHAND, false);
    }

    private void wear(EquipmentSlot slot, boolean armor) {
        ItemStack best = ItemStack.EMPTY;
        double most = 0;
        for (ItemStack stack : member.bag.getItems()) {
            if (stack.isEmpty() || getEquipmentSlotForItem(stack) != slot) continue;
            double good = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).compute(armor ? Attributes.ARMOR : Attributes.ATTACK_DAMAGE, 0, slot);
            if (good <= most) continue;
            most = good;
            best = stack;
        }
        if (!ItemStack.matches(getItemBySlot(slot), best)) setItemSlot(slot, best.copy());
    }

    // ---------------------------------------------------------------- what's done to them

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.OFF_HAND || isHollow()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer visitor) Helpers.talk(visitor, this);
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (isHollow()) return false;
        if (source.getEntity() instanceof ServerPlayer player) {
            if (tickCount > sore && member != null) {
                sore = tickCount + 100;
                player.sendSystemMessage(Component.literal("<" + member.name() + "> ow. it's me"));
            }
            return false;
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    public void die(DamageSource source) {
        boolean first = !dead;
        super.die(source);
        if (first && dead && member != null && member.body == this && level() instanceof ServerLevel) Helpers.died(this, member);
    }

    /** It all stays in their bag. */
    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {}

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // Once in a while, one of them has his boots on.
        if (member != null && level() instanceof ServerLevel level && random.nextInt(14) == 0 && Helpers.isFake(level, member)) playSound(Things.STEP, 0.5f, 1);
        else super.playStepSound(pos, state);
    }
}
