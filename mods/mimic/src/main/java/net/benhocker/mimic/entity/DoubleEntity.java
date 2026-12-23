package net.benhocker.mimic.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.benhocker.mimic.Mimic;
import net.benhocker.mimic.MimicState;
import net.benhocker.mimic.MimicSwitch;
import net.benhocker.mimic.MimicWorld;
import net.benhocker.mimic.haunt.MineLink;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Phase 2: the double. It looks exactly like the player it came for (the client draws it with
 * their skin and their gear) and gets bolder every visit:
 * <ul>
 *   <li>{@link #MODE_WATCH}: stands far off and stares; gone as soon as you come close.</li>
 *   <li>{@link #MODE_SABOTAGE}: sneaks up while you aren't looking, empties chests, breaks
 *       torches, opens doors at night. Runs if you catch it.</li>
 *   <li>{@link #MODE_HUNT}: if it finds you alone, it comes for you.</li>
 * </ul>
 * It can't be killed. Hurt it badly enough and it flees, dropping what it took. It always comes back.
 */
public class DoubleEntity extends PathfinderMob {
	public static final int MODE_WATCH = 0;
	public static final int MODE_SABOTAGE = 1;
	public static final int MODE_HUNT = 2;
	public static final String[] MODE_NAMES = {"watch", "sabotage", "hunt"};

	private static final EntityDataAccessor<String> DATA_TARGET = SynchedEntityData.defineId(DoubleEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(DoubleEntity.class, EntityDataSerializers.INT);

	/** How close you may come before a watching double is gone. */
	public static final double WATCH_FLEE = 14.0;

	private int lifeTicks;
	private int seenTicks;
	private int fleeTicks;
	private int actions;
	private int attackCooldown;
	private int stuckTicks;
	private int repathIn;
	/** Sent by a wrong name on a sign: it attacks even if you're not alone. */
	private boolean enraged;
	private @Nullable BlockPos job;
	private final List<ItemStack> carried = new ArrayList<>();

	public DoubleEntity(EntityType<? extends PathfinderMob> type, Level level) {
		super(type, level);
		this.xpReward = 0;
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
			.add(Attributes.MAX_HEALTH, 40.0)
			.add(Attributes.MOVEMENT_SPEED, 0.3)
			.add(Attributes.ATTACK_DAMAGE, 5.0)
			.add(Attributes.FOLLOW_RANGE, 64.0)
			.add(Attributes.STEP_HEIGHT, 1.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_TARGET, "");
		builder.define(DATA_MODE, MODE_WATCH);
	}

	/** The player it's copying. The client draws it with this player's skin. */
	public @Nullable UUID getCopied() {
		String s = this.entityData.get(DATA_TARGET);
		try {
			return s.isEmpty() ? null : UUID.fromString(s);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public void setCopied(Player player) {
		this.entityData.set(DATA_TARGET, player.getUUID().toString());
	}

	public int getMode() {
		return this.entityData.get(DATA_MODE);
	}

	public void setMode(int mode) {
		this.entityData.set(DATA_MODE, Math.clamp(mode, MODE_WATCH, MODE_HUNT));
		this.job = null;
		this.lifeTicks = 0;
	}

	/** A wrong name: straight for the writer, alone or not. */
	public void enrage(Player player) {
		setCopied(player);
		setMode(MODE_HUNT);
		this.enraged = true;
		this.fleeTicks = 0;
	}

	// ---------------------------------------------------------------- AI

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		MimicState state = MimicWorld.get(level);
		if (!MimicSwitch.enabled() || state.banished) {
			vanish(false);
			return;
		}
		UUID id = getCopied();
		Player player = id == null ? null : level.getPlayerByUUID(id);
		if (player == null || !player.isAlive() || player.isSpectator() || this.distanceTo(player) > 96.0) {
			vanish(false);
			return;
		}
		this.lifeTicks++;
		if (this.attackCooldown > 0) {
			this.attackCooldown--;
		}
		this.getLookControl().setLookAt(player, 30.0F, 30.0F);

		if (this.fleeTicks > 0) {
			if (--this.fleeTicks == 0) {
				vanish(false);
			}
			return;
		}
		double dist = this.distanceTo(player);
		boolean seen = this.hasLineOfSight(player)
			&& this.isLookingAtMe(player, 0.05, true, false, this.getEyeY(), this.getY() + this.getBbHeight() * 0.5);
		this.seenTicks = seen ? this.seenTicks + 1 : Math.max(0, this.seenTicks - 1);

		switch (getMode()) {
			case MODE_WATCH -> tickWatch(level, player, dist);
			case MODE_SABOTAGE -> tickSabotage(level, player, dist);
			default -> tickHunt(level, player, dist);
		}
	}

	/** Stand and stare. Come close and it's gone. */
	private void tickWatch(ServerLevel level, Player player, double dist) {
		this.getNavigation().stop();
		if (dist < WATCH_FLEE || this.seenTicks > 120 || this.lifeTicks > 1400) {
			vanish(false);
		}
	}

	/** Get to work while you aren't looking. Caught at it, it runs. */
	private void tickSabotage(ServerLevel level, Player player, double dist) {
		if (dist < 6.0 || this.seenTicks > 20 && dist < 40.0) {
			runAway(player);
			return;
		}
		if (this.actions >= 4 || this.lifeTicks > 2400) {
			vanish(false);
			return;
		}
		if (this.job == null || !stillWorthDoing(level, this.job)) {
			this.job = Sabotage.findJob(level, this, player);
			this.stuckTicks = 0;
			if (this.job == null) {
				// nothing to spoil: lurk at a distance instead
				this.getNavigation().stop();
				if (this.lifeTicks > 900) {
					vanish(false);
				}
				return;
			}
		}
		Vec3 at = Vec3.atCenterOf(this.job);
		if (this.position().distanceToSqr(at.x, this.getY(), at.z) < 5.0 && Math.abs(at.y - this.getY()) < 2.5) {
			this.getNavigation().stop();
			this.swingForAttack(InteractionHand.MAIN_HAND);
			Sabotage.doJob(level, this, this.job);
			this.actions++;
			this.job = null;
			return;
		}
		if (--this.repathIn <= 0 || this.getNavigation().isDone()) {
			this.repathIn = 20;
			if (!this.getNavigation().moveTo(at.x, at.y, at.z, 0.9) && ++this.stuckTicks > 4) {
				this.job = null;
			}
		}
	}

	/** Alone, it comes for you. With company around, it goes back to spoiling things. */
	private void tickHunt(ServerLevel level, Player player, double dist) {
		if (player instanceof ServerPlayer prey && MineLink.busy(prey)) {
			vanish(false);   // the miner has them
			return;
		}
		if (!this.enraged && !isAlone(level, player)) {
			setMode(MODE_SABOTAGE);
			return;
		}
		if (this.lifeTicks > 1600 || dist > 64.0 || player.isCreative() && !this.enraged) {
			vanish(false);
			return;
		}
		if (--this.repathIn <= 0 || this.getNavigation().isDone()) {
			this.repathIn = 10;
			this.getNavigation().moveTo(player, 1.2);
		}
		if (dist < 2.0 && this.attackCooldown == 0 && this.hasLineOfSight(player)) {
			this.swingForAttack(InteractionHand.MAIN_HAND);
			this.doHurtTarget(level, player);
			this.attackCooldown = 20;
		}
	}

	private void runAway(Player player) {
		Vec3 away = DefaultRandomPos.getPosAway(this, 16, 7, player.position());
		if (away != null) {
			this.getNavigation().moveTo(away.x, away.y, away.z, 1.3);
		}
		this.fleeTicks = 30;
	}

	private boolean stillWorthDoing(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof TorchBlock || state.getBlock() instanceof WallTorchBlock) {
			return true;
		}
		if (state.getBlock() instanceof DoorBlock door) {
			return !door.isOpen(state) && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
		}
		BlockEntity be = level.getBlockEntity(pos);
		return be instanceof Container c && !c.isEmpty();
	}

	/** No other players within 48 blocks, and no villagers, golems or pets close by. */
	public static boolean isAlone(ServerLevel level, Player player) {
		for (Player other : level.players()) {
			if (other != player && !other.isSpectator() && other.distanceTo(player) < 48.0) {
				return false;
			}
		}
		return level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(16.0), m ->
			m instanceof AbstractVillager || m instanceof IronGolem || m instanceof TamableAnimal t && t.isTame()).isEmpty();
	}

	void carry(ItemStack stack) {
		this.carried.add(stack);
	}

	// ---------------------------------------------------------------- leaving

	/**
	 * Gone in a puff. What it took goes with it, kept until it's banished. {@code driven}: chased
	 * off by force, so it stays away longer and drops what it carried.
	 */
	public void vanish(boolean driven) {
		if (this.isRemoved()) {
			return;
		}
		if (this.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 24, 0.3, 0.6, 0.3, 0.02);
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 30, 0.3, 0.8, 0.3, 0.05);
			level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1.0F, 0.6F);
			MimicState state = MimicWorld.get(level);
			if (driven) {
				for (ItemStack stack : this.carried) {
					this.spawnAtLocation(level, stack);
				}
			} else {
				state.stolen.addAll(this.carried);
			}
			this.carried.clear();
			long now = level.getServer().overworld().getGameTime();
			state.nextDouble = now + (driven ? 3600 + this.random.nextInt(3600) : 1800 + this.random.nextInt(3000));
			MimicWorld.save(level.getServer(), state);
		}
		this.discard();
	}

	/** The banishing: it cracks like a mirror and is gone for good. */
	public void shatter(ServerLevel level) {
		level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 40, 0.3, 0.8, 0.3, 0.1);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 30, 0.3, 0.8, 0.3, 0.02);
		for (int i = 0; i < 4; i++) {
			level.playSound(null, this.getX(), this.getY() + 1.0, this.getZ(), SoundEvents.GLASS.breakSound().orElseThrow(), SoundSource.HOSTILE, 1.5F, 0.4F + i * 0.2F);
		}
		level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PLAYER_DEATH, SoundSource.HOSTILE, 1.0F, 0.5F);
		for (ItemStack stack : this.carried) {
			this.spawnAtLocation(level, stack);
		}
		this.carried.clear();
		this.discard();
	}

	// ---------------------------------------------------------------- damage

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(level, source, damage);
		}
		if (!(source.getEntity() instanceof Player)) {
			return false;   // lava, falls, zombies: nothing touches it
		}
		if (getMode() == MODE_WATCH || damage >= this.getHealth() || this.getHealth() - damage <= this.getMaxHealth() * 0.5F) {
			level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PLAYER_HURT, SoundSource.HOSTILE, 1.0F, 0.5F);
			vanish(true);
			return true;
		}
		return super.hurtServer(level, source, damage);
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PLAYER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PLAYER_DEATH;
	}

	@Override
	public boolean isPushable() {
		return getMode() == MODE_HUNT;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distSqr) {
		return false;
	}

	@Override
	public boolean shouldShowName() {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putString("Copies", this.entityData.get(DATA_TARGET));
		output.putInt("Mode", getMode());
		output.putBoolean("Enraged", this.enraged);
		output.store("Carried", ItemStack.CODEC.listOf(), List.copyOf(this.carried));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_TARGET, input.getStringOr("Copies", ""));
		this.entityData.set(DATA_MODE, Math.clamp(input.getIntOr("Mode", MODE_WATCH), MODE_WATCH, MODE_HUNT));
		this.enraged = input.getBooleanOr("Enraged", false);
		this.carried.clear();
		input.read("Carried", ItemStack.CODEC.listOf()).ifPresent(this.carried::addAll);
	}

	/** Anything of the mimic's within range of this spot? */
	public static @Nullable DoubleEntity nearest(ServerLevel level, Vec3 pos, double range) {
		DoubleEntity best = null;
		double bestDist = range * range;
		for (DoubleEntity d : level.getEntities(Mimic.DOUBLE, e -> e.isAlive())) {
			double dist = d.distanceToSqr(pos);
			if (dist < bestDist) {
				bestDist = dist;
				best = d;
			}
		}
		return best;
	}

	/** For the copy on the client: who's being copied, as a player in that level (or null). */
	public @Nullable Player copiedPlayer() {
		UUID id = getCopied();
		return id == null ? null : this.level().getPlayerByUUID(id);
	}
}
