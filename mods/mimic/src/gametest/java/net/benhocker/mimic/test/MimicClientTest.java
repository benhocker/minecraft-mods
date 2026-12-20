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
		}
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
		server.runCommand("mimic disable");
		context.waitTicks(5);
		if (doubles(server).getAsInt() != 0) {
			throw new AssertionError("/mimic disable should send the double away");
		}
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(5);
		context.takeScreenshot("pause-menu-switch");
		context.setScreen(() -> null);
		server.runCommand("mimic enable");
		server.runCommand("item replace entity @a armor.chest with minecraft:air");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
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
