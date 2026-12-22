package net.benhocker.merrydeep.test;

import static net.benhocker.merrydeep.test.MerrydeepClientTest.check;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.log;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.player;

import java.util.Set;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.player.LocalPlayer;

/** Merrydeep underfoot, against real land and real water in the Overworld, before and after a visit. */
public class WalkClientTest implements FabricClientGameTest {
    private static final int Y = 200;

    @Override
    public void runTest(ClientGameTestContext context) {
        ScareClientTest.config("{\"scare_level\": \"off\", \"scare_volume\": 1, \"flashing\": true}");
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            // A strip of land and a tank of water, up in the air.
            server.runCommand("execute in minecraft:overworld run forceload add 0 0 48 32");
            context.waitTicks(20);
            server.runCommand("execute in minecraft:overworld run fill 0 199 0 40 199 4 minecraft:stone");
            server.runCommand("execute in minecraft:overworld run fill 0 199 10 40 210 18 minecraft:glass");
            server.runCommand("execute in minecraft:overworld run fill 1 200 11 39 210 17 minecraft:water");

            double[] land = steps(context, server, "minecraft:overworld", Y, 2.5);
            String swim = swim(context, server);
            ErrandClientTest.arrive(context, server);
            double[] town = steps(context, server, "merrydeep:merrydeep", 32, 0.5);
            String[] how = {"walking", "sprinting", "sneaking", "a hop's height", "a hop's time"};
            for (int i = 0; i < how.length; i++) {
                log(how[i] + ": land " + land[i] + ", Merrydeep " + town[i]);
                check(Math.abs(town[i] - land[i]) < Math.max(0.05 * land[i], i == 4 ? 1.1 : 0), how[i] + " should feel like land: " + land[i] + " and " + town[i]);
            }

            // Jump again in mid-air, and hold it, to swim up. Letting go brings you down, and it never hurts.
            put(context, server, "merrydeep:merrydeep", 20.5, 32, 0.5);
            context.getInput().holdKeyFor(o -> o.keyJump, 2);
            context.waitTicks(3);
            context.getInput().holdKeyFor(o -> o.keyJump, 90);
            double top = context.computeOnClient(c -> c.player.getY());
            check(top > 40, "a second jump should swim up: " + top);
            int fell = 0;
            while (!context.computeOnClient(c -> c.player.onGround()) && ++fell < 200) context.waitTick();
            log("up to " + top + ", down in " + fell + " ticks");
            check(fell < 60 && server.computeOnServer(s -> player(s).getHealth()) == 20f, "down again briskly, and unhurt: " + fell);

            // The ladder, without the boots.
            put(context, server, "merrydeep:merrydeep", 81, 32, 10.8);
            context.runOnClient(c -> c.player.setYRot(0));
            for (int i = 0; i < 40 && context.computeOnClient(c -> c.player.getY()) < 51; i++) context.getInput().holdKeyFor(o -> o.keyUp, 10);
            check(context.computeOnClient(c -> c.player.getY()) >= 51, "the ladder should go all the way up: " + context.computeOnClient(c -> c.player.getY()));

            server.runCommand("merrydeep disable");
            context.waitTicks(40);
            String after = swim(context, server);
            log("swimming before " + swim + ", after " + after);
            check(swim.equals(after) && swim.startsWith("true"), "swimming anywhere else should be just as it was: " + swim + ", " + after);
            log("WalkClientTest finished");
        } finally {
            ScareClientTest.config("{\"scare_level\": \"high\", \"scare_volume\": 1, \"flashing\": true}");
        }
    }

    private static void put(ClientGameTestContext context, TestServerContext server, String where, double x, double y, double z) {
        server.runCommand("execute as @p in " + where + " run tp @s " + x + " " + y + " " + z + " -90 0");
        context.waitTicks(30);
    }

    /** Blocks a tick walking, sprinting and sneaking, then how high a hop goes and how many ticks it takes. */
    private static double[] steps(ClientGameTestContext context, TestServerContext server, String where, double y, double z) {
        double[] steps = new double[5];
        for (int i = 0; i < 3; i++) {
            put(context, server, where, 5.5, y, z);
            if (i == 1) context.getInput().holdKey(o -> o.keySprint);
            if (i == 2) context.getInput().holdKey(o -> o.keyShift);
            context.getInput().holdKey(o -> o.keyUp);
            context.waitTicks(15);
            double from = context.computeOnClient(c -> c.player.getX());
            context.waitTicks(40);
            steps[i] = (context.computeOnClient(c -> c.player.getX()) - from) / 40;
            if (i == 1) {
                check(context.computeOnClient(c -> c.player.isSprinting() && !c.player.isSwimming() && c.player.getPose() == net.minecraft.world.entity.Pose.STANDING), "sprinting should be on your feet in " + where);
                check(server.computeOnServer(s -> !player(s).isSwimming()), "and the server should think so too");
            }
            context.getInput().releaseKey(o -> o.keyUp);
            if (i == 1) context.getInput().releaseKey(o -> o.keySprint);
            if (i == 2) context.getInput().releaseKey(o -> o.keyShift);
        }
        put(context, server, where, 5.5, y, z);
        // Held all the way: one hop, not a swim.
        context.getInput().holdKey(o -> o.keyJump);
        context.waitTick();
        while (!context.computeOnClient(c -> c.player.onGround()) && ++steps[4] < 60) {
            steps[3] = Math.max(steps[3], context.computeOnClient(c -> c.player.getY()) - y);
            context.waitTick();
        }
        context.getInput().releaseKey(o -> o.keyJump);
        return steps;
    }

    /** Whether sprinting underwater swims, how far it gets, and how far you float and sink. */
    private static String swim(ClientGameTestContext context, TestServerContext server) {
        put(context, server, "minecraft:overworld", 3.5, Y, 14.5);
        context.getInput().holdKeyFor(o -> o.keyJump, 40);
        double up = context.computeOnClient(c -> c.player.getY());
        context.waitTicks(20);
        double sunk = up - context.computeOnClient(c -> c.player.getY());
        context.getInput().holdKey(o -> o.keySprint);
        context.getInput().holdKeyFor(o -> o.keyUp, 40);
        boolean swims = context.computeOnClient(c -> ((LocalPlayer) c.player).isSwimming());
        double far = context.computeOnClient(c -> c.player.getX());
        context.getInput().releaseKey(o -> o.keySprint);
        return String.format(java.util.Locale.ROOT, "%b, up %.1f, down %.2f, along %.1f", swims, up - Y, sunk, far - 3.5);
    }
}
