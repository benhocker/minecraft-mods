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
 * @param pace        how fast everything comes
 * @param turning     whether helpers who've had enough of you may fight you
 * @param monsters    whether the ones that can be killed come at all
 */
public record Config(ScareClock.Level scareLevel, float scareVolume, boolean flashing, boolean spread, Pace pace, boolean turning, boolean monsters) {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final Config DEFAULT = new Config(ScareClock.Level.HIGH, 1f, true, true,
            Pace.valueOf(System.getProperty("dontwakeit.pace", "ACTION")), true, !Boolean.getBoolean("dontwakeit.empty"));       // most of the tests need the slow one, and to be left alone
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
            write();
        } catch (IOException e) {
            LOGGER.warn("Couldn't read or write {}: {}", path(), e.toString());
        }
    }

    private static void write() throws IOException {
        JsonObject o = new JsonObject();
        o.addProperty("pace", current.pace.name().toLowerCase(Locale.ROOT));
        o.addProperty("scare_level", current.scareLevel.name().toLowerCase(Locale.ROOT));
        o.addProperty("scare_volume", current.scareVolume);
        o.addProperty("flashing", current.flashing);
        o.addProperty("spread", current.spread);
        o.addProperty("helpersCanTurnOnYou", current.turning);
        o.addProperty("monsters", current.monsters);
        Files.createDirectories(path().getParent());
        Files.writeString(path(), GSON.toJson(o) + "\n");
    }

    /** From now on, and saved if it can be. */
    static void setPace(Pace pace, boolean save) {
        current = new Config(current.scareLevel, current.scareVolume, current.flashing, current.spread, pace, current.turning, current.monsters);
        if (save) try {
            write();
        } catch (IOException e) {
            LOGGER.warn("Couldn't write {}: {}", path(), e.toString());
        }
    }

    /** For the tests. */
    static void setTurning(boolean turning) {
        current = new Config(current.scareLevel, current.scareVolume, current.flashing, current.spread, current.pace, turning, current.monsters);
    }

    /** For the tests. */
    static void setMonsters(boolean monsters) {
        current = new Config(current.scareLevel, current.scareVolume, current.flashing, current.spread, current.pace, current.turning, monsters);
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
        boolean flashing = DEFAULT.flashing, spread = DEFAULT.spread, turning = DEFAULT.turning, monsters = DEFAULT.monsters;
        Pace pace = DEFAULT.pace;
        try {
            if (o.has("pace")) pace = Pace.valueOf(o.get("pace").getAsString().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            LOGGER.warn("dontwakeit.json: pace should be action or slow");
        }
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
        try {
            if (o.has("helpersCanTurnOnYou")) turning = o.get("helpersCanTurnOnYou").getAsBoolean();
        } catch (RuntimeException e) {
            LOGGER.warn("dontwakeit.json: helpersCanTurnOnYou should be true or false");
        }
        try {
            if (o.has("monsters")) monsters = o.get("monsters").getAsBoolean();
        } catch (RuntimeException e) {
            LOGGER.warn("dontwakeit.json: monsters should be true or false");
        }
        return new Config(level, volume, flashing, spread, pace, turning, monsters);
    }
}
