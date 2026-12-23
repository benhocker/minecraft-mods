package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import com.mojang.logging.LogUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * The haunting as a whole: the switch, whether it's awake, how awake, and the quiet days that have been bought. The parts
 * (bait, signs, hunts and so on) each have their own class and ask this one whether they may run.
 */
public final class Haunt {
    public static final long DAY = 24000;
    /** No stretch of bought peace is longer than this, so a changed clock can't make one last for ever. */
    private static final long LONGEST_QUIET = 10 * DAY;
    /** Each point of stirring during a quiet takes this many ticks off it. */
    private static final int STIR_QUIET = 60;

    private static final Logger LOGGER = LogUtils.getLogger();

    private record Task(int at, Runnable run) {}

    private static final List<Task> TASKS = new ArrayList<>();
    /** Players with a menu up, as told by their game. Nothing is sprung on them. */
    private static final Set<UUID> BUSY = new HashSet<>();

    /** How often each thing has happened since the world was opened. */
    static final Map<String, Integer> COUNTS = new TreeMap<>();

    private Haunt() {}

    static void register() {
        ServerPlayNetworking.registerGlobalReceiver(Busy.TYPE, (payload, context) -> {
            if (payload.busy()) BUSY.add(context.player().getUUID());
            else BUSY.remove(context.player().getUUID());
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Config.load());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> BUSY.remove(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            TASKS.clear();
            BUSY.clear();
            COUNTS.clear();
            Mine.forget();
            Nightmare.forget();
            Scares.forget();
            Lull.forget();
            Helpers.forget();
            Others.forget();
            Monsters.forget();
        });
        ServerTickEvents.END_SERVER_TICK.register(Haunt::tick);
    }

    private static void tick(MinecraftServer server) {
        runTasks(server);
        HauntState state = HauntState.get(server);
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            Catch.tick(player, state);
            Mine.tick(player, state);
            Nightmare.tick(player, state);
            Helpers.tick(player, state);
        }
        if (!state.enabled) return;
        state.nextCatch = Math.min(state.nextCatch, server.overworld().getGameTime() + Pace.get().gap);
        if (state.quietUntil - clock(server) > LONGEST_QUIET) state.quietUntil = clock(server) + LONGEST_QUIET;
        if (active(server) && server.getTickCount() % Pace.get().creep == 0 && state.wake < HauntState.MOST) state.wake++;
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            if (!player.isAlive() || player.isSpectator()) continue;
            Bait.tick(player, state);
            Signs.tick(player, state);
            Hunt.tick(player, state);
            Scares.tick(player);
            Monsters.tick(player);
        }
        Lull.tick(server);
        Doors.tick(server);
        if (server.getTickCount() % 20 == 0) state.save(server);
    }

    // ---------------------------------------------------------------- the state of things

    /** The overworld's own clock, which sleeping moves on: bought days pass in bed too. */
    public static long clock(MinecraftServer server) {
        return server.overworld().getOverworldClockTime();
    }

    public static boolean quiet(MinecraftServer server) {
        return clock(server) < HauntState.get(server).quietUntil;
    }

    /** Switched on, woken, and not paid off. */
    public static boolean active(MinecraftServer server) {
        HauntState state = HauntState.get(server);
        return state.enabled && state.awake && !quiet(server);
    }

    /** Whether something may be sprung on this player right now. */
    public static boolean ready(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !BUSY.contains(player.getUUID());
    }

    /** The player did something it can feel. During a quiet it uses the quiet up instead. */
    public static void stir(MinecraftServer server, int amount) {
        HauntState state = HauntState.get(server);
        if (!state.enabled) return;
        if (quiet(server)) state.quietUntil -= (long) amount * STIR_QUIET;
        else state.wake = Math.clamp(state.wake + amount, 0, HauntState.MOST);
        state.save(server);
    }

    /** The player's mistake: from now on it's awake. Does nothing the second time. */
    public static void rouse(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        HauntState state = HauntState.get(server);
        if (!state.enabled || state.awake) return;
        state.awake = true;
        state.wake = Math.max(state.wake, 60);
        state.signIn = Signs.FIRST;
        state.save(server);
        hear(player, Things.GROAN, player.position().add(0, -12, 0), 2f, 1f);
        tell(player, "Far below you, something turns over in its sleep.");
    }

    /** Peace for some days, starting now or added to what's left. The base is left alone and what was left there goes. */
    public static void calm(MinecraftServer server, double days, int wakeDrop) {
        HauntState state = HauntState.get(server);
        state.quietUntil = Math.min(Math.max(state.quietUntil, clock(server)) + (long) (days * DAY), clock(server) + LONGEST_QUIET);
        state.wake = Math.max(0, state.wake - wakeDrop);
        state.signs = Math.max(0, state.signs - (int) Math.ceil(days * 2));
        state.huntAt = -1;
        Hunt.clear(server);
        state.save(server);
    }

    /** The switch. Off, everything the haunting put in the world goes and everything it took comes back. */
    public static void setEnabled(MinecraftServer server, boolean on) {
        HauntState state = HauntState.get(server);
        state.enabled = on;
        if (!on) {
            TASKS.clear();
            Hunt.clear(server);
            Bait.remove(server, state);
            Signs.removeAll(server, state);
            Doors.removeAll(server);
        }
        state.save(server);
    }

    // ---------------------------------------------------------------- helpers

    /** Runs something in a while. Lost if the world closes first, so nothing that matters may depend on it. */
    static void later(MinecraftServer server, int ticks, Runnable run) {
        TASKS.add(new Task(server.getTickCount() + ticks, run));
    }

    private static void runTasks(MinecraftServer server) {
        List<Runnable> due = new ArrayList<>();
        for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
            Task task = it.next();
            if (task.at > server.getTickCount()) continue;
            due.add(task.run);
            it.remove();
        }
        due.forEach(Runnable::run);
    }

    /** A sound only this player hears, from somewhere in the world. */
    public static void hear(ServerPlayer player, SoundEvent sound, Vec3 at, float volume, float pitch) {
        player.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.HOSTILE, at.x, at.y, at.z, volume, pitch, player.getRandom().nextLong()));
    }

    public static void tell(ServerPlayer player, String line) {
        player.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    /** For the log: what came of it all is hard to tell afterwards otherwise. */
    static void happened(String what) {
        COUNTS.merge(what, 1, Integer::sum);
        LOGGER.info("Happened: {}", what);
    }

    static boolean inOverworld(ServerPlayer player) {
        return player.level().dimension().equals(Level.OVERWORLD);
    }

    static int between(ServerPlayer player, int min, int max) {
        return min + player.getRandom().nextInt(max - min + 1);
    }
}
