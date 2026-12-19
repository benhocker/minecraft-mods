package net.benhocker.tallman.mansion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import com.mojang.serialization.Codec;
import net.benhocker.tallman.ModContent;
import net.benhocker.tallman.Tallman;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.benhocker.tallman.entity.TallmanEntity;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jspecify.annotations.Nullable;

/**
 * Tallman's mansion: one per world, 300 to 500 blocks from spawn. It's built the first time a
 * player comes within {@link #BUILD_RANGE} blocks. While anyone is nearby, Tallman comes and goes:
 * when he's home the upstairs candles burn; when they're dark, he's out.
 */
public final class MansionManager {
	public static final AttachmentType<MansionState> STATE = AttachmentRegistry.create(
		Tallman.id("mansion"), b -> b.persistent(MansionState.CODEC));
	/** Set on a world's first tick: true if the world is new, so the mansion may be placed on its own. */
	public static final AttachmentType<Boolean> AUTO_SITE = AttachmentRegistry.create(
		Tallman.id("mansion_auto_site"), b -> b.persistent(Codec.BOOL));
	private static final Identifier TEMPLATE = Tallman.id("mansion");
	private static final ResourceKey<LootTable> REFILL_LOOT = ResourceKey.create(Registries.LOOT_TABLE, Tallman.id("chests/mansion_refill"));
	/** Refill check: about once an in-game day. */
	private static final long REFILL_EVERY = 24000L;

	public static final int BUILD_RANGE = 160;
	/** Inside this range the mansion is his territory: no ordinary stalking here. */
	public static final int TERRITORY = 200;

	private MansionManager() {
	}

	public static void init() {
	}

	// ---------------------------------------------------------------- queries

	public static @Nullable MansionState state(ServerLevel anyLevel) {
		ServerLevel overworld = anyLevel.getServer().overworld();
		return overworld.getAttached(STATE);
	}

	public static @Nullable BlockPos mansionCenter(ServerLevel anyLevel) {
		MansionState state = state(anyLevel);
		return state == null ? null : state.center();
	}

