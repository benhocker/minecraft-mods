package net.benhocker.dontwakeit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;

/**
 * config/dontwakeit.json, read again each time a world is joined. On a dedicated server the server's
 * file sets how often scares come, and each player's own file sets the volume and flashing.
 *
 * @param scareLevel  how often the big scares come
 * @param scareVolume the loudest a scare may be, 0 to 1
 * @param flashing    whether the picture may snap to black and back; if not, it fades
 * @param spread      whether the evil may reach other villages, yours included
 */
public record Config(ScareClock.Level scareLevel, float scareVolume, boolean flashing, boolean spread) {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final Config DEFAULT = new Config(ScareClock.Level.HIGH, 1f, true, true);
    private static volatile Config current = DEFAULT;

    public static Config get() {
        return current;
    }

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("dontwakeit.json");
    }

    /** Reads the file, writing one with the defaults if there isn't one. A bad value falls back to its default. */
    public static void load() {
        try {
            if (Files.exists(path())) {
                current = parse(Files.readString(path()));
                return;
            }
            current = DEFAULT;
            JsonObject o = new JsonObject();
            o.addProperty("scare_level", "high");
            o.addProperty("scare_volume", 1.0);
            o.addProperty("flashing", true);
            o.addProperty("spread", true);
            Files.createDirectories(path().getParent());
            Files.writeString(path(), GSON.toJson(o) + "\n");
        } catch (IOException e) {
            LOGGER.warn("Couldn't read or write {}: {}", path(), e.toString());
        }
    }

    static Config parse(String json) {
        JsonObject o;
        try {
            o = GSON.fromJson(json, JsonObject.class);
        } catch (RuntimeException e) {
            o = null;
        }
        if (o == null) {
            LOGGER.warn("dontwakeit.json isn't valid JSON; using the defaults");
            return DEFAULT;
        }
        ScareClock.Level level = DEFAULT.scareLevel;
        float volume = DEFAULT.scareVolume;
        boolean flashing = DEFAULT.flashing, spread = DEFAULT.spread;
        try {
            if (o.has("scare_level")) level = ScareClock.Level.valueOf(o.get("scare_level").getAsString().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            LOGGER.warn("dontwakeit.json: scare_level should be low, normal or high");
        }
        try {
            if (o.has("scare_volume")) volume = Math.clamp(o.get("scare_volume").getAsFloat(), 0f, 1f);
        } catch (RuntimeException e) {
            LOGGER.warn("dontwakeit.json: scare_volume should be a number from 0 to 1");
        }
        try {
            if (o.has("flashing")) flashing = o.get("flashing").getAsBoolean();
        } catch (RuntimeException e) {
            LOGGER.warn("dontwakeit.json: flashing should be true or false");
        }
        try {
            if (o.has("spread")) spread = o.get("spread").getAsBoolean();
        } catch (RuntimeException e) {
            LOGGER.warn("dontwakeit.json: spread should be true or false");
        }
        return new Config(level, volume, flashing, spread);
    }
}
