package net.benhocker.mimic.haunt;

import java.util.ArrayList;
import java.util.List;
import net.benhocker.mimic.MimicState;
import net.benhocker.mimic.MimicWorld;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The things the unseen mimic fakes. Sounds are sent to the one player only, so nobody else
 * hears them. Builds and opened doors are real.
 */
public final class Fakes {
	public enum Type { STEPS, MINING, DOOR, CHEST, CHAT, BUILD }

	/** Things you'd type. Some come with footsteps somewhere, for you to go and look. */
	private static final String[] LINES = {
		"hello?", "who's there", "did you hear that", "wait for me", "i'm right behind you", "can you hear me?",
		"i can see you", "brb", "stop copying me", "is someone else here?", "it's just me", "why did you leave",
		"you left the door open", "don't turn around", "i'm home", "that wasn't me",
	};
	private static final String[] LURE_LINES = {
		"over here", "come look at this", "follow me", "found some iron", "found diamonds!! come here", "help",
	};

	/** With Don't Wake It in the world: come to the mine, or once you're down there, to the wrong lift. */
	private static final String[] MINE_LINES = {"i found the way down", "there's a mine over here", "come see this hole"};
	private static final String[] LIFT_LINES = {"the lift's over here!!", "found the way out", "this way, i can see the lift"};

	private Fakes() {
	}

	/** Pick a fake at random and do it. */
	public static void any(ServerPlayer player, MimicState state) {
		RandomSource random = player.getRandom();
		int roll = random.nextInt(100);
		Type type = roll < 30 ? Type.STEPS : roll < 42 ? Type.MINING : roll < 56 ? Type.DOOR : roll < 66 ? Type.CHEST
			: roll < 82 ? Type.CHAT : Type.BUILD;
		run(player, type);
	}

	public static boolean run(ServerPlayer player, Type type) {
		boolean done = switch (type) {
			case STEPS -> steps(player);
			case MINING -> mining(player);
			case DOOR -> door(player);
			case CHEST -> chest(player);
			case CHAT -> chatLine(player);
			case BUILD -> build(player);
		};
		return done || steps(player);
	}

	// ---------------------------------------------------------------- sounds

	/** Play a sound at a spot, for this player's ears only. */
	static void sound(ServerPlayer player, Holder<SoundEvent> sound, SoundSource source, double x, double y, double z, float volume, float pitch) {
		player.connection.send(new ClientboundSoundPacket(sound, source, x, y, z, volume, pitch, player.getRandom().nextLong()));
		Marks.fakeSound(player, x, y, z);
	}

	static void sound(ServerPlayer player, SoundEvent sound, SoundSource source, Vec3 at, float volume, float pitch) {
		sound(player, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source, at.x, at.y, at.z, volume, pitch);
	}

	private static BlockSoundSet soundsAt(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getSounds(level);
	}

	/**
	 * Footsteps. Usually they come up behind you and stop a few blocks short. If Tallman is around,
	 * they walk away from you, toward him, for you to follow.
	 */
	public static boolean steps(ServerPlayer player) {
		return steps(player, TallmanLink.lureSpot(player.level(), player));
	}

	private static boolean steps(ServerPlayer player, @Nullable BlockPos bait) {
		ServerLevel level = player.level();
		Vec3 from;
		Vec3 to;
		if (bait != null) {
			Vec3 dir = Vec3.atBottomCenterOf(bait).subtract(player.position()).multiply(1, 0, 1).normalize();
			from = player.position().add(dir.scale(10.0));
			to = Vec3.atBottomCenterOf(bait);
		} else {
			BlockPos start = Spots.standSpot(level, player, 14.0, 20.0, 80.0, true);
			if (start == null) {
				return false;
			}
			from = Vec3.atBottomCenterOf(start);
			Vec3 dir = player.position().subtract(from).multiply(1, 0, 1);
			double len = dir.length();
			to = len <= 7.0 ? from : from.add(dir.scale((len - 7.0) / len));
		}
		double len = to.subtract(from).horizontalDistance();
		int count = Math.max(4, Math.min(24, (int) Math.round(len / 0.9)));
		boolean under = Spots.underground(level, player);
		BlockPos last = BlockPos.containing(from);
		for (int i = 0; i <= count; i++) {
			Vec3 at = from.lerp(to, i / (double) count);
			BlockPos feet = under
				? Spots.floorNear(level, Mth.floor(at.x), Mth.floor(at.y), Mth.floor(at.z), 3)
				: Spots.surface(level, Mth.floor(at.x), Mth.floor(at.z));
			if (feet == null) {
				continue;
			}
			last = feet;
			BlockPos floor = feet.below();
			Haunt.later(player, i * 7, p -> {
				BlockSoundSet set = soundsAt(level, floor);
				set.stepSound().ifPresent(step -> sound(p, step, SoundSource.PLAYERS, floor.getX() + 0.5, floor.getY() + 1.0,
					floor.getZ() + 0.5, set.volume() * 0.45F, set.pitch()));
			});
		}
		Haunt.addLure(player, Haunt.Kind.SOUND, last, 3.0, count * 7 + 900);
		return true;
	}

