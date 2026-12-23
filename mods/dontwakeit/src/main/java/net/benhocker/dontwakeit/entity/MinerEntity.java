package net.benhocker.dontwakeit.entity;

import java.util.Comparator;
import java.util.UUID;

import net.benhocker.dontwakeit.Catch;
import net.benhocker.dontwakeit.Haunt;
import net.benhocker.dontwakeit.HauntState;
import net.benhocker.dontwakeit.Nightmare;
import net.benhocker.dontwakeit.Scares;
import net.benhocker.dontwakeit.Spots;
import net.benhocker.dontwakeit.Things;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The lost miner. He watches, or he comes for you, or he kneels over something of his that you dropped. Nothing hurts him.
 * Never saved: a world that closes while he's there opens without him.
 */
public class MinerEntity extends PathfinderMob {
    /** What he's doing. FACE is the one that fills the screen for a moment; the client draws it in front of the camera. */
    public enum Mode { WATCH, HUNT, KNEEL, FACE, STILL, RUN, BEHIND }

    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(MinerEntity.class, EntityDataSerializers.INT);
    /** How close he has to be to have you, how near a keepsake has to be to turn his head, and how long it holds him. */
    private static final double REACH = 1.7, NOTICES = 16;
    public static final int KNEELS = 300;
    private static final int GIVES_UP = 20 * 75, STARED_OFF = 50;

    private UUID prey;
    private int time, seen, repath, lost, past;
    private double pace = 1;
    /** Whether a keepsake sends him away afterwards, or only holds him up. */
    private boolean leavesAfter = true;
    private int patience = GIVES_UP;
    /** Whether he has to find you first, and how much longer he knows where you are. */
    private boolean searches;
    private int sure;
    /** Blocks from his feet to the top of his hat, standing and folded. The same as in MinerModel. */
    public static final float TALL = 44.5f / 16, LOW = 1.84f;
    private float stoop, stoopWas;

