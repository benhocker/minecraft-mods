package net.benhocker.hollowreef;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Hollow Reef's on/off switch, off until you turn it on. Kept as "enabled" in config/hollowreef.json and flipped in game
 * with {@code /hollowreef enable|disable} or the pause menu button. No restart needed. Off: anyone
 * in the reef is sent up to the Overworld, the Hollow Shell stops working, new worlds don't start
 * in the reef, loose Drifters outside it vanish, and new Overworld chunks generate dry again. The reef and its buildings are kept for when
 * you switch it back on.
 */
public final class HollowSwitch {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static volatile Boolean enabled;
	private static volatile Integer floodLevel;

	private HollowSwitch() {
	}

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("hollowreef.json");
	}

	public static boolean enabled() {
		Boolean on = enabled;
		if (on == null) {
			JsonObject o = read();
			on = o.has("enabled") && o.get("enabled").getAsBoolean();
			enabled = on;
		}
		return on;
	}

	/** Top of the water when the Overworld is flooded: "flood_level" in the config, default 128. */
	public static int floodLevel() {
		Integer level = floodLevel;
		if (level == null) {
			JsonObject o = read();
			try {
				level = o.has("flood_level") ? o.get("flood_level").getAsInt() : 128;
			} catch (RuntimeException e) {
				level = 128;
			}
			floodLevel = level;
		}
		return level;
	}

	public static void set(boolean on) {
		enabled = on;
		JsonObject o = read();
		o.addProperty("enabled", on);
		try {
			Files.createDirectories(path().getParent());
			Files.writeString(path(), GSON.toJson(o) + "\n", StandardCharsets.UTF_8);
		} catch (IOException e) {
			HollowReef.LOGGER.warn("Couldn't save {}: {}", path(), e.toString());
		}
		HollowReef.LOGGER.info("Hollow Reef is now {}.", on ? "on" : "off");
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
			HollowReef.LOGGER.warn("Couldn't read {}: {}", path(), e.toString());
		}
		return new JsonObject();
	}
}
