package net.benhocker.tallman;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.benhocker.tallman.mansion.MansionManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Tallman's on/off switch, kept as "enabled" in config/tallman.json and flipped in game with
 * {@code /tallman enable|disable} or the button in the pause menu. Off means he leaves right
 * away and stops spawning, talking, whispering and building his mansion. No restart needed.
 */
public final class ModSwitch {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static volatile Boolean enabled;

	private ModSwitch() {
	}

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("tallman.json");
	}

	public static boolean enabled() {
		Boolean on = enabled;
		if (on == null) {
			JsonObject o = read();
			on = !o.has("enabled") || o.get("enabled").getAsBoolean();
			enabled = on;
		}
		return on;
	}

	/** Switch Tallman on or off for this game, now and on later launches. */
	public static void set(MinecraftServer server, boolean on) {
		enabled = on;
		JsonObject o = read();
		o.addProperty("enabled", on);
		if (!o.has("anthropic_api_key")) {
			o.addProperty("anthropic_api_key", "");
		}
		try {
			Files.createDirectories(path().getParent());
			Files.writeString(path(), GSON.toJson(o) + "\n", StandardCharsets.UTF_8);
		} catch (IOException e) {
			Tallman.LOGGER.warn("Couldn't save {}: {}", path(), e.toString());
		}
		if (!on) {
			for (ServerLevel level : server.getAllLevels()) {
				level.getEntities(Tallman.TALLMAN, e -> true).forEach(e -> e.discard());
				MansionManager.sendAway(level);   // candles out, doors unlocked
			}
		}
		Tallman.LOGGER.info("Tallman is now {}.", on ? "on" : "off");
	}

	private static JsonObject read() {
		try {
			if (Files.exists(path())) {
				JsonObject o = GSON.fromJson(Files.readString(path(), StandardCharsets.UTF_8), JsonObject.class);
				if (o != null) {
					return o;
				}
			}
		} catch (IOException | RuntimeException e) {
			Tallman.LOGGER.warn("Couldn't read {}: {}", path(), e.toString());
		}
		return new JsonObject();
	}
}
