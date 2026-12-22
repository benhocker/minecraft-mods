package net.benhocker.dontwakeit.entity;

import net.benhocker.dontwakeit.Haunt;
import net.benhocker.dontwakeit.Lull;
import net.benhocker.dontwakeit.Spots;
import net.benhocker.dontwakeit.Things;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Somebody who lives in Lull. By day they potter about and are glad to see you. At night they put their hoods up, stand round
 * the shaft and sing, and if they notice you they come over, slowly, all together. They never hurt anyone. They only push.
 */
public class TownsfolkEntity extends PathfinderMob {
    public static final int FACES = 4;
    /** A person, the same person with their hood up, or one of the ones who've been given: only ever standing there. */
    public enum Look { DAY, NIGHT, GIVEN }

    private static final EntityDataAccessor<Integer> FACE = SynchedEntityData.defineId(TownsfolkEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(TownsfolkEntity.class, EntityDataSerializers.INT);
    private static final double NOTICES = 15, TOUCH = 1.5;

    /** Which house, and which place in the ring round the shaft. -1 for one of the given. */
    private int house = -1, place;
    private int noticed, repath, lasts, offended;

    public TownsfolkEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8, 0.06f) {
            @Override
            public boolean canUse() {
                return byDay() && super.canUse();
            }
        });
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.7) {
            @Override
            public boolean canUse() {
                return byDay() && super.canUse();
            }
        });
        goalSelector.addGoal(4, new RandomLookAroundGoal(this) {
            @Override
            public boolean canUse() {
                return byDay() && super.canUse();
            }
        });
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FACE, 0);
        builder.define(LOOK, 0);
    }

    public void settle(int house, int place, int face, String name) {
        this.house = house;
        this.place = place;
        entityData.set(FACE, face);
        setCustomName(Component.literal(name));
    }

    /** One of the ones the village has given, for a moment. */
    public void given(int face, int ticks) {
        entityData.set(FACE, face);
        entityData.set(LOOK, Look.GIVEN.ordinal());
        lasts = ticks;
        setNoAi(true);
    }

    public int house() {
        return house;
    }

    public int place() {
        return place;
    }

    public int face() {
        return Math.floorMod(entityData.get(FACE), FACES);
    }

    public Look look() {
        return Look.values()[entityData.get(LOOK)];
    }

    private boolean byDay() {
        return look() == Look.DAY;
    }

    /** Stops where they are and forgets about whoever they'd noticed. */
    public void forget() {
        noticed = 0;
        getNavigation().stop();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && lasts > 0 && --lasts == 0) discard();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (house < 0) return;
        if (tickCount % 40 == 0 && Lull.given(level.getServer(), house) && !watched()) {
            discard();      // they weren't loaded when the rest of the house went
            return;
        }
        boolean night = Lull.cult(level);
        BlockPos shaft = Lull.middle(level.getServer());
        if (getY() < shaft.getY() - 4 && shaft.closerToCenterThan(position(), 30)) teleportTo(shaft.getX() + 0.5, shaft.getY(), shaft.getZ() + 4.5);     // they know the way up
        if (night == byDay()) {
            entityData.set(LOOK, (night ? Look.NIGHT : Look.DAY).ordinal());
            forget();
            if (!night) setHomeTo(Lull.middle(level.getServer()), 26);
            else clearHome();
        }
        if (!night) return;
        ServerPlayer player = noticing(level);
        if (player == null) {
            noticed = Math.max(0, noticed - 1);
            gather(level);
            return;
        }
        getLookControl().setLookAt(player, 30, 30);
        // They all turn, and for two seconds that's all they do.
        if (++noticed < 40) {
            getNavigation().stop();
            return;
        }
        if (distanceTo(player) < TOUCH && hasLineOfSight(player)) {
            Lull.push(player);
            return;
        }
        if (--repath <= 0) {
            repath = 10;
            getNavigation().moveTo(player, 1);
        }
    }

    private ServerPlayer noticing(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            if (Haunt.quiet(level.getServer()) || player.isCreative() || player.isSpectator() || !player.isAlive() || distanceTo(player) > (noticed > 0 ? 2 * NOTICES : player.isCrouching() ? NOTICES / 2 : NOTICES)) continue;
            if (noticed > 40 || hasLineOfSight(player)) return player;
        }
        return null;
    }

    private void gather(ServerLevel level) {
        BlockPos shaft = Lull.middle(level.getServer());
        double angle = place * Math.TAU / Lull.PEOPLE;
        Vec3 spot = Vec3.atBottomCenterOf(shaft).add(Math.cos(angle) * 5.5, 0, Math.sin(angle) * 5.5);
        if (position().distanceToSqr(spot.x, getY(), spot.z) > 1.2) {
            if (--repath <= 0) {
                repath = 30;
                getNavigation().moveTo(spot.x, spot.y, spot.z, 0.8);
            }
            return;
        }
        getLookControl().setLookAt(shaft.getX() + 0.5, shaft.getY() - 1.5, shaft.getZ() + 0.5);
        if (place == 0 && tickCount % 160 == 0) level.playSound(null, shaft, Things.SINGING, SoundSource.HOSTILE, 2.2f, 1f);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (house < 0 || hand == InteractionHand.OFF_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer visitor) Lull.talk(visitor, this);
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (house >= 0 && source.getEntity() instanceof ServerPlayer player && damage > 0 && tickCount > offended) {
            offended = tickCount + 40;
            Haunt.tell(player, getName().getString() + " doesn't stop smiling. \"That wasn't very neighborly.\"");
        }
        return false;
    }

    /** Whether any player could be looking at them. */
    public boolean watched() {
        for (Player player : level().players()) if (distanceTo(player) < 48 && Spots.seen(player, getEyePosition())) return true;
        return false;
    }

    @Override
    public boolean isPushable() {
        return house >= 0;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return house >= 0 && super.shouldBeSaved();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("House", house);
        output.putInt("Place", place);
        output.putInt("Face", entityData.get(FACE));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        house = input.getIntOr("House", -1);
        place = input.getIntOr("Place", 0);
        entityData.set(FACE, input.getIntOr("Face", 0));
        if (house >= 0 && byDay()) setHomeTo(Lull.middle(((ServerLevel) level()).getServer()), 26);
    }
}
