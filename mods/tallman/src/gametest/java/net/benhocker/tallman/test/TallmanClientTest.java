package net.benhocker.tallman.test;

import net.benhocker.tallman.Tallman;
import net.benhocker.tallman.ModContent;
import net.benhocker.tallman.mansion.TrophyLocator;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.benhocker.tallman.mansion.MansionManager;
import net.benhocker.tallman.shapeshift.Shapeshift;
import net.minecraft.client.CameraType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Spawns Tallman in front of the camera, takes screenshots, and checks the stare-to-fade rule. */
public class TallmanClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		noTreesInside(context);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			context.waitTicks(100);
			server.runCommand("time set 6000");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamemode spectator @a");
			server.runCommand("execute as @a at @s run tp @s ~ ~2 ~ 0 5");
			server.runCommand("execute as @a at @s run summon tallman:tallman ^-2 ^-2 ^13");
			context.waitTicks(40);
			context.takeScreenshot("tallman-gentleman");

			// Close-up next to a zombie for scale.
			server.runCommand("kill @e[type=tallman:tallman]");
			server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 -12");
			server.runCommand("execute as @a at @s rotated 0 0 run summon tallman:tallman ^-1 ^-2 ^8 {Rotation:[180f,0f]}");
			server.runCommand("execute as @a at @s rotated 0 0 run summon minecraft:zombie ^2 ^-2 ^8 {NoAI:1b,Rotation:[180f,0f]}");
			context.waitTicks(40);
			context.takeScreenshot("tallman-closeup");

			// Face to face, using the /tallman pose command.
			server.runCommand("kill @e[type=tallman:tallman]");
			server.runCommand("execute as @a at @s run tp @s ~ ~2 ~ 0 -8");
			context.waitTicks(5);
			server.runCommand("execute as @a at @s run tallman pose");
			context.waitTicks(30);
			context.takeScreenshot("tallman-face");
			server.runCommand("tallman clear");
			server.runCommand("execute as @a at @s run tp @s ~ ~-2 ~ 0 5");
			server.runCommand("kill @e[type=zombie]");
			server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 5");

			server.runCommand("kill @e[type=tallman:tallman]");
			server.runCommand("execute as @a at @s run summon tallman:tallman ^1 ^-2 ^5 {Disguise:1}");
			server.runCommand("execute as @a at @s run summon minecraft:sheep ^-2 ^-2 ^6 {NoAI:1b}");
			context.waitTicks(40);
			context.takeScreenshot("tallman-disguised-sheep");
			server.runCommand("kill @e[type=!player]");

			// Stare test: in survival, looking straight at him, he should fade and be gone.
			server.runCommand("gamemode survival @a");
			server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 20");
			server.runCommand("execute as @a at @s run summon tallman:tallman ^ ^-3 ^20 {NoAI:0b}");
			context.waitTicks(30);
			context.takeScreenshot("tallman-being-stared-at");
			context.waitTicks(80);
			int left = server.computeOnServer(s -> s.overworld().getEntities(Tallman.TALLMAN, e -> true).size());
			Tallman.LOGGER.info("[test] Tallmen left after staring: {}", left);
			if (left != 0) {
				throw new AssertionError("Tallman should have faded after being stared at, but " + left + " remain");
			}

			onOffSwitch(context, world);
			mansionTour(context, world);
			String hat = server.computeOnServer(s -> TrophyLocator.locate(s.overworld(), ModContent.TOP_HAT, "top hat").getString());
			Tallman.LOGGER.info("[test] /tallman locate hat: {}", hat);
			if (!hat.contains("study")) {
				throw new AssertionError("Expected the hat in the study chest, got: " + hat);
			}
			caughtInside(context, world);
			hatAndMap(context, world);
			smallPlaces(context, world);
			signs(context, world);
		}
	}

	/** Builds the mansion with /tallman mansion tp and photographs the grounds and the scariest rooms. */
	private static void mansionTour(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		server.runCommand("gamemode spectator @a");
		server.runCommand("effect give @a night_vision infinite 0 true");
		server.runCommand("execute as @a run tallman mansion tp");
		context.waitTicks(100);
		BlockPos o = server.computeOnServer(s -> MansionManager.state(s.overworld()).origin());
		// camera spots in template coordinates: x, y, z, yaw, pitch
		shot(context, world, o, "mansion-front", 24, 24, -24, 8, 22);
		server.runCommand(String.format("summon armor_stand %d %d %d {Rotation:[180f,0f],equipment:{head:{id:\"tallman:top_hat\",count:1}}}",
			o.getX() + 26, o.getY() + 10, o.getZ() + 17));
		shot(context, world, o, "mansion-foyer", 28, 12, 11, 0, 15);
		shot(context, world, o, "mansion-bloody-bedroom", 19, 21, 12, 31, 28);
		shot(context, world, o, "mansion-crypt", 12, 5, 22, -90, 15);
		shot(context, world, o, "mansion-secret-passage", 46, 13, 26, 180, 20);
		shot(context, world, o, "mansion-tower-study", 45, 38, 29, 31, 35);

		// He's home: the candles light and he appears inside.
		// spectators don't count as visitors, so stand at the gate in creative
		server.runCommand("gamemode creative @a");
		server.runCommand(String.format("tp @a %d %d %d 0 0", o.getX() + 28, o.getY() + 10, o.getZ() - 2));
		server.runCommand("tallman home on");
		context.waitTicks(60);
		int home = server.computeOnServer(s -> (int) s.overworld().getEntities(Tallman.TALLMAN, e -> e.isHome()).size());
		Tallman.LOGGER.info("[test] Tallmen at home: {}", home);
		if (home != 1) {
			throw new AssertionError("Expected Tallman at home, found " + home);
		}
		server.runCommand("time set 18000");
		server.runCommand("effect clear @a night_vision");
		server.runCommand("gamemode spectator @a");
		shot(context, world, o, "mansion-home-at-night", 24, 20, -20, 8, 15);
		server.runCommand("tallman home off");
		context.waitTicks(60);
		int left = server.computeOnServer(s -> (int) s.overworld().getEntities(Tallman.TALLMAN, e -> e.isAlive()).size());
		Tallman.LOGGER.info("[test] Tallmen left after he went out: {}", left);
		server.runCommand("time set 6000");
	}

	/** He catches you in the foyer: doors lock, candles die, and you have to stare him down. */
	private static void caughtInside(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		BlockPos o = server.computeOnServer(s -> MansionManager.state(s.overworld()).origin());
		server.runCommand("kill @e[type=tallman:tallman]");
		server.runCommand("effect clear @a");
		server.runCommand("gamemode survival @a");
		server.runCommand(String.format("tp @a %d %d %d 0 0", o.getX() + 28, o.getY() + 10, o.getZ() + 13));
		server.runCommand("tallman home on");
		context.waitTicks(30);
		server.runCommand(String.format("tp @e[type=tallman:tallman] %d %d %d", o.getX() + 31, o.getY() + 10, o.getZ() + 20));
		context.waitTicks(30);
		int locked = server.computeOnServer(s -> MansionManager.state(s.overworld()).locked().size());
		Tallman.LOGGER.info("[test] Locked door blocks after he caught us: {}", locked);
		if (locked == 0) {
			throw new AssertionError("The doors should have slammed shut");
		}
		server.runCommand("execute as @a at @s anchored eyes facing entity @e[type=tallman:tallman,limit=1] eyes run tp @s ~ ~ ~ ~ ~");
		context.waitTicks(10);
		context.takeScreenshot("mansion-caught");
		context.waitTicks(100);
		int home = server.computeOnServer(s -> s.overworld().getEntities(Tallman.TALLMAN, e -> e.isHome() && !e.isFading()).size());
		int stillLocked = server.computeOnServer(s -> MansionManager.state(s.overworld()).locked().size());
		Tallman.LOGGER.info("[test] After the stare-down: {} at home, {} door blocks locked", home, stillLocked);
		if (home != 0 || stillLocked != 0) {
			throw new AssertionError("Staring him down should send him away and open the doors");
		}
		server.runCommand("effect clear @a");
	}

	/** Wear his hat and become a sheep; piece a map together and check it points home. */
	private static void hatAndMap(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		server.runCommand("gamemode creative @a");
		server.runCommand("item replace entity @a armor.head with tallman:top_hat");
		server.runCommand("item replace entity @a hotbar.0 with tallman:mansion_map");
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 180 10");
		context.waitTicks(5);
		boolean shifted = server.computeOnServer(s -> {
			var player = s.getPlayerList().getPlayers().get(0);
			Shapeshift.toggle(player);
			return Shapeshift.state(player).active();
		});
		context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(40);
		context.takeScreenshot("shapeshifted");
		context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
		boolean tracking = server.computeOnServer(s -> s.getPlayerList().getPlayers().get(0).getInventory().getItem(0)
			.has(DataComponents.LODESTONE_TRACKER));
		Tallman.LOGGER.info("[test] Shapeshifted: {}, map points home: {}", shifted, tracking);
		if (!shifted || !tracking) {
			throw new AssertionError("Expected the hat to shapeshift and the map to track the mansion");
		}
	}

	/** In a normal world, trees must never grow inside the haunted places. */
	private static void noTreesInside(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false)
				.adjustSettings(settings -> settings.setSeed("tallman-forest")).create()) {
			var server = world.getServer();
			context.waitTicks(60);
			server.runCommand("gamemode spectator @a");
			server.runCommand("gamerule advance_time false");
			server.runCommand("time set 6000");
			for (String name : new String[] {"haunted_cottage", "ruined_chapel", "boarded_cabin"}) {
				BlockPos found = server.computeOnServer(s -> {
					ServerLevel level = s.overworld();
					var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(
						ResourceKey.create(Registries.STRUCTURE, Tallman.id(name)));
					var hit = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(structure),
						BlockPos.ZERO, 100, false);
					return hit == null ? null : hit.getFirst();
				});
				if (found == null) {
					Tallman.LOGGER.info("[test] no {} within range", name);
					continue;
				}
				server.runCommand("tp @a " + found.getX() + " 200 " + found.getZ());
				context.waitTicks(100);
				int leaves = server.computeOnServer(s -> {
					ServerLevel level = s.overworld();
					var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(Tallman.id(name));
					StructureStart start = level.structureManager().getStructureAt(
						level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, found).below(), structure);
					if (start == null) {
						return -1;
					}
					// the building itself, not the wider area the structure reserves around it
					BoundingBox box = start.getPieces().get(0).getBoundingBox();
					int count = 0;
					for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY() + 1, box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
						// the houses use logs themselves, but never leaves
						if (level.getBlockState(pos).is(BlockTags.LEAVES)) {
							count++;
							Tallman.LOGGER.info("[test]   {} at {} (box {})", level.getBlockState(pos), pos.immutable(), box);
						}
					}
					return count;
				});
				Tallman.LOGGER.info("[test] {} at {}: {} leaf blocks inside", name, found, leaves);
				server.runCommand("execute positioned " + found.getX() + " 0 " + found.getZ()
					+ " positioned over world_surface run tp @a ~-4 ~10 ~-14 -15 30");
				context.waitTicks(40);
				context.takeScreenshot("worldgen-" + name);
				if (leaves > 0) {
					throw new AssertionError(name + " has " + leaves + " leaf blocks inside");
				}
			}
		}
	}

	/** The bloody signs, from about where you'd first notice them. */
	private static void signs(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		server.runCommand("tp @a 2000 100 2000 180 15");
		context.waitTicks(60);
		server.runCommand("fill 1990 99 1985 2010 99 2000 minecraft:grass_block");
		server.runCommand("fill 1990 100 1985 2010 110 2000 minecraft:air");
		server.runCommand("setblock 1994 100 1993 tallman:bloody_sign[facing=south,message=0]");
		server.runCommand("setblock 1997 100 1993 tallman:bloody_sign[facing=south,message=1]");
		server.runCommand("setblock 2000 100 1993 tallman:bloody_sign[facing=south,message=2]");
		server.runCommand("setblock 2003 100 1993 tallman:bloody_sign[facing=south,message=3]");
		server.runCommand("setblock 2006 100 1993 tallman:bloody_sign[facing=south,message=4]");
		server.runCommand("fill 1993 100 1988 2007 103 1988 minecraft:stone_bricks");
		server.runCommand("setblock 2000 101 1989 tallman:bloody_wall_sign[facing=south,message=5]");
		server.runCommand("tp @a 2000 100 2000 180 5");
		context.waitTicks(40);
		context.takeScreenshot("bloody-signs");
	}

	/** /tallman disable sends him away and keeps him away; nothing of ours is on the pause screen. */
	private static void onOffSwitch(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		java.util.function.IntSupplier count = () -> server.computeOnServer(s -> s.overworld().getEntities(Tallman.TALLMAN, e -> true).size());
		server.runCommand("execute as @a at @s run summon tallman:tallman ^ ^ ^10");
		context.waitTicks(5);
		type(context, server, "tallman disable");
		context.waitTicks(5);
		if (count.getAsInt() != 0) {
			throw new AssertionError("/tallman disable should remove Tallman");
		}
		server.runCommand("execute as @a at @s run summon tallman:tallman ^ ^ ^10");
		context.waitTicks(5);
		if (count.getAsInt() != 0) {
			throw new AssertionError("Tallman shouldn't stay while switched off");
		}
		plainPauseScreen(context);
		type(context, server, "tallman enable");
		server.runCommand("execute as @a at @s run summon tallman:tallman ^ ^ ^10");
		context.waitTicks(5);
		if (count.getAsInt() != 1) {
			throw new AssertionError("/tallman enable should let him back");
		}
		server.runCommand("kill @e[type=tallman:tallman]");
		Tallman.LOGGER.info("[test] on/off switch works");
	}

	/** Types it as the world's owner with cheats off. */
	private static void type(ClientGameTestContext context, TestServerContext server, String command) {
		server.runOnServer(s -> s.getWorldData().setAllowCommands(false));
		context.runOnClient(c -> c.player.connection.sendCommand(command));
		context.waitTicks(10);
		server.runOnServer(s -> s.getWorldData().setAllowCommands(true));
	}

	/** The pause screen has Minecraft's own buttons and nothing else. Its own labels are all translatable; ours never were. */
	private static void plainPauseScreen(ClientGameTestContext context) {
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(10);
		context.takeScreenshot("pause-screen");
		String extra = context.computeOnClient(c -> net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(c.gui.screen()).stream()
				.filter(w -> !(w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents))
				.map(w -> w.getMessage().getString()).toList().toString());
		if (!extra.equals("[]")) {
			throw new AssertionError("the pause screen should only have Minecraft's own buttons, but has " + extra);
		}
		context.setScreen(() -> null);
	}

	private static void shot(ClientGameTestContext context, TestSingleplayerContext world, BlockPos o, String name,
			int x, int y, int z, int yaw, int pitch) {
		world.getServer().runCommand(String.format("tp @a %d %d %d %d %d", o.getX() + x, o.getY() + y, o.getZ() + z, yaw, pitch));
		context.waitTicks(40);
		context.takeScreenshot(name);
	}

	private static void smallPlaces(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		server.runCommand("effect give @a night_vision infinite 0 true");
		String[][] places = {{"haunted_cottage", "6", "-10"}, {"ruined_chapel", "9", "-14"}, {"boarded_cabin", "5", "-10"}};
		int x = -600;
		for (String[] place : places) {
			server.runCommand("tp @a " + x + " 140 0");
			context.waitTicks(80);
			server.runCommand("execute positioned " + x + " 0 0 positioned over world_surface run place template tallman:" + place[0] + " ~ ~-1 ~");
			server.runCommand("execute positioned " + (x + Integer.parseInt(place[1])) + " 0 " + place[2] + " positioned over world_surface run tp @a ~ ~7 ~ 0 25");
			context.waitTicks(60);
			context.takeScreenshot(place[0]);
			x -= 200;
		}
	}
}
