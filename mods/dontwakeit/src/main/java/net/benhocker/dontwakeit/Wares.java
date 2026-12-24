package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Which of the game's things somebody means by "a wood pick and 2 stacks of torches". Only names, so it can be tested without the game. */
final class Wares {
    /**
     * One thing asked for.
     *
     * @param options what it could be, likeliest first; each is everything that makes it up, which for a suit of armor is four things
     * @param amount  how many, or 0 if it doesn't say
     */
    record Ware(List<List<String>> options, int amount) {}

    /** In the order they'd reach for them if you didn't say which. Precious things are never in it. */
    static final List<String> PLAIN = List.of("iron", "stone", "copper", "wooden", "leather", "golden", "oak", "white", "spruce", "birch");
    static final List<String> GEMS = List.of("diamond", "netherite", "emerald");
    private static final List<String> ARMOR = List.of("helmet", "chestplate", "leggings", "boots");
    private static final Set<String> GEAR = Set.of("pickaxe", "axe", "sword", "shovel", "hoe", "spear", "helmet", "chestplate", "leggings", "boot", "armor", "legging");

    /** What people call things, as they'd be after plurals are gone. */
    private static final Map<String, String> CALLED = Map.ofEntries(Map.entry("pick", "pickaxe"), Map.entry("pickax", "pickaxe"), Map.entry("workbench", "crafting table"), Map.entry("bench", "crafting table"), Map.entry("table", "crafting table"),
            Map.entry("oven", "furnace"), Map.entry("smelter", "furnace"), Map.entry("hat", "helmet"), Map.entry("helm", "helmet"), Map.entry("cap", "helmet"), Map.entry("pant", "legging"), Map.entry("leg", "legging"), Map.entry("trouser", "legging"),
            Map.entry("shoe", "boot"), Map.entry("chestpiece", "chestplate"), Map.entry("chestplat", "chestplate"), Map.entry("breastplate", "chestplate"), Map.entry("armour", "armor"), Map.entry("cobble", "cobblestone"), Map.entry("spade", "shovel"), Map.entry("pole", "rod"),
            Map.entry("lighter", "flint and steel"), Map.entry("loaf", "bread"), Map.entry("pail", "bucket"), Map.entry("loave", "bread"), Map.entry("tnt", "tnt"), Map.entry("steak", "cooked beef"), Map.entry("minecart", "minecart"), Map.entry("knife", "sword"));
    private static final Set<String> FILLER = Set.of("a", "an", "the", "me", "us", "some", "any", "new", "another", "more", "of", "good", "nice", "proper", "decent", "full", "set", "suit", "one", "spare", "extra", "bit", "bunch", "few", "couple", "my", "please", "yourself", "own", "your", "better", "really", "stack", "single", "each");
    private static final Map<String, Integer> NUMBERS = Map.ofEntries(Map.entry("two", 2), Map.entry("three", 3), Map.entry("four", 4), Map.entry("five", 5), Map.entry("six", 6), Map.entry("seven", 7), Map.entry("eight", 8), Map.entry("nine", 9), Map.entry("ten", 10), Map.entry("dozen", 12), Map.entry("couple", 2));
    /** Where what's wanted stops and the reason for it starts. */
    private static final Pattern REST = Pattern.compile("\\b(so|for|to|because|cause|with|out of|from|if|when|before|using|now|quick|quickly|fast|asap|right|again|then|until|while|in case|i|we|you|will|would|can|that|this|who|over|here|there|instead|too|also|or)\\b.*");

    private Wares() {}

    /** Everything asked for, or nothing if any of it isn't a thing. */
    static List<Ware> find(String said, Collection<String> ids) {
        List<Ware> all = new ArrayList<>();
        String line = said.replaceAll("^(smelt )?((that|this|those|these|them|all|the|of) )*", "").replaceAll("\\bcrafting ?table", "workbench").replaceAll("\\bflint and steel\\b", "lighter").replaceAll("\\bchest plate", "chestplate").replaceAll("\\bpick axe", "pickaxe").replaceAll("\\bcrafting bench", "workbench").replaceAll("\\bwork bench", "workbench");
        for (String part : REST.matcher(line).replaceAll("").split("\\b(and|plus)\\b")) {
            if (part.isBlank()) continue;
            Ware ware = one(part.trim(), ids);
            if (ware == null) return List.of();
            all.add(ware);
        }
        return all;
    }

