package net.benhocker.dontwakeit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.benhocker.dontwakeit.Hearing.Says;
import net.benhocker.dontwakeit.Making.Goal;
import net.benhocker.dontwakeit.Making.Plan;
import net.benhocker.dontwakeit.Making.Step;
import net.benhocker.dontwakeit.Making.Way;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Against every recipe the game has, read straight out of its own files. */
class MakingTest {
    private static final Map<String, JsonObject> TAGS = new HashMap<>();
    private static final List<Way<String>> WAYS = new ArrayList<>();
    private static Making<String> making;
    private static Set<String> ids;

    @BeforeAll
    static void read() throws IOException {
        URI jar = URI.create(MakingTest.class.getResource("/data/minecraft/recipe/iron_pickaxe.json").toString().split("!")[0]);
        try (FileSystem files = FileSystems.newFileSystem(jar, Map.of())) {
            each(files.getPath("data/minecraft/tags/item"), TAGS::put);
            Map<String, JsonObject> recipes = new java.util.TreeMap<>(Making.plainFirst());
            each(files.getPath("data/minecraft/recipe"), recipes::put);
            recipes.forEach((name, json) -> {
                String type = json.get("type").getAsString();
                List<Set<String>> needs = new ArrayList<>();
                boolean table = false;
                if (type.endsWith("crafting_shaped")) {
                    int width = 0;
                    JsonArray rows = json.getAsJsonArray("pattern");
                    for (JsonElement row : rows) {
                        width = Math.max(width, row.getAsString().length());
                        for (char c : row.getAsString().toCharArray()) if (c != ' ') needs.add(items(json.getAsJsonObject("key").get("" + c)));
                    }
                    table = width > 2 || rows.size() > 2;
                } else if (type.endsWith("crafting_shapeless")) {
                    json.getAsJsonArray("ingredients").forEach(i -> needs.add(items(i)));
                    table = needs.size() > 4;
                } else if (type.endsWith(":smelting")) needs.add(items(json.get("ingredient")));
                else return;
                JsonObject result = json.getAsJsonObject("result");
                WAYS.add(new Way<>(plain(result.get("id").getAsString()), result.has("count") ? result.get("count").getAsInt() : 1, needs, table, type.endsWith(":smelting") ? 200 : 0, name));
            });
        }
        making = new Making<>(WAYS);
        ids = new TreeSet<>(WAYS.stream().map(Way::makes).toList());
        assertTrue(WAYS.size() > 1200, WAYS.size() + " recipes");
    }

    private interface Take {
        void take(String name, JsonObject json);
    }

    private static void each(Path folder, Take take) throws IOException {
        try (Stream<Path> all = Files.walk(folder)) {
            for (Path file : all.filter(f -> f.toString().endsWith(".json")).toList()) take.take(folder.relativize(file).toString().replace(".json", ""), JsonParser.parseString(Files.readString(file)).getAsJsonObject());
        }
    }

    private static String plain(String id) {
        return id.replace("minecraft:", "");
    }

    private static Set<String> items(JsonElement from) {
        Set<String> all = new LinkedHashSet<>();
        if (from.isJsonArray()) from.getAsJsonArray().forEach(one -> all.addAll(items(one)));
        else if (from.getAsString().startsWith("#")) all.addAll(items(TAGS.get(plain(from.getAsString().substring(1))).get("values")));
        else all.add(plain(from.getAsString()));
        return all;
    }

    /** Does what the plan says with real counts, and fails if it ever uses something that isn't there. */
    private static Map<String, Integer> follow(Map<String, Integer> stock, Plan<String> plan) {
        Map<String, Integer> bag = new HashMap<>(stock);
        for (Step<String> step : plan.steps()) {
            assertEquals(step.way().needs().size(), step.uses().size());
            for (int i = 0; i < step.uses().size(); i++) {
                assertTrue(step.way().needs().get(i).contains(step.uses().get(i)), step.uses().get(i) + " won't do");
                int left = bag.merge(step.uses().get(i), -1, Integer::sum);
                assertTrue(left >= 0, "used a " + step.uses().get(i) + " there wasn't");
            }
            bag.merge(step.way().makes(), step.way().count(), Integer::sum);
        }
        bag.values().removeIf(n -> n == 0);
        return bag;
    }

    private static List<Goal<String>> want(Object... what) {
        List<Goal<String>> all = new ArrayList<>();
        for (int i = 0; i < what.length; i += 2) all.add(new Goal<>((String) what[i], (Integer) what[i + 1]));
        return all;
    }