	/** Someone digging: a few hits on stone, the block breaking, the pop of picking it up. */
	public static boolean mining(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos bait = TallmanLink.lureSpot(level, player);
		BlockPos pos = bait != null ? bait.below() : Spots.solidSpot(level, player, 8.0, 15.0);
		if (pos == null) {
			return false;
		}
		BlockSoundSet set = soundsAt(level, pos);
		RandomSource random = player.getRandom();
		int hits = 4 + random.nextInt(5);
		for (int i = 0; i < hits; i++) {
			Haunt.later(player, i * 5, p -> set.hitSound().ifPresent(hit ->
				sound(p, hit, SoundSource.PLAYERS, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, (set.volume() + 1.0F) / 6.0F, set.pitch() * 0.5F)));
		}
		Haunt.later(player, hits * 5, p -> set.breakSound().ifPresent(brk ->
			sound(p, brk, SoundSource.PLAYERS, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, (set.volume() + 1.0F) / 2.0F, set.pitch() * 0.8F)));
		Haunt.later(player, hits * 5 + 5, p -> sound(p, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, Vec3.atCenterOf(pos), 0.2F,
			((p.getRandom().nextFloat() - p.getRandom().nextFloat()) * 0.7F + 1.0F) * 2.0F));
		BlockPos stand = Spots.floorNear(level, pos.getX(), pos.getY(), pos.getZ(), 3);
		Haunt.addLure(player, Haunt.Kind.SOUND, stand != null ? stand : pos, 3.5, hits * 5 + 900);
		return true;
	}

	/** A real door near you swings open while you aren't looking. No door? Then just the sound of one. */
	public static boolean door(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos door = findBlock(level, player, 14, 4, s -> s.getBlock() instanceof DoorBlock d
			&& DoorBlock.isWoodenDoor(s) && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && !d.isOpen(s));
		if (door != null) {
			BlockState state = level.getBlockState(door);
			((DoorBlock) state.getBlock()).setOpen(null, level, state, door, true);
			Marks.fakeSound(player, door.getX() + 0.5, door.getY() + 1.0, door.getZ() + 0.5);
			Haunt.addLure(player, Haunt.Kind.DOOR, door, 2.5, 1200);
			if (player.getRandom().nextFloat() < 0.6F) {
				Haunt.later(player, 60 + player.getRandom().nextInt(80), p -> {
					BlockState now = level.getBlockState(door);
					if (now.getBlock() instanceof DoorBlock d && d.isOpen(now) && !p.blockPosition().closerThan(door, 4.0)) {
						d.setOpen(null, level, now, door, false);
					}
				});
			}
			return true;
		}
		BlockPos bait = TallmanLink.lureSpot(level, player);
		BlockPos spot = bait != null ? bait : Spots.standSpot(level, player, 10.0, 16.0, 90.0, true);
		if (spot == null) {
			return false;
		}
		Vec3 at = Vec3.atCenterOf(spot);
		sound(player, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, at, 1.0F, 0.9F + player.getRandom().nextFloat() * 0.1F);
		Haunt.later(player, 25 + player.getRandom().nextInt(30), p ->
			sound(p, SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, at, 1.0F, 0.9F + p.getRandom().nextFloat() * 0.1F));
		Haunt.addLure(player, Haunt.Kind.SOUND, spot, 3.0, 900);
		return true;
	}

	/** Someone opening one of your chests, rummaging, and shutting it. */
	public static boolean chest(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos box = findBlock(level, player, 16, 4, s -> s.getBlock() instanceof ChestBlock || s.getBlock() instanceof BarrelBlock);
		BlockPos at = box;
		if (at == null) {
			BlockPos bait = TallmanLink.lureSpot(level, player);
			at = bait != null ? bait : Spots.standSpot(level, player, 10.0, 16.0, 90.0, true);
		}
		if (at == null) {
			return false;
		}
		boolean barrel = box != null && level.getBlockState(box).getBlock() instanceof BarrelBlock;
		Vec3 pos = Vec3.atCenterOf(at);
		RandomSource random = player.getRandom();
		sound(player, barrel ? SoundEvents.BARREL_OPEN : SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, pos, 0.5F, random.nextFloat() * 0.1F + 0.9F);
		Haunt.later(player, 40 + random.nextInt(40), p ->
			sound(p, barrel ? SoundEvents.BARREL_CLOSE : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, pos, 0.5F, p.getRandom().nextFloat() * 0.1F + 0.9F));
		Haunt.addLure(player, Haunt.Kind.SOUND, at, 3.0, 900);
		return true;
	}

	// ---------------------------------------------------------------- chat

	/** A chat line in your own name, that you never typed. Some ask you to come and look. */
	public static boolean chatLine(ServerPlayer player) {
		RandomSource random = player.getRandom();
		BlockPos mine = MineLink.lureSpot(player);
		if (mine != null) {
			String[] lines = MineLink.theirs(player.level()) ? LIFT_LINES : MINE_LINES;
			chat(player, lines[random.nextInt(lines.length)], true);
			steps(player, mine);
		} else if (random.nextFloat() < 0.35F) {
			chat(player, LURE_LINES[random.nextInt(LURE_LINES.length)], true);
			steps(player);
		} else {
			chat(player, LINES[random.nextInt(LINES.length)], true);
		}
		return true;
	}