    private static Ware one(String part, Collection<String> ids) {
        int amount = 0;
        List<String> words = new ArrayList<>();
        Matcher number = Pattern.compile("\\b(\\d{1,4})\\b").matcher(part);
        if (number.find()) amount = Integer.parseInt(number.group(1));
        for (String word : part.split(" +")) {
            if (amount == 0 && NUMBERS.containsKey(word)) amount = NUMBERS.get(word);
            if (FILLER.contains(word) || NUMBERS.containsKey(word) || word.matches("\\d+") || word.equals("stacks")) continue;
            words.addAll(List.of(CALLED.getOrDefault(single(word), single(word)).split(" ")));
        }
        if (part.matches(".*\\bstacks?\\b.*")) amount = Math.max(1, amount) * 64;
        amount = Math.min(amount, 256);
        // "table" says it already.
        List<String> asked = new ArrayList<>(new java.util.LinkedHashSet<>(words));
        if (asked.isEmpty()) return null;
        Set<String> known = new HashSet<>(Set.of("armor", "wood", "gold"));
        for (String id : ids) known.addAll(tokens(id));
        asked.replaceAll(word -> known.contains(word) || Hearing.ORDINARY.contains(word) ? word : near(word, known));
        if (asked.contains("crafting") && asked.size() > 2) asked.remove("crafting");
        boolean gear = asked.stream().anyMatch(GEAR::contains);
        asked.replaceAll(word -> gear && word.equals("wood") ? "wooden" : word.equals("gold") && (gear || asked.contains("apple") || asked.contains("carrot")) ? "golden" : word);
        if (asked.equals(List.of("iron")) || asked.equals(List.of("gold")) || asked.equals(List.of("copper"))) asked.add("ingot");
        if (asked.equals(List.of("wood"))) asked.set(0, "plank");
        if (asked.remove("armor")) return armor(asked, ids, amount);
        List<List<String>> options = new ArrayList<>();
        for (String id : match(asked, ids)) options.add(List.of(id));
        return options.isEmpty() ? null : new Ware(options, amount);
    }

    /** All four of the same. */
    private static Ware armor(List<String> of, Collection<String> ids, int amount) {
        List<List<String>> sets = new ArrayList<>();
        for (String helmet : match(join(of, "helmet"), ids)) {
            String kind = helmet.substring(0, helmet.length() - "helmet".length());
            List<String> set = ARMOR.stream().map(piece -> kind + piece).toList();
            if (ids.containsAll(set)) sets.add(set);
        }
        return sets.isEmpty() ? null : new Ware(sets, amount);
    }

    private static List<String> join(List<String> words, String last) {
        List<String> all = new ArrayList<>(words);
        all.add(last);
        return all;
    }

    /** Whatever has all those words in its name and the fewest others. */
    private static List<String> match(List<String> words, Collection<String> ids) {
        TreeMap<Integer, List<String>> by = new TreeMap<>();
        for (String id : ids) {
            List<String> tokens = tokens(id);
            if (tokens.containsAll(words)) by.computeIfAbsent(tokens.size() - words.size(), n -> new ArrayList<>()).add(id);
        }
        if (by.isEmpty()) return List.of();
        List<String> best = by.firstEntry().getValue();
        // Nobody who only said "a pickaxe" meant their diamonds to go on it.
        if (words.stream().noneMatch(GEMS::contains) && best.stream().anyMatch(id -> !GEMS.contains(id.split("_")[0]))) best.removeIf(id -> GEMS.contains(id.split("_")[0]));
        // What's usually meant by a door or a pair of stairs is a wooden one.
        boolean gear = words.stream().anyMatch(GEAR::contains);
        best.sort(java.util.Comparator.<String>comparingInt(id -> {
            int at = PLAIN.indexOf(id.split("_")[0]);
            return at < 0 ? 50 : gear || at > 5 ? at : at + 60;
        }).thenComparing(id -> id));
        return best;
    }

    private static List<String> tokens(String id) {
        return Arrays.stream(id.split("_")).map(Wares::single).toList();
    }

    static String single(String word) {
        if (word.endsWith("ches") || word.endsWith("shes")) return word.substring(0, word.length() - 2);
        return word.length() > 3 && word.endsWith("s") && !word.endsWith("ss") ? word.substring(0, word.length() - 1) : word;
    }

    /** The word it's a slip of, if there's only one it could be. */
    private static String near(String word, Set<String> known) {
        if (word.length() < 4) return word;
        String best = word;
        int least = word.length() >= 7 ? 3 : 2;
        boolean tie = false;
        for (String one : known) {
            if (one.length() < 3 || one.charAt(0) != word.charAt(0)) continue;
            int far = Hearing.apart(word, one);
            if (far > least || far == least && best.equals(word)) continue;
            tie = far == least;
            least = far;
            best = one;
        }
        return tie ? word : best;
    }
}