    @Test
    void makesWhatsInBetween() {
        Map<String, Integer> bag = Map.of("raw_iron", 5, "birch_log", 2, "diamond", 1);
        Plan<String> plan = making.plan(bag, want("iron_pickaxe", 1));
        assertEquals(Map.of("raw_iron", 2, "birch_log", 1, "diamond", 1, "birch_planks", 2, "stick", 2, "iron_pickaxe", 1), follow(bag, plan));
        assertEquals(3, plan.steps().stream().filter(s -> s.way().cook() > 0).count());
        assertEquals(0, plan.steps().getLast().goal());

        assertEquals(Map.of("torch", 16), follow(Map.of("coal", 4, "stick", 4), making.plan(Map.of("coal", 4, "stick", 4), want("torch", 16))));
        // Two kinds of planks will do for a chest, but one short won't.
        assertEquals(Map.of("chest", 1), follow(Map.of("oak_planks", 5, "birch_planks", 3), making.plan(Map.of("oak_planks", 5, "birch_planks", 3), want("chest", 1))));
        assertNull(making.plan(Map.of("oak_planks", 7), want("chest", 1)));
        assertNull(making.plan(Map.of(), want("stick", 1)));
        // The table that was asked for isn't firewood for the chest.
        assertEquals(Map.of("crafting_table", 1, "chest", 1), follow(Map.of("oak_log", 3), making.plan(Map.of("oak_log", 3), want("crafting_table", 1, "chest", 1))));
        assertNull(making.plan(Map.of("oak_log", 2), want("crafting_table", 1, "chest", 1)));
    }

    @Test
    void saysWhatsMissing() {
        Map<Set<String>, Integer> missing = making.missing(Map.of(), want("iron_pickaxe", 1));
        assertEquals(Map.of(Set.of("iron_ingot"), 3, Set.of("stick"), 2), missing);
        assertEquals(Map.of(Set.of("iron_ingot"), 2), making.missing(Map.of("raw_iron", 1, "oak_log", 1), want("iron_pickaxe", 1)));
        assertEquals(Map.of(), making.missing(Map.of("raw_iron", 3, "oak_log", 1), want("iron_pickaxe", 1)));
    }

    /** Given exactly what it says is missing, everything can be made, and nothing comes from nowhere. */
    @Test
    void everythingTheGameCanMake() {
        long before = System.nanoTime();
        int made = 0;
        for (String item : ids) {
            Map<String, Integer> bag = new HashMap<>();
            making.missing(Map.of(), want(item, 1)).forEach((need, count) -> bag.merge(need.iterator().next(), count, Integer::sum));
            Plan<String> plan = making.plan(bag, want(item, 1));
            assertNotNull(plan, item + " out of " + bag);
            assertTrue(follow(bag, plan).getOrDefault(item, 0) >= 1, item);
            made++;
        }
        System.out.println("[dontwakeit-test] made each of " + made + " things in " + (System.nanoTime() - before) / 1000000 + " ms");
        // A bag full of odds and ends, and something hopeless: it mustn't take long to say no.
        Map<String, Integer> odds = new HashMap<>();
        for (String item : List.of("oak_log", "cobblestone", "raw_iron", "coal", "string", "white_wool", "red_dye", "gold_ingot", "redstone", "leather", "bamboo", "stone", "sand", "copper_ingot", "wheat", "paper", "feather", "flint", "slime_ball", "clay_ball", "quartz")) odds.put(item, 1);
        before = System.nanoTime();
        making.plan(odds, want("beacon", 1));
        making.plan(odds, want("piston", 64));
        making.plan(odds, want("bookshelf", 3));
        long took = (System.nanoTime() - before) / 1000000;
        System.out.println("[dontwakeit-test] three hopeless ones took " + took + " ms");
        assertTrue(took < 1000, took + " ms");
    }

