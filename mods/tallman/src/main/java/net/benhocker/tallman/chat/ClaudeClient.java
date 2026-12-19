package net.benhocker.tallman.chat;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** A small client for the Claude Messages API, just enough for Tallman to talk. */
public final class ClaudeClient {
	private static final URI ENDPOINT = URI.create("https://api.anthropic.com/v1/messages");
	private static final Gson GSON = new Gson();
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

	private ClaudeClient() {
	}

	/** One turn of the conversation: role is "user" or "assistant". */
	public record Turn(String role, String text) {
	}

	static String requestBody(String model, String system, List<Turn> turns) {
		JsonObject body = new JsonObject();
		body.addProperty("model", model);
		body.addProperty("max_tokens", 120);
		body.addProperty("system", system);
		JsonArray messages = new JsonArray();
		for (Turn turn : turns) {
			JsonObject m = new JsonObject();
			m.addProperty("role", turn.role());
			m.addProperty("content", turn.text());
			messages.add(m);
		}
		body.add("messages", messages);
		return GSON.toJson(body);
	}

	/** The text of a Messages API response, or null if it has none. */
	static String replyText(String responseJson) {
		JsonObject o = GSON.fromJson(responseJson, JsonObject.class);
		if (o == null || !o.has("content")) {
			return null;
		}
		StringBuilder text = new StringBuilder();
		for (JsonElement block : o.getAsJsonArray("content")) {
			JsonObject b = block.getAsJsonObject();
			if (b.has("type") && "text".equals(b.get("type").getAsString())) {
				text.append(b.get("text").getAsString());
			}
		}
		String result = text.toString().trim();
		return result.isEmpty() ? null : result;
	}

	/** Asks Claude off the game thread. Completes exceptionally if anything goes wrong. */
	public static CompletableFuture<String> ask(String apiKey, String model, String system, List<Turn> turns) {
		HttpRequest request = HttpRequest.newBuilder(ENDPOINT)
			.timeout(Duration.ofSeconds(10))
			.header("x-api-key", apiKey)
			.header("anthropic-version", "2023-06-01")
			.header("content-type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(requestBody(model, system, turns)))
			.build();
		return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(response -> {
			if (response.statusCode() != 200) {
				throw new IllegalStateException("Claude API returned " + response.statusCode() + ": " + response.body());
			}
			String text = replyText(response.body());
			if (text == null) {
				throw new IllegalStateException("Claude API returned no text");
			}
			return text;
		});
	}
}