	public static boolean inTerritory(ServerLevel level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD) {
			return false;
		}
		MansionState state = level.getAttached(STATE);
		return state != null && horizontalDist(state.center(), pos) < TERRITORY;
	}

	public static boolean isInsideHouse(ServerLevel level, BlockPos pos) {
		MansionState state = level.dimension() == Level.OVERWORLD ? level.getAttached(STATE) : null;
		if (state == null || !state.placed()) {
			return false;
		}
		BlockPos o = state.origin();
		int x = pos.getX() - o.getX(), y = pos.getY() - o.getY(), z = pos.getZ() - o.getZ();
		return x >= MansionLayout.HOUSE_X0 && x <= MansionLayout.HOUSE_X1
			&& z >= MansionLayout.HOUSE_Z0 && z <= MansionLayout.HOUSE_Z1
			&& y >= MansionLayout.HOUSE_Y0 && y <= MansionLayout.HOUSE_Y1;
	}

	private static double horizontalDist(BlockPos a, BlockPos b) {
		double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	// ---------------------------------------------------------------- ticking

	public static void tick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0) {
			return;
		}
		MansionState state = level.getAttached(STATE);
		Boolean auto = level.getAttached(AUTO_SITE);
		if (auto == null) {
			// A world that has been played before the mod arrived already has its land explored;
			// there the mansion only appears when someone runs /tallman mansion.
			auto = level.getGameTime() < 6000L;
			level.setAttached(AUTO_SITE, auto);
		}
		if (state == null) {
			if (!auto) {
				return;
			}
			state = new MansionState(chooseSite(level), false, false, 0L);
			level.setAttached(STATE, state);
			Tallman.LOGGER.info("Tallman's mansion will stand at {}, {}", state.center().getX(), state.center().getZ());
		}
		boolean someoneNear = false;
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && horizontalDist(state.center(), player.blockPosition()) < BUILD_RANGE) {
				someoneNear = true;
				break;
			}
		}
		if (!someoneNear) {
			return;
		}
		if (!state.placed()) {
			state = build(level, state);
			if (state == null) {
				return;
			}
		}
		tickHome(level, state);
		tickRefill(level, level.getAttached(STATE));
	}

	/** Build a mansion close to a player (for worlds that existed before the mod). */
	public static @Nullable MansionState buildNear(ServerLevel level, ServerPlayer player) {
		double yaw = Math.toRadians(player.getYRot());
		int dist = 70;
		int x = Mth.floor(player.getX() - Math.sin(yaw) * dist);
		int z = Mth.floor(player.getZ() + Math.cos(yaw) * dist);
		level.setAttached(AUTO_SITE, true);
		return build(level, new MansionState(new BlockPos(x, 0, z), false, false, 0L));
	}

	/** Some containers slowly fill up again with lesser loot. The study and crypt never do. */
	private static void tickRefill(ServerLevel level, @Nullable MansionState state) {
		if (state == null || !state.placed()) {
			return;
		}
		long now = level.getGameTime();
		if (state.nextRefill() == 0L) {
			level.setAttached(STATE, state.withNextRefill(now + REFILL_EVERY));
			return;
		}
		if (now < state.nextRefill()) {
			return;
		}
		for (BlockPos rel : MansionLayout.REFILL) {
			BlockPos pos = state.toWorld(rel);
			if (level.isLoaded(pos)
				&& level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container
				&& container.isEmpty() && container.getLootTable() == null
				&& level.getRandom().nextFloat() < 0.6F) {
				container.setLootTable(REFILL_LOOT, level.getRandom().nextLong());
				container.setChanged();
			}
		}
		level.setAttached(STATE, state.withNextRefill(now + REFILL_EVERY));
	}

	// ---------------------------------------------------------------- caught inside

	/** He's caught someone: every doorway near them slams shut and locks, and the candles go out. */
	public static void lockDown(ServerLevel level, ServerPlayer player) {
		MansionState state = level.getAttached(STATE);
		if (state == null || !state.placed() || !state.locked().isEmpty()) {
			return;
		}
		List<BlockPos> locked = new ArrayList<>();
		BlockState door = ModContent.LOCKED_DOOR.defaultBlockState();
		AABB playerBox = player.getBoundingBox().inflate(0.3);
		for (int[] d : MansionLayout.DOORWAYS) {
			BlockPos a = state.toWorld(new BlockPos(d[0], d[1], d[2]));
			BlockPos b = state.toWorld(new BlockPos(d[3], d[4], d[5]));
			AABB box = new AABB(Vec3.atLowerCornerOf(a), Vec3.atLowerCornerOf(b).add(1, 1, 1));
			if (box.getCenter().distanceTo(player.position()) > 24.0 || box.intersects(playerBox)) {
				continue;
			}
			for (BlockPos pos : BlockPos.betweenClosed(a, b)) {
				if (level.getBlockState(pos).isAir()) {
					level.setBlock(pos, door, Block.UPDATE_ALL);
					locked.add(pos.immutable());
				}
			}
			Vec3 c = box.getCenter();
			level.playSound(null, c.x, c.y, c.z, SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, 2.0F, 0.5F);
			level.playSound(null, c.x, c.y, c.z, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.5F, 0.6F);
		}
		// every candle in reach goes out
		BlockPos p = player.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(p.offset(-20, -8, -20), p.offset(20, 12, 20))) {
			BlockState here = level.getBlockState(pos);
			if (here.getBlock() instanceof CandleBlock && here.getValue(CandleBlock.LIT)) {
				level.setBlock(pos, here.setValue(CandleBlock.LIT, false), Block.UPDATE_ALL);
			}
		}
		level.playSound(null, p, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 0.6F);
		level.setAttached(STATE, state.withLocked(locked));
	}

	/** The doors open again. */
	public static void unlock(ServerLevel level) {
		MansionState state = level.getAttached(STATE);
		if (state == null || state.locked().isEmpty()) {
			return;
		}
		for (BlockPos pos : state.locked()) {
			if (level.getBlockState(pos).is(ModContent.LOCKED_DOOR)) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
		BlockPos first = state.locked().get(0);
		level.playSound(null, first, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 1.0F, 0.5F);
		level.setAttached(STATE, state.withLocked(List.of()));
	}

	public static boolean isLockedDown(ServerLevel level) {
		MansionState state = level.getAttached(STATE);
		return state != null && !state.locked().isEmpty();
	}

	/** Pick a dry, fairly flat spot 300 to 500 blocks from spawn. */
	private static BlockPos chooseSite(ServerLevel level) {
		BlockPos spawn = level.getRespawnData().pos();
		RandomSource random = RandomSource.create(level.getSeed() ^ 0x7A11_3A45L);
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		RandomState randomState = level.getChunkSource().randomState();
		BlockPos best = null;
		int bestSpread = Integer.MAX_VALUE;
		for (int attempt = 0; attempt < 64; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double dist = 300.0 + random.nextDouble() * 200.0;
			int x = spawn.getX() + Mth.floor(Math.cos(angle) * dist);
			int z = spawn.getZ() + Mth.floor(Math.sin(angle) * dist);
			int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
			boolean dry = true;
			for (int dx = -24; dx <= 24; dx += 12) {
				for (int dz = -20; dz <= 20; dz += 10) {
					int surface = generator.getFirstOccupiedHeight(x + dx, z + dz, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
					int floor = generator.getFirstOccupiedHeight(x + dx, z + dz, Heightmap.Types.OCEAN_FLOOR_WG, level, randomState);
					if (surface > floor || surface < level.getSeaLevel()) {
						dry = false;
					}
					lo = Math.min(lo, surface);
					hi = Math.max(hi, surface);
				}
			}
			if (dry && hi - lo < bestSpread) {
				bestSpread = hi - lo;
				best = new BlockPos(x, 0, z);
				if (bestSpread <= 6) {
					break;
				}
			}
		}
		if (best == null) {
			best = new BlockPos(spawn.getX() + 400, 0, spawn.getZ());
		}
		return best;
	}

	/** Level the ground and build the mansion. */
	public static @Nullable MansionState build(ServerLevel level, MansionState state) {
		StructureTemplate template = level.getServer().getStructureTemplateManager().get(TEMPLATE).orElse(null);
		if (template == null) {
			Tallman.LOGGER.error("Mansion template is missing");
			return null;
		}
		int sx = MansionLayout.SIZE_X, sz = MansionLayout.SIZE_Z;
		int x0 = state.center().getX() - sx / 2, z0 = state.center().getZ() - sz / 2;
		for (int cx = (x0 >> 4) - 1; cx <= ((x0 + sx) >> 4) + 1; cx++) {
			for (int cz = (z0 >> 4) - 1; cz <= ((z0 + sz) >> 4) + 1; cz++) {
				level.getChunk(cx, cz);   // make sure the terrain exists
			}
		}
		List<Integer> heights = new ArrayList<>();
		for (int x = MansionLayout.HOUSE_X0; x <= MansionLayout.HOUSE_X1; x += 4) {
			for (int z = MansionLayout.HOUSE_Z0; z <= MansionLayout.HOUSE_Z1; z += 4) {
				heights.add(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0 + x, z0 + z) - 1);
			}
		}
		Collections.sort(heights);
		// keep the crypt above bedrock, even on a superflat world
		int ground = Math.max(heights.get(heights.size() / 2), level.getMinY() + MansionLayout.GROUND + 2);

		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState dirt = Blocks.DIRT.defaultBlockState();
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = 0; x < sx; x++) {
			for (int z = 0; z < sz; z++) {
				for (int y = ground + 1; y <= ground + MansionLayout.SIZE_Y; y++) {
					pos.set(x0 + x, y, z0 + z);
					if (!level.getBlockState(pos).isAir()) {
						level.setBlock(pos, air, Block.UPDATE_CLIENTS);
					}
				}
				pos.set(x0 + x, ground, z0 + z);
				level.setBlock(pos, grass, Block.UPDATE_CLIENTS);
				for (int y = ground - 1; y > ground - 24; y--) {
					pos.set(x0 + x, y, z0 + z);
					BlockState here = level.getBlockState(pos);
					if (!here.isAir() && here.getFluidState().isEmpty() && !here.canBeReplaced()) {
						break;
					}
					level.setBlock(pos, dirt, Block.UPDATE_CLIENTS);
				}
			}
		}
		MansionState placed = new MansionState(new BlockPos(state.center().getX(), ground, state.center().getZ()), true, false, 0L);
		BlockPos origin = placed.origin();
		template.placeInWorld(level, origin, origin, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
		level.setAttached(STATE, placed);
		Tallman.LOGGER.info("Built Tallman's mansion at {}", placed.center());
		return placed;
	}

	private static void tickHome(ServerLevel level, MansionState state) {
		long now = level.getGameTime();
		if (now >= state.nextToggle()) {
			boolean home = !state.home();
			long stay = home ? 3600 + level.getRandom().nextInt(3600) : 2400 + level.getRandom().nextInt(2400);
			state = state.withHome(home, now + stay);
			level.setAttached(STATE, state);
		}
		if (state.locked().isEmpty()) {
			setCandles(level, state, state.home());
		}

		List<? extends TallmanEntity> all = level.getEntities(Tallman.TALLMAN, e -> e.isAlive() && !e.isFading());
		List<TallmanEntity> atHome = new ArrayList<>();
		for (TallmanEntity t : all) {
			if (t.isHome()) {
				atHome.add(t);
			} else if (state.home()) {
				t.discard();  // he's gone home
			}
		}
		if (state.home() && atHome.isEmpty()) {
			BlockPos spot = state.toWorld(MansionLayout.WANDER[level.getRandom().nextInt(MansionLayout.WANDER.length)]);
			if (!level.isLoaded(spot)) {
				Tallman.LOGGER.debug("Mansion spot {} isn't loaded", spot);
			} else {
				TallmanEntity tallman = Tallman.TALLMAN.create(level, EntitySpawnReason.EVENT);
				if (tallman != null) {
					tallman.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, level.getRandom().nextFloat() * 360.0F, 0.0F);
					tallman.setHome(true);
					boolean added = level.addFreshEntity(tallman);
					Tallman.LOGGER.info("Tallman came home to {} (added: {})", spot, added);
				}
			}
		} else if (!state.home()) {
			for (TallmanEntity t : atHome) {
				t.fadeAway(level, null, false);
			}
		}
		if (!state.locked().isEmpty() && atHome.stream().noneMatch(TallmanEntity::isBlocking)) {
			unlock(level);  // he's gone, or let you go
		}
	}

	private static void setCandles(ServerLevel level, MansionState state, boolean lit) {
		for (BlockPos rel : MansionLayout.CANDLES) {
			BlockPos pos = state.toWorld(rel);
			if (!level.isLoaded(pos)) {
				continue;
			}
			BlockState here = level.getBlockState(pos);
			if (here.getBlock() instanceof CandleBlock && here.getValue(CandleBlock.LIT) != lit) {
				level.setBlock(pos, here.setValue(CandleBlock.LIT, lit), Block.UPDATE_ALL);
			}
		}
	}

	/** He was stared down at home: he leaves for a good while. */
	public static void sendAway(ServerLevel level) {
		MansionState state = level.getAttached(STATE);
		if (state != null) {
			level.setAttached(STATE, state.withHome(false, level.getGameTime() + 3600 + level.getRandom().nextInt(2400)));
			setCandles(level, state, false);
			unlock(level);
		}
	}

	/** For /tallman home on|off. */
	public static boolean forceHome(ServerLevel level, boolean home) {
		MansionState state = level.getAttached(STATE);
		if (state == null) {
			return false;
		}
		level.setAttached(STATE, state.withHome(home, level.getGameTime() + 6000));
		return true;
	}
}