    /** what it should make (a + for a suit, a , for two things) and how many of each | what's typed. Written before any of them were tried. */
    private static final String PHRASES = """
            iron_pickaxe 0 | dan craft me an iron pickaxe
            iron_pickaxe 0 | make me an iron pick
            iron_pickaxe 0 | can you make me an iron pickaxe
            iron_pickaxe 0 | craft iron pickaxe
            iron_pickaxe 0 | carft me an iron pickaxe pls
            iron_pickaxe 0 | craft me an iron pickax
            iron_pickaxe 0 | i need an iron pickaxe
            iron_pickaxe 0 | build me an iron pickaxe dan
            torch 16 | make 16 torches
            torch 0 | make some torches
            torch 0 | can you craft torches
            torch 64 | wren make a stack of torches
            torch 128 | make me 2 stacks of torches
            torch 0 | we need more torches
            torch 0 | craft tourches
            chest 0 | can you make a chest
            chest 0 | make a chest
            chest 2 | make two chests
            chest 0 | could u make me a chest please
            chest 0 | craft a cheast
            crafting_table 0 | make a crafting table
            crafting_table 0 | build a workbench
            crafting_table 0 | make a craftingtable
            crafting_table 0 | make me a table
            furnace 0 | make a furnace
            furnace 0 | craft me a furnace dan
            furnace 0 | make a furnice
            stone_sword 0 | make a stone sword
            wooden_sword 0 | craft a wood sword
            wooden_shovel 0 | make a wooden shovel
            golden_apple 0 | make me a golden apple
            golden_helmet 0 | make a gold helmet
            diamond_sword 0 | make me a diamond sword
            diamond_sword 0 | craft a dimond sword
            diamond_pickaxe 0 | use the diamonds to make a diamond pickaxe
            iron_axe 0 | fog make me an iron axe
            iron_helmet+iron_chestplate+iron_leggings+iron_boots 0 | make me iron armor
            iron_helmet+iron_chestplate+iron_leggings+iron_boots 0 | craft a full set of iron armour
            leather_helmet+leather_chestplate+leather_leggings+leather_boots 0 | make leather armor
            diamond_helmet+diamond_chestplate+diamond_leggings+diamond_boots 0 | dan make me diamond armor
            iron_chestplate 0 | make an iron chest plate
            iron_leggings 0 | craft me iron pants
            iron_boots 0 | make iron boots for me
            shield 0 | make me a shield
            shield 0 | craft a sheild
            bow 0 | make a bow
            arrow 20 | make 20 arrows
            bow 0,arrow 0 | make me a bow and arrows
            bow 0,arrow 10 | make a bow and 10 arrows
            oak_planks 0 | make planks
            oak_planks 0 | make oak planks
            birch_planks 8 | make 8 birch planks
            stick 0 | make some sticks
            stick 4 | craft 4 sticks
            stick 0 | turn those planks into sticks no wait make sticks
            ladder 0 | make ladders
            ladder 6 | make me 6 ladders
            oak_door 0 | make a door
            iron_door 0 | make an iron door
            white_bed 0 | make a bed
            red_bed 0 | craft a red bed
            oak_boat 0 | make a boat
            oak_boat 0 | build me a boat wren
            spruce_boat 0 | make a spruce boat
            bucket 0 | make a bucket
            bucket 3 | can you craft 3 buckets for me
            bread 0 | make bread
            bread 5 | make me 5 bread
            bread 0 | make some bread im hungry
            iron_pickaxe 0,iron_sword 0 | make an iron pickaxe and an iron sword
            chest 0,furnace 0 | craft a chest and a furnace
            flint_and_steel 0 | make a flint and steel
            fishing_rod 0 | make me a fishing rod
            shears 0 | craft shears
            compass 0 | make a compass
            clock 0 | can you make a clock
            iron_ingot 0 | smelt the iron
            gold_ingot 0 | smelt some gold
            glass 0 | make some glass
            cake 0 | make me a cake
            bookshelf 0 | make a bookshelf
            lantern 0 | craft a lantern
            iron_pickaxe 0 | make me an iron pickaxe so i can mine diamonds
            iron_pickaxe 0 | make a pickaxe
            iron_sword 0 | dan i need a sword
            iron_sword 0 | get me a sword
            iron_block 0 | make an iron block
            rail 0 | make some rails
            minecart 0 | make a minecart
            tnt 0 | craft tnt
            oak_fence 10 | make 10 fences
            oak_stairs 0 | make oak stairs
            """;

    /** Lines that mustn't start anybody making anything, and what they are. */
    private static final String OTHERS = """
            NOTHING | i made a chest
            NOTHING | how do i make a chest
            NOTHING | dont make a chest
            NOTHING | make sure he doesnt see you
            NOTHING | im going to make a house
            NOTHING | that makes no sense
            NOTHING | he made me drop my pickaxe
            NOTHING | minecraft crafting is fun
            NOTHING | make it stop
            MAKES | what can you make
            MAKES | what can you craft
            YES | yes
            YES | yes please
            YES | sure go get it
            YES | go get it
            YES | ok do it
            YES | go ahead
            MINE | get me some iron
            MINE | get some wood
            GIVE | give me the pickaxe
            ASK | where is my pickaxe
            ASK | do you have a pickaxe
            TAKE | here take this sword
            FIGHT | attack that zombie
            FIGHT | get him
            COME | come here
            """;