    public MinerEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        getNavigation().setCanOpenDoors(true);
        // The mine is a maze: the way round to someone ten blocks off can be a hundred, and an ordinary search gives up long before.
        // If it's longer still he does what he does with a wall in the way, and slips: see hunt().
        getNavigation().setRequiredPathLength(160);
        getNavigation().setMaxVisitedNodesMultiplier(4);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.MOVEMENT_SPEED, 0.33)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, false));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODE, Mode.WATCH.ordinal());
    }

    public Mode mode() {
        return Mode.values()[entityData.get(MODE)];
    }

    public void setMode(Mode mode) {
        entityData.set(MODE, mode.ordinal());
        time = 0;
        getNavigation().stop();
    }

    /** Who he's here for. A little quicker the closer the sleeper is to waking: 4.8 blocks a second up to 5.4, and a sprint is 5.6. */
    public void after(ServerPlayer player, Mode mode) {
        prey = player.getUUID();
        pace = 1 + 0.015 * HauntState.get(player.level().getServer()).level();
        setMode(mode);
    }

    /** For places with rules of their own: how quick he is, how long he keeps it up, and whether a keepsake ends it. */
    public void rules(double pace, int patience, boolean leavesAfter) {
        this.pace = pace;
        this.patience = patience;
        this.leavesAfter = leavesAfter;
    }

    /** He's here somewhere, looking, and doesn't know where you are. He won't give up, and a keepsake only holds him up. */
    public void search(double pace) {
        rules(pace, Integer.MAX_VALUE, false);
        searches = true;
    }

    /** How far he has to fold up to be under the ceiling: 0 standing, 1 as low as he goes. Only for looks, so only the client keeps it. */
    public float stoop(float partialTicks) {
        return stoopWas + (stoop - stoopWas) * partialTicks;
    }

    /** The least room over his feet, here and a little way round. */
    private float headroom() {
        float least = TALL;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (x != 0 && z != 0) continue;
            double px = getX() + x * 0.8, pz = getZ() + z * 0.8;
            // Stone at the height of his chest is a wall, not a ceiling: he isn't going that way.
            if (!level().noCollision(this, new AABB(px - 0.2, getY() + 1.1, pz - 0.2, px + 0.2, getY() + LOW, pz + 0.2))) continue;
            for (float up = LOW + 0.1f; up < least; up += 0.1f) if (!level().noCollision(this, new AABB(px - 0.2, getY() + LOW, pz - 0.2, px + 0.2, getY() + up, pz + 0.2))) least = up - 0.1f;
        }
        return least;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) return;
        stoopWas = stoop;
        float wanted = Math.clamp((TALL - headroom()) / (TALL - LOW), 0, 1);
        if (tickCount < 2) stoop = stoopWas = wanted;
        else stoop += Math.clamp(wanted - stoop, -0.12f, 0.34f);        // down in a hurry, up again slowly
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        time++;
        if (!(prey != null && level.getPlayerByUUID(prey) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) {
            vanish();
            return;
        }
        if (mode() != Mode.KNEEL && !(searches && sure <= 0)) getLookControl().setLookAt(player, 30, 30);
        switch (mode()) {
            case WATCH -> watch(player);
            case HUNT -> hunt(level, player);
            case KNEEL -> {
                if (time < KNEELS) return;
                if (leavesAfter) vanish();
                else setMode(Mode.HUNT);
            }
            case FACE -> {
                if (time > 24) discard();
            }
            case STILL -> {}
            case RUN -> run(player);
            case BEHIND -> {
                // There until you look round, or for as long as he feels like it.
                if (seen > 0 ? ++seen > 14 : time > 200) vanish();
                else if (seen == 0 && Spots.seen(player, getEyePosition())) {
                    seen = 1;
                    Scares.turned(player);
                }
            }
        }
    }

    /** Stands there until you come close, or have looked at him for a while. */
    private void watch(ServerPlayer player) {
        if (Spots.seen(player, getEyePosition())) seen++;
        if (distanceTo(player) < 9 || seen > STARED_OFF || time > 1500) vanish();
    }

    /** Straight past, close enough to feel, and away into the dark behind. */
    private void run(ServerPlayer player) {
        if (time > 60 || past > 0 && ++past > 16) {
            vanish();
            return;
        }
        if (past == 0 && distanceTo(player) < 2) past = 1;
        if (past == 0) getNavigation().moveTo(player, 1.6);
        else if (past == 1) getNavigation().moveTo(getX() + 3 * (player.getX() - xo), getY(), getZ() + 3 * (player.getZ() - zo), 1.6);
    }

    private void hunt(ServerLevel level, ServerPlayer player) {
        if (time > patience) {
            vanish();
            return;
        }
        ItemEntity bait = keepsake(level);
        if (bait != null) {
            if (distanceTo(bait) < 1.8) pickUp(level, bait);
            else if (--repath <= 0) {
                repath = 8;
                getNavigation().moveTo(bait, pace);
            }
            return;
        }
        double far = distanceTo(player);
        if (time % Math.clamp((int) far * 2, 10, 40) == 0) Haunt.hear(player, Things.HEARTBEAT, player.position(), (float) Math.clamp(1.3 - far / 40, 0.2, 1), 1f);
        if (time % 90 == 30) level.playSound(null, getX(), getEyeY(), getZ(), Things.BREATH, SoundSource.HOSTILE, 1.4f, 0.9f + random.nextFloat() * 0.2f);
        if (far < REACH && hasLineOfSight(player)) {
            Catch.take(player);
            return;
        }
        if (searches && !notices(player, far)) {
            seek(level, player);
            return;
        }
        if (--repath > 0) return;
        repath = 8;
        getNavigation().moveTo(player, pace);
        var path = getNavigation().getPath();
        lost = path != null && path.canReach() ? 0 : lost + 8;
        if (lost > 100) slip(level, player);
    }

    /** He has to see you, more or less in front of him, or hear you run. Then he has you for five seconds after. */
    private boolean notices(ServerPlayer player, double far) {
        boolean ahead = getViewVector(1).dot(player.position().subtract(position()).normalize()) > 0.2;
        if (far < 18 && (ahead || far < 4) && hasLineOfSight(player) || far < 7 && player.isSprinting()) sure = 100;
        return --sure > 0;
    }

    /** From one place to another, never far from you: he can feel you're near. */
    private void seek(ServerLevel level, ServerPlayer player) {
        if (--repath > 0 && !getNavigation().isDone()) return;
        repath = 120;
        BlockPos to = Nightmare.near(player);
        boolean way = to != null && getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, pace * 0.9);
        if (!way) repath = 10;
        lost = way && getNavigation().getPath().canReach() ? 0 : lost + 10;
        if (lost > 100) slip(level, player);
    }

    /** No way to you from here: gone, and standing somewhere nearer you weren't looking. He's a ghost, but he can't come through a wall. */
    private void slip(ServerLevel level, ServerPlayer player) {
        lost = 0;
        BlockPos stand = searches ? null : Spots.stand(level, player, 8, 16, 90, true);
        Vec3 to = searches ? Nightmare.unseen(player) : stand == null ? null : Vec3.atBottomCenterOf(stand);
        if (to == null || Spots.seen(player, getEyePosition())) return;
        puff(level);
        teleportTo(to.x, to.y, to.z);
    }

    private ItemEntity keepsake(ServerLevel level) {
        return level.getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(NOTICES, 5, NOTICES), e -> e.getItem().is(Things.KEEPSAKES)).stream()
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    private void pickUp(ServerLevel level, ItemEntity bait) {
        bait.getItem().shrink(1);
        if (bait.getItem().isEmpty()) bait.discard();
        else bait.setItem(bait.getItem().copy());
        level.playSound(null, getX(), getY(), getZ(), Things.SOB, SoundSource.HOSTILE, 1.2f, 1f);
        setMode(Mode.KNEEL);
    }

    /** Gone, in a breath of coal dust. */
    public void vanish() {
        if (isRemoved()) return;
        if (level() instanceof ServerLevel level && mode() != Mode.FACE) puff(level);
        discard();
    }

    private void puff(ServerLevel level) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.1, getZ(), 30, 0.3, 0.7, 0.3, 0.01);
        level.playSound(null, getX(), getY(), getZ(), Things.DUST, SoundSource.HOSTILE, 1f, 1f);
    }

    /** Not a sword, not lava, not the void. A blow rings, as if it had hit rock. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.getEntity() instanceof ServerPlayer) level.playSound(null, getX(), getY() + 1, getZ(), Things.PICK, SoundSource.HOSTILE, 0.8f, 1.3f);
        return false;
    }

    @Override
    public boolean isPickable() {
        return mode() != Mode.FACE;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        playSound(Things.STEP, 0.9f, 0.9f + random.nextFloat() * 0.2f);
    }

}
