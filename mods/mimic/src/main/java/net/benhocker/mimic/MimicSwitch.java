package net.benhocker.mimic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * The mimic's on/off switch, kept as "enabled" in config/mimic.json and flipped in game with
 * {@code /mimic enable|disable} or the button in the pause menu. Off means the double leaves at
 * once and nothing is faked until it's switched back on. No restart needed.
 */
public final class MimicSwitch {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static volatile Boolean enabled;

	private MimicSwitch() {
	}

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("mimic.json");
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

	public static void set(MinecraftServer server, boolean on) {
		enabled = on;
		JsonObject o = read();
		o.addProperty("enabled", on);
		try {
			Files.createDirectories(path().getParent());
			Files.writeString(path(), GSON.toJson(o) + "\n", StandardCharsets.UTF_8);
		} catch (IOException e) {
			Mimic.LOGGER.warn("Couldn't save {}: {}", path(), e.toString());
		}
		if (!on) {
			for (ServerLevel level : server.getAllLevels()) {
				level.getEntities(Mimic.DOUBLE, e -> true).forEach(d -> d.vanish(false));
			}
		}
		Mimic.LOGGER.info("The mimic is now {}.", on ? "on" : "off");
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
			Mimic.LOGGER.warn("Couldn't read {}: {}", path(), e.toString());
		}
		return new JsonObject();
	}
}