    /** How they did on lines written after the rules were settled. */
    private static final String MORE = """
            iron_sword 0 | yo dan can u craft an iron sword
            iron_sword 0 | wren please make me an irn sword
            stone_pickaxe 0 | make yourself a stone pickaxe
            stone_axe 2 | craft 2 stone axes
            torch 32 | fog could you make 32 torches for the mine
            torch 0 | lets make some torches
            torch 0 | i need torches
            chest 0 | we need a chest
            chest 4 | craft me four chests
            chest 0 | make another chest
            crafting_table 0 | put together a crafting table
            crafting_table 0 | can you make a crafing table
            furnace 0 | we need a furnace dan
            furnace 0 | make me a new furnace quick
            bow 0 | i want a bow
            arrow 64 | craft a stack of arrows
            arrow 0 | make more arrows
            shield 0 | craft me a shield please dan
            ladder 0 | make a lader
            oak_trapdoor 0 | make a trapdoor
            oak_sign 0 | make a sign
            white_bed 0 | can you make me a bed so we can sleep
            blue_bed 0 | make a blue bed
            oak_boat 0 | we should build a boat
            bucket 0 | craft bucket
            iron_ingot 0 | can you smelt that iron for me
            iron_helmet 0 | make me an iron hat
            iron_helmet 0,iron_boots 0 | craft an iron helmet and iron boots
            iron_helmet+iron_chestplate+iron_leggings+iron_boots 0 | build me a suit of iron armor
            golden_sword 0 | make a golden sword
            diamond_axe 0 | craft me a diamond axe wren
            paper 0 | make paper
            book 0 | make a book
            hopper 0 | craft a hopper
            campfire 0 | make a campfire
            stone 0 | smelt some stone
            glass_pane 16 | make 16 glass panes
            cobblestone_wall 0 | make a cobblestone wall
            stick 0,torch 0 | make sticks and torches
            bread 3 | bake no wait make 3 bread
            """;

    @Test
    void understandsWhatToMake() {
        score("the first lot", PHRASES, 10);
        score("the second lot", MORE, 10);
        List<String> wrong = new ArrayList<>();
        for (String line : OTHERS.lines().toList()) {
            String[] parts = line.split(" \\| ");
            Says got = Hearing.hear(parts[1]).says();
            if (!got.name().equals(parts[0])) wrong.add(parts[1] + ": " + got + ", not " + parts[0]);
        }
        System.out.println("[dontwakeit-test] lines that aren't orders to make something: " + (OTHERS.lines().count() - wrong.size()) + " of " + OTHERS.lines().count() + "\n  " + String.join("\n  ", wrong));
        assertTrue(wrong.size() <= 1, wrong.toString());
    }

    private static void score(String name, String phrases, int per) {
        List<String> wrong = new ArrayList<>();
        int all = 0;
        for (String line : phrases.lines().toList()) {
            String[] parts = line.split(" \\| ");
            Hearing.Heard heard = Hearing.hear(parts[1]);
            String got = heard.says() == Says.CRAFT ? String.join(",", Wares.find(heard.thing(), ids).stream().map(w -> String.join("+", w.options().getFirst()) + " " + w.amount()).toList()) + (Wares.find(heard.thing(), ids).isEmpty() ? "?" + heard.thing() : "") : heard.says().name();
            all++;
            if (!got.equals(parts[0])) wrong.add(parts[1] + ": " + got + ", not " + parts[0]);
        }
        System.out.println("[dontwakeit-test] making things, " + name + ": understood " + (all - wrong.size()) + " of " + all + "\n  " + String.join("\n  ", wrong));
        assertTrue(wrong.size() * per <= all, wrong.size() + " of " + all + " wrong: " + wrong);
    }

    @Test
    void neverMoreThanWasMeant() {
        assertEquals(List.of(), Wares.find("house", ids));
        assertEquals(List.of(), Wares.find("chest and a spaceship", ids));
        assertEquals(256, Wares.find("9999 sticks", ids).getFirst().amount());
        assertTrue(new HashSet<>(Wares.find("pickaxe", ids).getFirst().options()).contains(List.of("stone_pickaxe")));
    }
}
