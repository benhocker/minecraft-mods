package net.benhocker.tallman.chat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.benhocker.tallman.Tallman;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/tallman.json in the game folder. Tallman answers with written lines unless an
 * Anthropic API key is put here, in which case he answers with Claude.
 *
 * <pre>{"anthropic_api_key": "", "model": "claude-haiku-5-5"}</pre>
 *
 * Read again on every message, so a key can be added without restarting the game.
 */
public final class ChatConfig {
	public static final String DEFAULT_MODEL = "claude-haiku-5-5";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public final String apiKey;
	public final String model;

	private ChatConfig(String apiKey, String model) {
		this.apiKey = apiKey;
		this.model = model;
	}

	public boolean usesClaude() {
		return !this.apiKey.isBlank();
	}

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("tallman.json");
	}

	public static ChatConfig load() {
		Path path = path();
		try {
			if (!Files.exists(path)) {
				JsonObject template = new JsonObject();
				template.addProperty("anthropic_api_key", "");
				template.addProperty("model", DEFAULT_MODEL);
				Files.createDirectories(path.getParent());
				Files.writeString(path, GSON.toJson(template) + "\n", StandardCharsets.UTF_8);
				return new ChatConfig("", DEFAULT_MODEL);
			}
			return parse(Files.readString(path, StandardCharsets.UTF_8));
		} catch (IOException | RuntimeException e) {
			Tallman.LOGGER.warn("Couldn't read {}, using written lines: {}", path, e.toString());
			return new ChatConfig("", DEFAULT_MODEL);
		}
	}

	static ChatConfig parse(String json) {
		JsonObject o = GSON.fromJson(json, JsonObject.class);
		String key = o != null && o.has("anthropic_api_key") && !o.get("anthropic_api_key").isJsonNull()
			? o.get("anthropic_api_key").getAsString().trim() : "";
		String model = o != null && o.has("model") && !o.get("model").isJsonNull() && !o.get("model").getAsString().isBlank()
			? o.get("model").getAsString().trim() : DEFAULT_MODEL;
		return new ChatConfig(key, model);
	}
}
