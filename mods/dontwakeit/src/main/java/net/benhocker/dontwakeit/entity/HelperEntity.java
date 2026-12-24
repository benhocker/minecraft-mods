package net.benhocker.dontwakeit.entity;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.benhocker.dontwakeit.Crafts;
import net.benhocker.dontwakeit.Digs;
import net.benhocker.dontwakeit.Haunt;
import net.benhocker.dontwakeit.HelpState.Member;
import net.benhocker.dontwakeit.Helpers;
import net.benhocker.dontwakeit.Meals;
import net.benhocker.dontwakeit.Mine;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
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
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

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
    /** Ticks left of being after the player, of keeping out of a fight, and of a mouthful. */
    private int angry, back, eating;
    /** Whether they're only keeping back until they've got over it. */
    private boolean mending;
    private int hurtSaid, forage, crafted;
    /** What's in their hand if it isn't what they'd fight with. Only ever a copy. */
    private ItemStack holding = ItemStack.EMPTY;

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
        goalSelector.addGoal(3, new FallBack());
        goalSelector.addGoal(4, new Shoot());
        goalSelector.addGoal(5, new MeleeAttackGoal(this, 1.15, true) {
            private int next;

            @Override
            protected boolean isTimeToAttack() {
                return tickCount >= next;
            }

            /** A sword's quicker than an axe. Not against you, though. */
            @Override
            protected void resetAttackCooldown() {
                super.resetAttackCooldown();
                next = tickCount + (getMainHandItem().is(ItemTags.SWORDS) && angry == 0 ? 13 : 20);
            }
        });
        goalSelector.addGoal(6, new Forage());
        goalSelector.addGoal(7, new Craft());
        goalSelector.addGoal(8, new Dig());
        goalSelector.addGoal(9, new Follow());
        goalSelector.addGoal(9, new Stay());
        goalSelector.addGoal(10, new LookAtPlayerGoal(this, Player.class, 8, 0.04f));
        goalSelector.addGoal(11, new RandomLookAroundGoal(this));
        targetSelector.addGoal(0, new Defend());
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
        angry = 0;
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
        if (isHollow() || back > 0) return false;
        // Peaceful or not: this isn't about the difficulty.
        if (target instanceof Player) return angry > 0 && target == friend() && target.canBeSeenAsEnemy();
        if (target instanceof HelperEntity other) return target != this && (angry > 0 || other.angry > 0) && target.isAlive();
        if (angry > 0) return false;
        return super.canAttack(target) && target instanceof Mob && !(target instanceof Creeper) && lead == null && target.getMaxHealth() <= 100
                && BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getNamespace().equals("minecraft") || target instanceof PitEntity && lead == null && super.canAttack(target);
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
            if (player == null) return;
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

    /** Between you and whoever's trying to hurt you, and in on whoever you're fighting. */
    private final class Defend extends Goal {
        private LivingEntity foe;

        @Override
        public boolean canUse() {
            ServerPlayer player = friend();
            if (player == null || angry > 0 || distanceTo(player) > 24) return false;
            LivingEntity at = player.getLastHurtByMob(), by = player.getLastHurtMob();
            foe = at != null && at.isAlive() && player.tickCount - player.getLastHurtByMobTimestamp() < 100 ? at
                    : by instanceof Enemy && by.isAlive() && player.tickCount - player.getLastHurtMobTimestamp() < 100 ? by : null;
            return foe != null && foe != getTarget() && canAttack(foe);
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            setTarget(foe);
        }
    }

    /** Away from whatever it is, for as long as it takes. */
    private final class FallBack extends Goal {
        FallBack() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return back > 0 && from() != null;
        }

        private LivingEntity from() {
            LivingEntity near = null;
            for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(12), m -> m.isAlive() && (m instanceof Enemy && !(m instanceof NeutralMob) || m.getTarget() == HelperEntity.this || m.getTarget() != null && m.getTarget() == friend()))) {
                if (near == null || distanceTo(mob) < distanceTo(near)) near = mob;
            }
            return near;
        }

        @Override
        public void tick() {
            if (!getNavigation().isDone() && tickCount % 20 != 0) return;
            LivingEntity from = from();
            Vec3 to = from == null ? null : DefaultRandomPos.getPosAway(HelperEntity.this, 14, 6, from.position());
            if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 1.35);
        }
    }

    private ItemStack bow() {
        for (ItemStack stack : member.bag.getItems()) if (stack.is(Items.BOW)) return stack;
        return ItemStack.EMPTY;
    }

    /** From where they are, if they've a bow and arrows, and you aren't in the way. */
    private final class Shoot extends Goal {
        private int drawn;

        Shoot() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            if (target == null || !target.isAlive() || target instanceof Player || target instanceof HelperEntity || member == null || eating > 0) return false;
            double far = distanceTo(target);
            return far > 5 && far < 20 && !bow().isEmpty() && member.bag.hasAnyMatching(s -> s.getItem() instanceof ArrowItem) && hasLineOfSight(target) && clear(target);
        }

        private boolean clear(LivingEntity target) {
            Vec3 way = target.getEyePosition().subtract(getEyePosition());
            for (LivingEntity other : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().expandTowards(way).inflate(1.5), e -> e != target && e != HelperEntity.this && !(e instanceof Enemy))) {
                double along = Math.clamp(other.getEyePosition().subtract(getEyePosition()).dot(way) / way.lengthSqr(), 0, 1);
                if (getEyePosition().add(way.scale(along)).distanceTo(other.getEyePosition()) < 1.8) return false;
            }
            return true;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            drawn = 0;
            getNavigation().stop();
            hold(bow());
        }

        @Override
        public void stop() {
            stopUsingItem();
            hold(ItemStack.EMPTY);
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null) return;
            getLookControl().setLookAt(target, 30, 30);
            if (++drawn == 8) startUsingItem(InteractionHand.MAIN_HAND);
            if (drawn < 30) return;
            drawn = 0;
            stopUsingItem();
            ItemStack one = Digs.one(member, s -> s.getItem() instanceof ArrowItem);
            if (one.isEmpty() || !(level() instanceof ServerLevel level)) return;
            AbstractArrow arrow = ProjectileUtil.getMobArrow(HelperEntity.this, one, 1.8f, getMainHandItem());
            arrow.pickup = AbstractArrow.Pickup.ALLOWED;
            double x = target.getX() - getX(), y = target.getY(0.3333333333333333) - arrow.getY(), z = target.getZ() - getZ();
            arrow.shoot(x, y + Math.hypot(x, z) * 0.2, z, 1.6f, 4);
            level.addFreshEntity(arrow);
            playSound(SoundEvents.ARROW_SHOOT, 1, 1);
        }
    }

    /** Back to where they were told to wait, on foot if it isn't far. */
    private final class Stay extends Goal {
        private int walked;

        Stay() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return member != null && member.waiting != null && member.waiting.dimension().equals(level().dimension()) && !member.waiting.pos().closerToCenterThan(position(), 2.5);
        }

        @Override
        public void start() {
            walked = 0;
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }

        @Override
        public void tick() {
            if (member.waiting == null) return;
            BlockPos to = member.waiting.pos();
            if (walked++ % 10 == 0) getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 1);
            // A long way, or no way: when nobody's looking they've gone, and they're there when you are.
            ServerPlayer player = friend();
            if (walked > 100 && player != null && (walked > 600 || !to.closerToCenterThan(position(), 48)) && !Spots.seen(player, getEyePosition())) discard();
        }
    }

    /** What they were asked to get, as long as you're about. */
    private final class Dig extends Goal {
        private final Set<BlockPos> not = new HashSet<>();
        private BlockPos target, from, at;
        private float done;
        private int look, tried;

        Dig() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            ServerPlayer player = friend();
            if (member == null || member.job == null || member.craft != null && member.craft.own || angry > 0 || eating > 0 || player == null || distanceTo(player) > 24 || Mine.in(HelperEntity.this) || tickCount < look) return false;
            look = tickCount + 30;
            if (not.size() > 200) not.clear();
            Digs.Find find = Digs.find(HelperEntity.this, player, member.job.want, not);
            if (find == null) {
                Digs.none(player, member);
                return false;
            }
            target = find.pos();
            from = find.from();
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            ServerPlayer player = friend();
            return target != null && member.job != null && player != null && distanceTo(player) < 30 && eating == 0 && angry == 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            tried = 0;
            at = null;
        }

        @Override
        public void stop() {
            if (at != null) level().destroyBlockProgress(getId(), at, -1);
            at = target = null;
            getNavigation().stop();
            hold(ItemStack.EMPTY);
        }

        private void giveUp() {
            not.add(target);
            target = null;
        }

        @Override
        public void tick() {
            ServerPlayer player = friend();
            if (target == null || member.job == null || player == null) return;      // goals are asked whether they're done only every other tick
            BlockState wanted = level().getBlockState(target);
            if (!Digs.wants(member.job.want, wanted)) {
                target = null;
                return;
            }
            Vec3 middle = Vec3.atCenterOf(target);
            getLookControl().setLookAt(middle.x, middle.y, middle.z, 30, 60);
            if (++tried > 400) {
                giveUp();
                return;
            }
            if (getEyePosition().distanceTo(middle) >= Digs.reach(member.job.want)) {
                if (tried % 10 == 1 && !getNavigation().moveTo(from.getX() + 0.5, from.getY(), from.getZ() + 0.5, 1.05) || tried > 160) giveUp();
                return;
            }
            getNavigation().stop();
            // Whatever's in the way comes out first, if it may.
            BlockHitResult hit = level().clip(new ClipContext(getEyePosition(), middle, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, HelperEntity.this));
            BlockPos next = hit.getType() == HitResult.Type.MISS ? target : hit.getBlockPos();
            if (!next.equals(at)) {
                if (at != null) level().destroyBlockProgress(getId(), at, -1);
                at = next;
                done = 0;
                if (Digs.tool(member, level().getBlockState(at)) == -2 || !Digs.may(HelperEntity.this, player, at)) {
                    at = null;
                    giveUp();
                    return;
                }
            }
            BlockState state = level().getBlockState(at);
            int slot = Digs.tool(member, state);
            if (slot == -2) {
                giveUp();
                return;
            }
            ItemStack tool = slot < 0 ? ItemStack.EMPTY : member.bag.getItem(slot);
            hold(tool);
            float hard = state.getDestroySpeed(level(), at);
            done += hard <= 0 ? 1 : Math.max(1, tool.getDestroySpeed(state)) / hard / 30;
            if (tried % 5 == 0) {
                swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
                state.getSounds(level()).hitSound().ifPresent(sound -> playSound(sound.value(), 0.4f, 0.6f));
            }
            level().destroyBlockProgress(getId(), at, Math.min(9, (int) (done * 10)));
            if (done < 1) return;
            level().destroyBlockProgress(getId(), at, -1);
            // Things change while you're digging: a player may have come to stand on it.
            if (Digs.may(HelperEntity.this, player, at)) {
                Digs.take(HelperEntity.this, player, at);
                Digs.light(HelperEntity.this);
                member.food = Math.max(0, member.food - 0.03f);
            } else giveUp();
            at = null;
            tried = Math.min(tried, 100);
        }
    }

    /** At a table or a furnace, or on their knees with four planks; and then over to you with it. */
    private final class Craft extends Goal {
        private Crafts.Task task;
        private Crafts.Order order;
        private BlockPos at;
        private int look, done, tried;

        Craft() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private boolean free() {
            ServerPlayer player = friend();
            return member != null && angry == 0 && eating == 0 && back == 0 && player != null && distanceTo(player) < 24 && (getTarget() == null || !getTarget().isAlive());
        }

        @Override
        public boolean canUse() {
            if (tickCount < look || !free()) return false;
            look = tickCount + 5;
            task = Crafts.next(HelperEntity.this, friend());
            return task != null;
        }

        @Override
        public boolean canContinueToUse() {
            return task != null && member.craft == order && free();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            order = member.craft;
            done = tried = 0;
            crafted = tickCount;
            at = task.step() == null ? null : Crafts.place(HelperEntity.this, friend(), task);
        }

        @Override
        public void stop() {
            task = null;
            getNavigation().stop();
        }

        @Override
        public void tick() {
            ServerPlayer player = friend();
            if (task == null || player == null || member.craft != order) return;
            crafted = tickCount;
            boolean give = task.step() == null;
            Vec3 to = give ? player.position() : at == null ? null : Vec3.atCenterOf(at);
            if (to != null) getLookControl().setLookAt(to.x, to.y + (give ? 1.5 : 0), to.z, 30, 60);
            if (to != null && !(give && order.own) && position().distanceTo(to) > 3.2) {
                if (tried++ % 10 == 0) getNavigation().moveTo(to.x, to.y, to.z, 1.1);
                // It can't be got to after all, so whatever's nearest next time.
                if (tried > 200) {
                    task = null;
                    look = tickCount + 40;
                }
                return;
            }
            getNavigation().stop();
            if (give) {
                Crafts.hand(HelperEntity.this, player);
                task = null;
                return;
            }
            if (++done % 10 == 0 && done <= 40) swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            if (task.step().way().cook() > 0 && done % 30 == 0) playSound(SoundEvents.FURNACE_FIRE_CRACKLE, 0.8f, 1);
            if (done < Crafts.ticks(task)) return;
            Crafts.make(HelperEntity.this, player, task);
            task = null;
            look = 0;
        }
    }

    /** Not in the middle of making anything, nor only just. */
    public boolean idle() {
        return tickCount - crafted > 40;
    }

    /** Something to eat, that isn't anybody's. */
    private final class Forage extends Goal {
        private Meals.Find find;
        private int tried;

        Forage() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            ServerPlayer player = friend();
            if (member == null || member.food >= Meals.HUNGRY || angry > 0 || eating > 0 || player == null || distanceTo(player) > 28 || Mine.in(HelperEntity.this) || tickCount < forage) return false;
            forage = tickCount + 60;
            find = Meals.look(HelperEntity.this, player);
            if (find == null) Meals.none(player, member);
            return find != null;
        }

        @Override
        public boolean canContinueToUse() {
            ServerPlayer player = friend();
            return find != null && ++tried < 500 && find.there(level()) && player != null && distanceTo(player) < 40 && angry == 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            tried = 0;
        }

        @Override
        public void stop() {
            find = null;
            getNavigation().stop();
        }

        @Override
        public void tick() {
            if (find == null) return;
            Vec3 at = find.at();
            getLookControl().setLookAt(at.x, at.y + 0.5, at.z, 30, 30);
            if (tried % 10 == 1) getNavigation().moveTo(at.x, at.y, at.z, 1.15);
            if (position().distanceTo(at) < 2.2 && tried % 12 == 0 && Meals.get(HelperEntity.this, find)) {
                find = null;
                forage = 0;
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
        if (member == null || isHollow()) return;
        if (back > 0) back--;
        // Fit again, so back to where they're needed. Unless you told them to go.
        if (mending && (back == 0 || getHealth() >= 14)) {
            back = 0;
            mending = false;
        }
        if (tickCount % 20 == 0) dress();
        // Slowly on their feet, and a good deal quicker once they've got clear, the way somebody well fed does.
        if (tickCount % (member.food <= 6 ? 240 : back > 0 ? 20 : 80) == 0) heal(1);
        LivingEntity target = getTarget();
        if (target != null && (!target.isAlive() || distanceTo(target) > 32 || !canAttack(target))) setTarget(null);
        if (angry > 0) quarrel();
        else if (getHealth() < 7 && back == 0 && (target != null || tickCount - getLastHurtByMobTimestamp() < 60) && getLastHurtByMob() != null) {
            fallBack(400);
            mending = true;
            if (tickCount > hurtSaid && friend() != null) {
                hurtSaid = tickCount + 1200;
                Helpers.say(friend(), member, "i'm hurt. getting back");
            }
        }
        shield();
        chew();
        Meals.tick(this, level);
    }

    /** Up while something's close and there's a moment before the next swing. */
    private void shield() {
        LivingEntity target = getTarget();
        boolean up = target != null && holding.isEmpty() && eating == 0 && getOffhandItem().has(DataComponents.BLOCKS_ATTACKS) && distanceTo(target) < 5 && tickCount % 20 < 13;
        if (up && !isUsingItem()) startUsingItem(InteractionHand.OFF_HAND);
        else if (!up && isUsingItem() && getUsedItemHand() == InteractionHand.OFF_HAND) stopUsingItem();
    }

    // ---------------------------------------------------------------- eating

    private void chew() {
        if (eating == 0) {
            if (tickCount % 40 == 0 && getTarget() == null && (member.food < Meals.PECKISH || getHealth() < 14 && member.food < 20)) eatNow();
            return;
        }
        if (--eating % 4 == 0) {
            playSound(SoundEvents.GENERIC_EAT.value(), 0.4f, 0.9f + random.nextFloat() * 0.2f);
            swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        }
        if (eating > 0) return;
        Meals.eat(this);
        hold(ItemStack.EMPTY);
    }

    /** Starts on something out of their own bag. False if there's nothing in it they'd eat. */
    public boolean eatNow() {
        if (eating > 0) return true;
        ItemStack food = Meals.best(member);
        if (food.isEmpty()) {
            forage = 0;
            return false;
        }
        eating = 32;
        hold(food);
        return true;
    }

    private void hold(ItemStack stack) {
        if (ItemStack.isSameItemSameComponents(stack, holding)) return;
        holding = stack.copy();
        dress();
    }

    // ---------------------------------------------------------------- falling out

    public boolean angry() {
        return angry > 0;
    }

    /** That's it. They're after you, for a while. */
    public void anger() {
        angry = 900;
        member.job = null;
        member.craft = null;
        back = 0;
        setTarget(friend());
        setAggressive(true);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.27);       // you can run from them
    }

    /** Whatever they were doing, they stop. */
    public void calm() {
        setTarget(null);
        back = 0;
    }

    public void settle() {
        angry = 0;
        setAggressive(false);
        setTarget(null);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.33);
    }

    /** Stands off, weapon up, and says so. */
    public void draw() {
        ServerPlayer player = friend();
        setTarget(null);
        setAggressive(true);
        swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 1, 0.8f);
        if (player != null) lookAt(player, 180, 60);
    }

    private void quarrel() {
        ServerPlayer player = friend();
        ItemEntity gift = null;
        if (player != null) for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(3), i -> i.isAlive() && i.getOwner() == player && i.tickCount > 10)) gift = item;
        if (gift != null) {
            // They take it, whatever it is. It's in their bag, like everything they've ever been given.
            int before = gift.getItem().getCount();
            ItemStack rest = member.bag.addItem(gift.getItem().copy());
            if (rest.getCount() < before) {
                if (rest.isEmpty()) gift.discard();
                else gift.setItem(rest);
                Helpers.settled(player, this, Helpers.End.GIFT);
                return;
            }
        }
        if (--angry <= 0 || player == null || distanceTo(player) > 26 || !Helpers.mayFight(player)) {
            if (player != null) Helpers.settled(player, this, Helpers.End.AWAY);
            else settle();
        } else if (getTarget() == null) setTarget(player);
    }

    /** Goes for whatever's nearest that would go for you. False if there's nothing. */
    public boolean fight() {
        ServerPlayer player = friend();
        back = 0;
        LivingEntity best = null;
        for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(24), m -> m.isAlive() && (m instanceof Enemy && !(m instanceof NeutralMob) || m.getTarget() != null && m.getTarget() == player))) {
            if (canAttack(mob) && (best == null || distanceTo(mob) < distanceTo(best))) best = mob;
        }
        if (best != null) setTarget(best);
        return best != null;
    }

    public void fallBack(int ticks) {
        back = ticks;
        mending = false;
        setTarget(null);
    }

    public void sideWith(HelperEntity against) {
        setTarget(against);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (!(target instanceof Player) && !(target instanceof HelperEntity)) return super.doHurtTarget(level, target);
        // Between people it hurts, but there's always time to get away, and gentler still where nothing else would hurt you at all.
        float most = level.getDifficulty() == Difficulty.PEACEFUL ? 2.5f : 4;
        return target.hurtServer(level, Things.hurt(this), Math.min(most, 1 + (float) getAttributeValue(Attributes.ATTACK_DAMAGE) / 2));
    }

    // shortcut: what they wear and fight with is a copy of what's in the bag, so only digging wears anything out; damage the bag's own if that feels like cheating
    /** The best of what's in their bag, on. */
    private void dress() {
        for (EquipmentSlot slot : WORN) wear(slot, true);
        if (holding.isEmpty()) wear(EquipmentSlot.MAINHAND, false);
        else if (!ItemStack.matches(getMainHandItem(), holding)) setItemSlot(EquipmentSlot.MAINHAND, holding.copy());
        ItemStack shield = ItemStack.EMPTY;
        for (ItemStack stack : member.bag.getItems()) if (stack.has(DataComponents.BLOCKS_ATTACKS)) shield = stack;
        if (!ItemStack.isSameItem(getOffhandItem(), shield)) setItemSlot(EquipmentSlot.OFFHAND, shield.copy());
    }

    private void wear(EquipmentSlot slot, boolean armor) {
        ItemStack best = ItemStack.EMPTY;
        double most = 0;
        for (ItemStack stack : member.bag.getItems()) {
            if (stack.isEmpty() || getEquipmentSlotForItem(stack) != slot) continue;
            ItemAttributeModifiers does = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            // A weapon by what it does in a minute rather than in one blow, so a sword you've given them beats the axe they came with.
            double good = armor ? does.compute(Attributes.ARMOR, 0, slot) : does.compute(Attributes.ATTACK_DAMAGE, 0, slot) == 0 ? 0 : does.compute(Attributes.ATTACK_DAMAGE, 1, slot) * does.compute(Attributes.ATTACK_SPEED, 4, slot);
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
        if (member == null) return super.hurtServer(level, source, damage);
        boolean person = source.getEntity() instanceof ServerPlayer || source.getEntity() instanceof HelperEntity;
        if (person && angry == 0 && source.getEntity() instanceof ServerPlayer player) {
            // An arrow, or a wild swing at something else, is nobody's fault.
            boolean meant = source.getDirectEntity() == player && !(player.getLastHurtMob() instanceof Enemy && player.tickCount - player.getLastHurtMobTimestamp() < 60);
            if (tickCount > sore) {
                sore = tickCount + 10;
                Helpers.hit(player, member, meant);
            }
            return false;
        }
        if (person && getHealth() - damage < 5) {
            // Nobody dies of it. They've had enough.
            playSound(getHurtSound(source), 1, 1);
            if (angry > 0 && friend() != null) Helpers.settled(friend(), this, Helpers.End.BEATEN);
            else fallBack(200);
            return true;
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
