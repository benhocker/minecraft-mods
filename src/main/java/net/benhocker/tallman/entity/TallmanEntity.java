package net.benhocker.tallman.entity;

import net.benhocker.tallman.Tallman;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Tallman: a six-block gentleman who keeps his distance, fades when you stare at him,
 * and sometimes walks around as a sheep, cow or wolf (a shaking one, if you look closely).
 *
 * <p>All behaviour is driven from {@link #customServerAiStep} rather than goals, so it is
 * easy to read top to bottom.
 */
public class TallmanEntity extends PathfinderMob {
	public static final float TALL_WIDTH = 0.8F;
	public static final float TALL_HEIGHT = 5.8F;

	public static final int DISGUISE_NONE = 0;
	public static final int DISGUISE_SHEEP = 1;
	public static final int DISGUISE_COW = 2;
	public static final int DISGUISE_WOLF = 3;

	/** Ticks the fade-out animation lasts. */
	public static final int FADE_TICKS = 24;

	private static final EntityDataAccessor<Integer> DATA_DISGUISE = SynchedEntityData.defineId(TallmanEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_FADE = SynchedEntityData.defineId(TallmanEntity.class, EntityDataSerializers.INT);

	private static final SoundEvent COW_AMBIENT = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.cow.ambient"));
	private static final SoundEvent WOLF_AMBIENT = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.wolf.ambient"));

	/** How long the current player has been staring at him, in ticks. */
	private int staredTicks;
	/** Ticks spent in the current form, so he doesn't flicker between forms. */
	private int formTicks;
	private int nextSoundIn = 200;
	private int repathIn;
	/** Ticks since a player was last near enough to stalk; he leaves if he loses you. */
	private int lonelyTicks;

	/** Client-only stand-in animal used to draw the disguise. Never added to the level. */
	public @Nullable LivingEntity disguiseBody;

	public TallmanEntity(EntityType<? extends PathfinderMob> type, Level level) {
		super(type, level);
		this.xpReward = 0;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
			.add(Attributes.MAX_HEALTH, 60.0)
			.add(Attributes.MOVEMENT_SPEED, 0.28)
			.add(Attributes.FOLLOW_RANGE, 96.0)
			.add(Attributes.STEP_HEIGHT, 1.0)
			.add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_DISGUISE, DISGUISE_NONE);
		builder.define(DATA_FADE, 0);
	}

	public int getDisguise() {
		return this.entityData.get(DATA_DISGUISE);
	}

	public boolean isDisguised() {
		return getDisguise() != DISGUISE_NONE;
	}

	private void setDisguise(int disguise) {
		if (disguise != getDisguise()) {
			this.entityData.set(DATA_DISGUISE, disguise);
			this.formTicks = 0;
			this.getNavigation().stop();
		}
	}

	/** For the /tallman command: put him in a form right away. */
	public void forceDisguise(int disguise) {
		this.entityData.set(DATA_DISGUISE, Math.clamp(disguise, DISGUISE_NONE, DISGUISE_WOLF));
		this.formTicks = 0;
	}

	/** 0 when not fading, otherwise ticks left before he is gone. */
	public int getFade() {
		return this.entityData.get(DATA_FADE);
	}

	public boolean isFading() {
		return getFade() > 0;
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (DATA_DISGUISE.equals(accessor)) {
			this.refreshDimensions();
		}
	}

	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		return switch (getDisguise()) {
			case DISGUISE_SHEEP -> EntityTypes.SHEEP.getDimensions();
			case DISGUISE_COW -> EntityTypes.COW.getDimensions();
			case DISGUISE_WOLF -> EntityTypes.WOLF.getDimensions();
			default -> super.getDefaultDimensions(pose);
		};
	}

	// ---------------------------------------------------------------- ticking

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide()) {
			tickDisguiseBody();
		}
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		this.formTicks++;

		if (isFading()) {
			int fade = getFade() - 1;
			this.entityData.set(DATA_FADE, fade);
			this.getNavigation().stop();
			if (fade <= 0) {
				this.discard();
			}
			return;
		}

		Player player = level.getNearestPlayer(this, 96.0);
		if (player == null || player.isSpectator() || !player.isAlive()) {
			if (++this.lonelyTicks > 600) {
				this.discard();
			}
			return;
		}
		this.lonelyTicks = 0;

		int caught = player.getAttachedOrCreate(Tallman.TIMES_CAUGHT);
		double dist = this.distanceTo(player);

		// He always watches you.
		this.getLookControl().setLookAt(player, 10.0F, 10.0F);

		// Staring him down makes him leave. He notices sooner the more you've caught him.
		boolean staring = this.isLookingAtMe(player, 0.03, true, false, this.getEyeY(), this.getY() + this.getBbHeight() * 0.5);
		if (staring && dist < 80.0) {
			this.staredTicks++;
		} else {
			this.staredTicks = Math.max(0, this.staredTicks - 2);
		}
		int stareLimit = Math.max(16, 44 - caught * 3);
		if (this.staredTicks >= stareLimit) {
			fadeAway(level, player, true);
			return;
		}

		tickForm(level, player, dist, caught, staring);
		tickMovement(player, dist, caught, staring);
		tickSounds(level, player, dist);
	}

	/** Decide whether to be a gentleman or an animal right now. */
	private void tickForm(ServerLevel level, Player player, double dist, int caught, boolean staring) {
		if (this.formTicks < 100) {
			return;
		}
		if (!isDisguised()) {
			// The closer you get, and the more he's learned, the likelier he hides as an animal.
			// He never changes while you are looking right at him.
			if (!staring && dist < 40.0) {
				float chance = 0.004F + caught * 0.002F + (dist < 24.0 ? 0.01F : 0.0F);
				if (this.random.nextFloat() < chance) {
					setDisguise(pickDisguise(level));
				}
			}
		} else {
			// Drop the disguise once you've wandered off and aren't looking.
			if (!staring && dist > 44.0 && this.random.nextFloat() < 0.01F) {
				setDisguise(DISGUISE_NONE);
			}
		}
	}

	/** Copy whatever animal is nearby, so he blends in. Otherwise pick one at random. */
	private int pickDisguise(ServerLevel level) {
		var nearby = level.getEntitiesOfClass(Animal.class, this.getBoundingBox().inflate(24.0));
		for (Animal animal : nearby) {
			if (animal.getType() == EntityTypes.SHEEP) return DISGUISE_SHEEP;
			if (animal.getType() == EntityTypes.COW) return DISGUISE_COW;
			if (animal.getType() == EntityTypes.WOLF) return DISGUISE_WOLF;
		}
		return 1 + this.random.nextInt(3);
	}

	private void tickMovement(Player player, double dist, int caught, boolean staring) {
		if (--this.repathIn > 0 && !this.getNavigation().isDone()) {
			return;
		}
		this.repathIn = 20 + this.random.nextInt(20);

		if (isDisguised()) {
			// As an animal he creeps in close, then stands and stares.
			if (dist > 14.0) {
				this.getNavigation().moveTo(player, 0.7);
			} else {
				this.getNavigation().stop();
			}
			return;
		}

		// As himself he keeps 30 to 60 blocks away, further the more he's been caught.
		double near = Math.min(48.0, 30.0 + caught * 2.0);
		double far = Math.min(70.0, near + 26.0);
		if (dist > far) {
			this.getNavigation().moveTo(player, 1.0);
		} else if (dist < near || staring && caught >= 2) {
			Vec3 away = DefaultRandomPos.getPosAway(this, 16, 7, player.position());
			if (away != null) {
				this.getNavigation().moveTo(away.x, away.y, away.z, 1.15);
			}
		} else {
			this.getNavigation().stop();
		}
	}

	private void tickSounds(ServerLevel level, Player player, double dist) {
		if (--this.nextSoundIn > 0) {
			return;
		}
		this.nextSoundIn = 400 + this.random.nextInt(1200);
		if (dist > 48.0) {
			return;
		}
		// Everything he says is a little too deep.
		switch (getDisguise()) {
			case DISGUISE_SHEEP -> playDeep(level, SoundEvents.SHEEP_AMBIENT, 0.6F);
			case DISGUISE_COW -> playDeep(level, COW_AMBIENT, 0.6F);
			case DISGUISE_WOLF -> playDeep(level, WOLF_AMBIENT, 0.6F);
			default -> {
				if (this.random.nextBoolean()) {
					level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.AMBIENT_CAVE, SoundSource.HOSTILE, 0.7F, 0.6F);
				} else {
					playDeep(level, SoundEvents.ENDERMAN_AMBIENT, 0.35F);
				}
			}
		}
	}

	private void playDeep(ServerLevel level, SoundEvent sound, float pitch) {
		level.playSound(null, this.getX(), this.getY(), this.getZ(), sound, SoundSource.HOSTILE, 0.8F, pitch);
	}

	/** He's been caught: slowly fade out and leave. He'll come back later, a bit wiser. */
	public void fadeAway(ServerLevel level, @Nullable Player player, boolean caught) {
		if (isFading()) {
			return;
		}
		this.entityData.set(DATA_FADE, FADE_TICKS);
		this.getNavigation().stop();
		level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 0.4F);
		level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.0F, 0.5F);
		if (player != null) {
			if (caught) {
				player.setAttached(Tallman.TIMES_CAUGHT, Math.min(20, player.getAttachedOrCreate(Tallman.TIMES_CAUGHT) + 1));
			}
			TallmanSpawner.scheduleNextVisit(level, player);
		}
	}

	// ---------------------------------------------------------------- damage & despawn

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(level, source, damage);
		}
		// You can't hurt him. Hitting him just means you caught him.
		if (source.getEntity() instanceof Player player) {
			fadeAway(level, player, true);
		}
		return false;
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
	public boolean removeWhenFarAway(double distSqr) {
		return distSqr > 128.0 * 128.0;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Disguise", getDisguise());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_DISGUISE, Math.clamp(input.getIntOr("Disguise", 0), 0, 3));
	}

	// ---------------------------------------------------------------- client: disguise body

	private void tickDisguiseBody() {
		EntityType<? extends LivingEntity> wanted = switch (getDisguise()) {
			case DISGUISE_SHEEP -> EntityTypes.SHEEP;
			case DISGUISE_COW -> EntityTypes.COW;
			case DISGUISE_WOLF -> EntityTypes.WOLF;
			default -> null;
		};
		if (wanted == null) {
			this.disguiseBody = null;
			return;
		}
		if (this.disguiseBody == null || this.disguiseBody.getType() != wanted) {
			this.disguiseBody = wanted.create(this.level(), EntitySpawnReason.LOAD);
			if (this.disguiseBody == null) {
				return;
			}
			// Never added to the level, but the renderer still wants an id.
			this.disguiseBody.setId(-1_000_000 - this.getId());
			this.disguiseBody.snapTo(this.getX(), this.getY(), this.getZ(), this.getYRot(), this.getXRot());
		}
		LivingEntity body = this.disguiseBody;
		body.xo = this.xo;
		body.yo = this.yo;
		body.zo = this.zo;
		body.xOld = this.xOld;
		body.yOld = this.yOld;
		body.zOld = this.zOld;
		body.setPos(this.getX(), this.getY(), this.getZ());
		body.yRotO = this.yRotO;
		body.xRotO = this.xRotO;
		body.setYRot(this.getYRot());
		body.setXRot(this.getXRot());
		body.yBodyRotO = this.yBodyRotO;
		body.yBodyRot = this.yBodyRot;
		body.yHeadRotO = this.yHeadRotO;
		body.yHeadRot = this.yHeadRot;
		body.tickCount = this.tickCount;
		body.setOnGround(this.onGround());
		double dx = this.getX() - this.xo;
		double dz = this.getZ() - this.zo;
		float moved = (float) Math.sqrt(dx * dx + dz * dz);
		body.walkAnimation.update(Math.min(moved * 4.0F, 1.0F), 0.4F, 1.0F);
	}

	@Override
	public boolean shouldShowName() {
		return false;
	}

	/** Used by the spawner: is there already a Tallman somewhere around? */
	public static boolean anyNear(ServerLevel level, BlockPos pos, double range) {
		return !level.getEntities(Tallman.TALLMAN, e -> e.isAlive() && e.blockPosition().closerThan(pos, range)).isEmpty();
	}
}
