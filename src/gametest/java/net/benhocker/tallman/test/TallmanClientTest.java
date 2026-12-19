package net.benhocker.tallman.test;

import net.benhocker.tallman.Tallman;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Spawns Tallman in front of the camera, takes screenshots, and checks the stare-to-fade rule. */
public class TallmanClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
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
		}
	}
}
