package net.benhocker.tallman.chat;

import net.benhocker.tallman.ModSwitch;
import net.benhocker.tallman.Tallman;
import net.benhocker.tallman.entity.TallmanEntity;
import net.benhocker.tallman.entity.TallmanSpawner;
import net.benhocker.tallman.mansion.MansionManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Tallman talks. He answers everything you type in chat, after a pause, as a dark red
 * {@code <Tallman>} line only you can see. While he's out stalking you he also whispers
 * short lines above your hotbar.
 *
 * <p>Answers come from {@link Lines}, or from Claude if config/tallman.json has an API key.
 */
public final class TallmanChat {
	/** Range at which he counts as "around" for whispers and for what he knows. */
	private static final double NEAR = 96.0;
	/** Longest we wait for Claude before falling back to a written line. */
	private static final int AI_TIMEOUT_TICKS = 240;

	private static final Random RANDOM = new Random();
	private static final Map<UUID, Lines.Recent> RECENT = new HashMap<>();
	private static final Map<UUID, List<ClaudeClient.Turn>> HISTORY = new HashMap<>();
	private static final Map<UUID, Long> NEXT_WHISPER = new HashMap<>();
	private static final List<Pending> PENDING = new ArrayList<>();

	private record Pending(UUID player, long due, long giveUp, String fallback, @Nullable CompletableFuture<String> ai) {
	}

	private TallmanChat() {
	}

	public static void init() {
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> onChat(sender, message.signedContent()));
		ServerTickEvents.END_SERVER_TICK.register(TallmanChat::tickReplies);
		ServerTickEvents.END_LEVEL_TICK.register(TallmanChat::tickWhispers);
	}

	// ------------------------------------------------------------------ replies

	private static void onChat(ServerPlayer player, String text) {
		if (text.isBlank() || player.isSpectator() || !ModSwitch.enabled()) {
			return;
		}
		ServerLevel level = player.level();
		Lines.Situation s = situation(level, player);
		UUID id = player.getUUID();
		String fallback = Lines.reply(text, s, RANDOM, RECENT.computeIfAbsent(id, k -> new Lines.Recent()));

		CompletableFuture<String> ai = null;
		ChatConfig config = ChatConfig.load();
		if (config.usesClaude()) {
			List<ClaudeClient.Turn> history = HISTORY.computeIfAbsent(id, k -> new ArrayList<>());
			addTurn(history, "user", text);
			ai = ClaudeClient.ask(config.apiKey, config.model, Persona.system(s), List.copyOf(history));
		}
		long now = level.getServer().getTickCount();
		// a creepy pause before he answers: 1.5 to 4 seconds
		long due = now + 30 + RANDOM.nextInt(50);
		PENDING.add(new Pending(id, due, due + AI_TIMEOUT_TICKS, fallback, ai));
	}

	private static void tickReplies(MinecraftServer server) {
		long now = server.getTickCount();
		Iterator<Pending> it = PENDING.iterator();
		while (it.hasNext()) {
			Pending p = it.next();
			if (now < p.due()) {
				continue;
			}
			String line;
			if (p.ai() == null) {
				line = p.fallback();
			} else if (p.ai().isDone() && !p.ai().isCompletedExceptionally() && !p.ai().isCancelled()) {
				line = Persona.clean(p.ai().join());
				if (line.isEmpty()) {
					line = p.fallback();
				}
			} else if (p.ai().isDone() || now >= p.giveUp()) {
				p.ai().whenComplete((r, e) -> {
					if (e != null) {
						Tallman.LOGGER.warn("Tallman couldn't reach Claude, using a written line: {}", e.toString());
					}
				});
				p.ai().cancel(true);
				line = p.fallback();
			} else {
				continue;   // still waiting on Claude
			}
			it.remove();
			ServerPlayer player = server.getPlayerList().getPlayer(p.player());
			if (player == null) {
				continue;
			}
			if (p.ai() != null) {
				addTurn(HISTORY.computeIfAbsent(p.player(), k -> new ArrayList<>()), "assistant", line);
			}
			say(player, line);
		}
	}

	/** Puts a {@code <Tallman> line} in this player's chat. */
	public static void say(ServerPlayer player, String line) {
		player.sendSystemMessage(Component.literal("<Tallman> " + line).withStyle(ChatFormatting.DARK_RED));
	}

	/** Keeps a short, alternating user/assistant history, as the Messages API wants. */
	static void addTurn(List<ClaudeClient.Turn> history, String role, String text) {
		if (!history.isEmpty() && history.getLast().role().equals(role)) {
			ClaudeClient.Turn last = history.removeLast();
			history.add(new ClaudeClient.Turn(role, last.text() + "\n" + text));
		} else {
			history.add(new ClaudeClient.Turn(role, text));
		}
		while (history.size() > 16 || (!history.isEmpty() && !history.getFirst().role().equals("user"))) {
			history.removeFirst();
		}
	}

	// ------------------------------------------------------------------ whispers

	private static void tickWhispers(ServerLevel level) {
		if (level.getGameTime() % 20 != 0 || !ModSwitch.enabled()) {
			return;
		}
		long now = level.getGameTime();
		for (ServerPlayer player : level.players()) {
			if (player.isSpectator() || !player.isAlive()) {
				continue;
			}
			UUID id = player.getUUID();
			Long next = NEXT_WHISPER.get(id);
			if (next == null) {
				NEXT_WHISPER.put(id, now + cooldown());
				continue;
			}
			if (now < next || nearestTallman(level, player) == null) {
				continue;
			}
			if (RANDOM.nextFloat() < 0.25F) {
				whisper(player);
				NEXT_WHISPER.put(id, now + cooldown());
			}
		}
	}

	/** 45 to 150 seconds between whispers. */
	private static long cooldown() {
		return 20L * (45 + RANDOM.nextInt(105));
	}

	/** Shows a whispered line above this player's hotbar. */
	public static void whisper(ServerPlayer player) {
		Lines.Situation s = situation(player.level(), player);
		String line = Lines.whisper(s, RANDOM, RECENT.computeIfAbsent(player.getUUID(), k -> new Lines.Recent()));
		player.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), true);
	}

	// ------------------------------------------------------------------ what he knows

	private static @Nullable TallmanEntity nearestTallman(ServerLevel level, ServerPlayer player) {
		TallmanEntity nearest = null;
		double best = NEAR * NEAR;
		for (TallmanEntity t : level.getEntities(Tallman.TALLMAN, e -> e.isAlive() && !e.isFading())) {
			double d = t.distanceToSqr(player);
			if (d < best) {
				best = d;
				nearest = t;
			}
		}
		return nearest;
	}

	static Lines.Situation situation(ServerLevel level, ServerPlayer player) {
		long day = level.getOverworldClockTime() / 24000L;
		TallmanEntity near = nearestTallman(level, player);
		ItemStack held = player.getMainHandItem();
		return new Lines.Situation(
			player.getName().getString(),
			day,
			day >= TallmanSpawner.FIRST_DAY,
			level.isDarkOutside(),
			!level.canSeeSky(player.blockPosition()),
			player.getHealth() <= 6.0F,
			held.isEmpty() ? null : held.getHoverName().getString(),
			player.getAttachedOrCreate(Tallman.TIMES_CAUGHT),
			MansionManager.inTerritory(level, player.blockPosition()),
			near != null,
			near != null && near.isDisguised()
		);
	}
}
