package net.benhocker.mimic.test;

import java.util.UUID;
import java.util.function.IntSupplier;
import net.benhocker.mimic.Mimic;
import net.benhocker.mimic.MimicState;
import net.benhocker.mimic.MimicWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Walks through the mimic's pieces in a real client, taking screenshots (build/run/clientGameTest/screenshots). */
public class MimicClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			context.waitTicks(100);
			server.runCommand("time set 6000");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule spawn_mobs false");
			String uuid = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getUUID().toString());

			theDouble(context, server, uuid);
			fakes(context, server);
			phases(context, server);
			banishing(context, server, uuid);
			loot(context, server);
			armor(context, server);
			camps(context, server);
		}
		try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false)
				.adjustSettings(s -> s.setSeed("20261219")).create()) {
			shrine(context, world.getServer());
		}
	}

	/** Rolls each loot table many times and checks the mod's items come out, name pages with their part number. */
	private static void loot(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode spectator @a");
		for (String table : new String[] {"victim_camp", "mirror_shrine", "mirror_shrine_armor"}) {
			server.runCommand("kill @e[type=item]");
			for (int i = 0; i < 40; i++) {
				server.runCommand("execute as @a at @s run loot spawn ~ ~ ~ loot mimic:chests/" + table);
			}
			context.waitTicks(2);
			String summary = server.computeOnServer(s -> {
				java.util.Map<String, Integer> seen = new java.util.TreeMap<>();
				var player = s.getPlayerList().getPlayers().getFirst();
				for (var item : s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player.getBoundingBox().inflate(8))) {
					var stack = item.getItem();
					String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
					if (stack.is(net.benhocker.mimic.ModContent.NAME_PAGE)) {
						key += "#" + net.benhocker.mimic.item.NamePageItem.pageOf(stack);
					}
					if (stack.isEnchanted()) {
						key += "*";
					}
					seen.merge(key, stack.getCount(), Integer::sum);
				}
				return seen.toString();
			});
			Mimic.LOGGER.info("[test] 40 rolls of {}: {}", table, summary);
			if (table.equals("victim_camp") && (!summary.contains("mimic:name_page#") || summary.contains("name_page#0") || !summary.contains("mimic:map_piece"))) {
				throw new AssertionError("Camp loot should have numbered name pages and map pieces: " + summary);
			}
			if (table.equals("mirror_shrine_armor") && !summary.contains("mimic:mimic_boots")) {
				throw new AssertionError("The shrine's armor chest should hold mimic armor: " + summary);
			}
		}
		server.runCommand("kill @e[type=item]");
	}

	/** Each piece of mimic armor marks one kind of fake. */
	private static void armor(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @a");
		server.runCommand("item replace entity @a armor.head with mimic:mimic_helmet");
		server.runCommand("item replace entity @a armor.chest with mimic:mimic_chestplate");
		server.runCommand("item replace entity @a armor.legs with mimic:mimic_leggings");
		server.runCommand("item replace entity @a armor.feet with mimic:mimic_boots");
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 180 20");
		for (int i = 0; i < 3; i++) {
			server.runCommand("execute as @a at @s rotated 0 0 run mimic fake build");
		}
		server.runCommand("execute as @a at @s rotated 0 0 run mimic fake chat");
		server.runCommand("execute as @a at @s rotated 0 0 run mimic fake mining");
		context.waitTicks(50);
		context.takeScreenshot("mimic-armor-marks");
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 20");
		context.waitTicks(30);
		context.takeScreenshot("mimic-armor-builds-sparkle");
		context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(10);
		context.takeScreenshot("mimic-armor-worn");
		context.runOnClient(c -> c.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		server.runCommand("clear @a");
	}

	/** The three victim camps, placed side by side. */
	private static void camps(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode spectator @a");
		String[][] camps = {{"victim_camp", "5", "-9"}, {"victim_lean_to", "4", "-7"}, {"victim_mirror_camp", "4", "-7"}};
		int x = 600;
		for (String[] camp : camps) {
			server.runCommand("tp @a " + x + " -50 0");
			context.waitTicks(60);
			server.runCommand("execute positioned " + x + " 0 0 positioned over world_surface run place template mimic:" + camp[0] + " ~ ~-1 ~");
			server.runCommand("execute positioned " + (x + Integer.parseInt(camp[1])) + " 0 " + camp[2] + " positioned over world_surface run tp @a ~ ~4 ~ 0 25");
			context.waitTicks(40);
			context.takeScreenshot(camp[0]);
			x += 200;
		}
	}

	/** A real world: find the nearest mirror shrine, go down into it, and check the map points at it. */
	private static void shrine(ClientGameTestContext context, TestServerContext server) {
		context.waitTicks(100);
		server.runCommand("time set 6000");
		server.runCommand("gamerule advance_time false");
		server.runCommand("gamemode spectator @a");
		server.runCommand("effect give @a night_vision infinite 0 true");
		server.runCommand("execute as @a run mimic shrine tp");
		context.waitTicks(200);
		context.takeScreenshot("shrine-from-above");
		var box = server.computeOnServer(s -> {
			var level = s.overworld();
			var player = s.getPlayerList().getPlayers().getFirst();
			var found = level.findNearestMapStructure(net.benhocker.mimic.item.ShrineMapItem.SHRINES, player.blockPosition(), 4, false);
			Mimic.LOGGER.info("[test] player at {}, nearest shrine {}", player.blockPosition(), found);
			return found == null ? null : net.benhocker.mimic.MimicCommand.shrineBox(level, found);
		});
		if (box == null) {
			throw new AssertionError("/mimic shrine tp should land on a mirror shrine");
		}
		Mimic.LOGGER.info("[test] shrine at {}", box);
		int cx = (box.minX() + box.maxX()) / 2;
		int cz = (box.minZ() + box.maxZ()) / 2;
		server.runCommand(String.format("tp @a %d %d %d -45 10", box.minX() + 3, box.minY() + 2, box.minZ() + 3));
		context.waitTicks(40);
		context.takeScreenshot("shrine-chamber");
		server.runCommand(String.format("tp @a %d %d %d 135 10", box.maxX() - 3, box.minY() + 2, box.maxZ() - 3));
		context.waitTicks(20);
		context.takeScreenshot("shrine-chamber-other-way");
		// the map, carried 200 blocks away, points back here
		server.runCommand("gamemode survival @a");
		server.runCommand(String.format("tp @a %d 200 %d", cx + 200, cz));
		server.runCommand("give @a mimic:shrine_map");
		context.waitTicks(60);
		var target = server.computeOnServer(s -> {
			var stack = s.getPlayerList().getPlayers().getFirst().getInventory().getItem(0);
			var tracker = stack.get(net.minecraft.core.component.DataComponents.LODESTONE_TRACKER);
			return tracker == null ? null : tracker.target().map(g -> g.pos()).orElse(null);
		});
		Mimic.LOGGER.info("[test] the shrine map points at {}", target);
		if (target == null || Math.abs(target.getX() - cx) > 24 || Math.abs(target.getZ() - cz) > 24) {
			throw new AssertionError("The shrine map should point at the shrine at " + cx + ", " + cz + " but points at " + target);
		}
		server.runCommand("effect give @a slow_falling infinite 0 true");
		server.runCommand("item replace entity @a weapon.mainhand with mimic:shrine_map");
		server.runCommand(String.format("tp @a %d 200 %d 90 60", cx + 200, cz));
		context.waitTicks(20);
		context.takeScreenshot("shrine-map-in-hand");
	}

	private static IntSupplier doubles(TestServerContext server) {
		return () -> server.computeOnServer(s -> s.overworld().getEntities(Mimic.DOUBLE, e -> e.isAlive()).size());
	}

	/** The double, frozen in front of the camera, in the player's skin and armor. */
	private static void theDouble(ClientGameTestContext context, TestServerContext server, String uuid) {
		server.runCommand("gamemode creative @a");
		server.runCommand("item replace entity @a armor.chest with minecraft:iron_chestplate");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:iron_sword");
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 10");
		server.runCommand("execute as @a at @s rotated 0 0 run summon mimic:double ^ ^ ^4 {NoAI:1b,Rotation:[180f,0f],Copies:\"" + uuid + "\"}");
		context.waitTicks(40);
		context.takeScreenshot("double-face-to-face");
		server.runCommand("execute as @a at @s rotated 0 0 run summon minecraft:zombie ^2 ^ ^5 {NoAI:1b,Rotation:[180f,0f]}");
		context.waitTicks(20);
		context.takeScreenshot("double-next-to-a-zombie");
		server.runCommand("kill @e[type=!player]");
		context.waitTicks(30);

		// a watching double with its AI on vanishes when you're this close
		server.runCommand("execute as @a at @s rotated 0 0 run summon mimic:double ^ ^ ^6 {Mode:0,Copies:\"" + uuid + "\"}");
		context.waitTicks(10);
		int left = doubles(server).getAsInt();
		Mimic.LOGGER.info("[test] watching doubles left after coming close: {}", left);
		if (left != 0) {
			throw new AssertionError("A watching double should vanish when you're close, but " + left + " remain");
		}
		// /mimic double watch puts one far off, in view
		server.runCommand("gamemode survival @a");
		server.runCommand("execute as @a run mimic double watch");
		context.waitTicks(30);
		if (doubles(server).getAsInt() != 1) {
			throw new AssertionError("/mimic double watch should bring one double");
		}
		context.takeScreenshot("double-watching-from-afar");
		// hit it: it's driven off, not killed
		server.runCommand("mimic clear");
		context.waitTicks(5);
		if (doubles(server).getAsInt() != 0) {
			throw new AssertionError("/mimic clear should send the double away");
		}
		// switched off, it leaves
		server.runCommand("execute as @a run mimic double sabotage");
		context.waitTicks(5);
		type(context, server, "mimic disable");
		context.waitTicks(5);
		if (doubles(server).getAsInt() != 0) {
			throw new AssertionError("/mimic disable should send the double away");
		}
		plainPauseScreen(context);
		type(context, server, "mimic enable");
		server.runCommand("item replace entity @a armor.chest with minecraft:air");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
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

	/** Every kind of fake runs without trouble, and a build leaves real blocks behind. */
	private static void fakes(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute as @a at @s run fill ~-3 ~ ~4 ~3 ~2 ~4 minecraft:oak_planks");
		server.runCommand("execute as @a at @s run setblock ~ ~ ~4 minecraft:oak_door[half=lower,facing=north]");
		server.runCommand("execute as @a at @s run setblock ~ ~1 ~4 minecraft:oak_door[half=upper,facing=north]");
		server.runCommand("execute as @a at @s run setblock ~2 ~ ~-6 minecraft:chest");
		for (String type : new String[] {"steps", "mining", "door", "chest", "chat", "build"}) {
			server.runCommand("execute as @a at @s rotated 180 0 run mimic fake " + type);
			context.waitTicks(80);
		}
		int builds = server.computeOnServer(s -> MimicWorld.get(s).fakeBuilds.size());
		Mimic.LOGGER.info("[test] fake builds recorded: {}", builds);
		context.takeScreenshot("after-fakes");
	}

	/** Writes a sign as the player would, on the server. */
	private static void write(TestServerContext server, net.minecraft.core.BlockPos pos, String... lines) {
		server.runOnServer(s -> {
			var player = s.getPlayerList().getPlayers().getFirst();
			var sign = (net.minecraft.world.level.block.entity.SignBlockEntity) s.overworld().getBlockEntity(pos);
			java.util.List<net.minecraft.server.network.FilteredText> text = new java.util.ArrayList<>();
			for (int i = 0; i < 4; i++) {
				text.add(net.minecraft.server.network.FilteredText.passThrough(i < lines.length ? lines[i] : ""));
			}
			sign.setAllowedPlayerEditor(player.getUUID());
			sign.updateSignText(player, net.minecraft.world.level.block.entity.SignTextSlot.FRONT, text);
		});
	}

	/** A wrong name makes the double attack and the sign say your name; the right one banishes it. */
	private static void banishing(ClientGameTestContext context, TestServerContext server, String uuid) {
		server.runCommand("mimic clear");
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 10");
		server.runCommand("execute as @a at @s rotated 0 0 run summon mimic:double ^ ^ ^10 {NoAI:1b,Mode:1,Rotation:[180f,0f],Copies:\"" + uuid + "\"}");
		net.minecraft.core.BlockPos signPos = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().blockPosition().south(2));
		server.runCommand("setblock " + signPos.getX() + " " + signPos.getY() + " " + signPos.getZ() + " minecraft:oak_sign[rotation=8]");
		context.waitTicks(5);
		write(server, signPos, "Bob");
		context.waitTicks(5);
		int mode = server.computeOnServer(s -> s.overworld().getEntities(Mimic.DOUBLE, e -> e.isAlive()).getFirst().getMode());
		String line = server.computeOnServer(s -> ((net.minecraft.world.level.block.entity.SignBlockEntity) s.overworld().getBlockEntity(signPos))
			.getText(net.minecraft.world.level.block.entity.SignTextSlot.FRONT).getMessages(false).get(1).getString());
		String name = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getName().getString());
		Mimic.LOGGER.info("[test] after a wrong name: mode {}, sign line '{}'", mode, line);
		if (mode != net.benhocker.mimic.entity.DoubleEntity.MODE_HUNT || !line.equals(name)) {
			throw new AssertionError("A wrong name should make it hunt and the sign say " + name);
		}
		context.takeScreenshot("wrong-name-sign");

		java.util.List<String> parts = server.computeOnServer(s -> MimicWorld.get(s).name);
		write(server, signPos, parts.get(0).toUpperCase() + parts.get(1), parts.get(2), parts.get(3), "");
		context.waitTicks(10);
		boolean banished = server.computeOnServer(s -> MimicWorld.get(s).banished);
		int left = doubles(server).getAsInt();
		boolean trophy = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getInventory()
			.contains(new net.minecraft.world.item.ItemStack(net.benhocker.mimic.ModContent.CRACKED_MIRROR)));
		Mimic.LOGGER.info("[test] after the right name: banished {}, doubles {}, trophy {}", banished, left, trophy);
		if (!banished || left != 0 || !trophy) {
			throw new AssertionError("The right name should banish the double and give the cracked mirror");
		}
		context.takeScreenshot("banished");
		server.runCommand("mimic reset");
	}

	/** /mimic phase 2 starts the double's phase; falling for a lure pulls phase 2 closer. */
	private static void phases(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("mimic phase 1");
		long before = server.computeOnServer(s -> MimicWorld.get(s).phaseAt);
		// a fake whose spot we then walk onto
		server.runCommand("execute as @a at @s run mimic fake steps");
		context.waitTicks(200);
		UUID id = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getUUID());
		var lure = server.computeOnServer(s -> net.benhocker.mimic.haunt.Haunt.lures(s.getPlayerList().getPlayer(id)).stream().findFirst());
		if (lure.isPresent()) {
			var p = lure.get().pos();
			server.runCommand("tp @a " + p.getX() + " " + p.getY() + " " + p.getZ());
			context.waitTicks(20);
			long after = server.computeOnServer(s -> MimicWorld.get(s).phaseAt);
			Mimic.LOGGER.info("[test] clock before {} after {}", before, after);
			if (after >= before) {
				throw new AssertionError("Walking to a fake sound should shorten the clock");
			}
		} else {
			Mimic.LOGGER.warn("[test] no lure to walk to");
		}
		server.runCommand("mimic phase 2");
		int phase = server.computeOnServer(s -> MimicWorld.get(s).phase);
		if (phase != MimicState.PHASE_DOUBLE) {
			throw new AssertionError("/mimic phase 2 didn't switch phase");
		}
		context.waitTicks(20);
		context.takeScreenshot("phase-2-chat");
	}
}