	/** Shows "&lt;You&gt; text" to this player only. With the mimic helmet on, it's marked as fake. */
	public static void chat(ServerPlayer player, String text, boolean lure) {
		Component line;
		if (Marks.seesFakeChat(player)) {
			line = Component.translatable("chat.type.text", player.getDisplayName(), Component.literal(text))
				.withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC)
				.append(Component.literal("  (not you)").withStyle(ChatFormatting.DARK_GRAY));
		} else {
			line = Component.translatable("chat.type.text", player.getDisplayName(), Component.literal(text));
		}
		player.sendSystemMessage(line);
		if (lure) {
			Haunt.addLure(player, Haunt.Kind.CHAT, player.blockPosition(), 0.0, 600);
		}
	}

	// ---------------------------------------------------------------- builds

	/** A little something built behind your back: a dirt pillar, a torch, a crafting table, a sign with your name. */
	public static boolean build(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos spot = MineLink.theirs(level) ? null : Spots.standSpot(level, player, 7.0, 15.0, 70.0, true);
		if (spot == null || Spots.inView(player, Vec3.atCenterOf(spot))) {
			return false;
		}
		boolean under = Spots.underground(level, player);
		RandomSource random = player.getRandom();
		List<BlockPos> placed = new ArrayList<>();
		switch (random.nextInt(5)) {
			case 0 -> {   // a pillar, like you'd make to look around
				Block block = under ? Blocks.COBBLESTONE : Blocks.DIRT;
				int height = 2 + random.nextInt(2);
				for (int i = 0; i < height; i++) {
					place(level, spot.above(i), block.defaultBlockState(), placed);
				}
				if (random.nextBoolean()) {
					place(level, spot.above(height), Blocks.TORCH.defaultBlockState(), placed);
				}
			}
			case 1 -> place(level, spot, Blocks.TORCH.defaultBlockState(), placed);
			case 2 -> {
				place(level, spot, Blocks.CRAFTING_TABLE.defaultBlockState(), placed);
				if (random.nextFloat() < 0.4F) {
					place(level, spot.east(), Blocks.FURNACE.defaultBlockState(), placed);
				}
			}
			case 3 -> {   // "<you> was here"
				float yaw = (float) (Mth.atan2(player.getZ() - spot.getZ(), player.getX() - spot.getX()) * Mth.RAD_TO_DEG) - 90.0F;
				BlockState sign = Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, RotationSegment.convertToSegment(yaw));
				if (place(level, spot, sign, placed) && level.getBlockEntity(spot) instanceof SignBlockEntity be) {
					Component empty = Component.empty();
					be.setText(new SignText(List.of(empty, player.getName().copy(), Component.literal("was here"), empty),
						List.of(empty, empty, empty, empty), DyeColor.BLACK, false), SignTextSlot.FRONT);
				}
			}
			default -> {   // a short wall with a torch on it
				Direction side = random.nextBoolean() ? Direction.EAST : Direction.SOUTH;
				Block block = under ? Blocks.COBBLESTONE : Blocks.OAK_PLANKS;
				for (int i = -1; i <= 1; i++) {
					place(level, spot.relative(side, i), block.defaultBlockState(), placed);
				}
				place(level, spot.above(), Blocks.TORCH.defaultBlockState(), placed);
			}
		}
		if (placed.isEmpty()) {
			return false;
		}
		MimicState state = MimicWorld.get(level);
		state.fakeBuilds.addAll(placed);
		while (state.fakeBuilds.size() > 64) {
			state.fakeBuilds.removeFirst();
		}
		MimicWorld.save(level.getServer(), state);
		Haunt.addLure(player, Haunt.Kind.BUILD, spot, 3.0, 6000);
		return true;
	}

	private static boolean place(ServerLevel level, BlockPos pos, BlockState state, List<BlockPos> placed) {
		BlockState there = level.getBlockState(pos);
		if (!there.canBeReplaced() || !there.getFluidState().isEmpty() || !state.canSurvive(level, pos)) {
			return false;
		}
		level.setBlock(pos, state, Block.UPDATE_ALL);
		placed.add(pos.immutable());
		return true;
	}

	// ---------------------------------------------------------------- helpers

	/** A block near the player that matches, out of their sight; null if there's none. */
	private static @Nullable BlockPos findBlock(ServerLevel level, ServerPlayer player, int range, int height,
			java.util.function.Predicate<BlockState> match) {
		List<BlockPos> found = new ArrayList<>();
		BlockPos centre = player.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-range, -height, -range), centre.offset(range, height, range))) {
			if (level.isLoaded(pos) && match.test(level.getBlockState(pos)) && !Spots.inView(player, Vec3.atCenterOf(pos))
					&& !pos.closerThan(centre, 4.0)) {
				found.add(pos.immutable());
			}
		}
		return found.isEmpty() ? null : found.get(player.getRandom().nextInt(found.size()));
	}
}
