package net.benhocker.hollowreef.dialogue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import net.benhocker.hollowreef.world.Story;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.util.RandomSource;

/** Scripted dialogue for the reef locals and fish. Lines change with story phase. */
public final class Dialogue {
    private Dialogue() {}

    public record Topic(String[] keys, String reply) {}

    /** idle[phase][line], phases: 0 early, 1 boss out, 2 boss out + you hold the spatula, 3 boss beaten. */
    public record Persona(String name, String[][] idle, Topic[] topics, String[] fallback) {}

    private static Topic t(String reply, String... keys) {
        return new Topic(keys, reply);
    }

    private static final String[] GREETING = {"hello", "hi", "hey", "howdy", "sup"};

    // ------------------------------------------------------------------ folk

    private static final Persona MARLOW = new Persona("Marlow",
            new String[][] {
                    {"Grill's hot and the patties are raw. You know the drill.",
                            "Smoke 'em till they sizzle. Burnt patties draw attention.",
                            "Order up whenever you've got something to serve."},
                    {"Don't just stand there. He's loose, and steel won't touch him.",
                            "There's an heirloom spatula buried at the Old Cave. Your compass knows the way. Go."},
                    {"That spatula... where did you find that? Go. End this.",
                            "He only fears what he used to wield."},
                    {"Kitchen's quiet at last. First burger's on the house.",
                            "I'd forgotten how peaceful the grill sounds."}},
            new Topic[] {
                    t("Cod and kelp make patties. Smoke them. Stack one with bread and dried kelp. That's the whole secret.",
                            "burger", "burgers", "patty", "patties", "recipe", "cook", "cooking", "food"),
                    t("He ran this kitchen long before me. He never stopped being hungry.",
                            "head", "boss", "hungry", "chef"),
                    t("Point your compass at the Old Cave. Look for a lantern on a pile of cobblestone.",
                            "spatula", "cave", "heirloom", "weapon", "where"),
                    t("Drifters? Keep your eyes on them and they can't move. Blink and they're upon you.",
                            "drifter", "drifters", "monster", "stalker")},
            new String[] {"Hm. Can't hear you over the smokers.", "Order something or move along."});

    private static final Persona TILLY = new Persona("Tilly",
            new String[][] {
                    {"That pineapple of yours is the brightest thing for miles.",
                            "Ever see a Drifter? They only move when you look away.",
                            "Try the diner. Marlow's grumpy but his patties are worth it."},
                    {"It's out! The big one in the white hat. Stay inside if you can.",
                            "Marlow knows where the old weapon is buried."},
                    {"You've got the spatula! Everyone's counting on you.",
                            "Go on, before he gets to the house."},
                    {"Quiet nights again. I almost miss the drama.",
                            "You did it. Come by any time."}},
            new Topic[] {
                    t("Keep it in your sights and it can't move. Turn your back and it'll be at your shoulder.",
                            "drifter", "drifters", "stalker", "monster", "scary"),
                    t("Warmest place in the reef. Tell no one I said that.",
                            "house", "pineapple", "home"),
                    t("Marlow's kitchen is just down the way. Your compass can take you. Burgers fuel everything around here.",
                            "diner", "marlow", "food", "burger", "burgers", "eat"),
                    t("Right-click your Reef Compass to change where it points. Crouch and right-click it to see every place at once. Lost one? A compass and a bit of kelp makes another.",
                            "compass", "map", "lost", "directions", "way", "north", "south", "east", "west"),
                    t("Ask Captain Brine. He's been to every corner of this reef.",
                            "cave", "spatula", "where", "heirloom")},
            new String[] {"Ha! Say that again slower.", "You're a strange one. I like that."});

    private static final Persona BRINE = new Persona("Captain Brine",
            new String[][] {
                    {"Forty years on this reef and I've never seen the water this still.",
                            "Something sleeps under the seabed, past the Old Cave. Best leave it be... for now.",
                            "A fed beast is a quiet beast. Mind what you cook."},
                    {"The Head Cook can't be cut by honest steel. Only the old spatula bites him.",
                            "Set your compass to the Old Cave. A lantern marks the cairn. Mind the Drifters below."},
                    {"Aye, you've got it. Strike true and keep moving.",
                            "Don't let him corner you against a wall."},
                    {"Calm seas. Never thought I'd see them again.",
                            "The reef owes you, friend."}},
            new Topic[] {
                    t("Buried near a lantern at the Old Cave. Your compass will lead you. Two Drifters guard it.",
                            "spatula", "heirloom", "weapon", "cave", "where", "west"),
                    t("He was the reef's first cook. The hunger twisted him into something else.",
                            "boss", "head", "cook", "chef", "him"),
                    t("Never turn your back on one. Watch it and it freezes.",
                            "drifter", "drifters", "monster")},
            new String[] {"Speak up, lad. The sea's loud in my ears.", "Aye? Say again."});

    private static final Persona MABEL = new Persona("Mabel",
            new String[][] {
                    {"Oh! I didn't see you. Is it... is it quiet out there?",
                            "I only come here for the pie. Don't tell Marlow I said 'pie'.",
                            "Do you hear that? Like something humming under the floor?"},
                    {"He's here, isn't he? I felt the floor shake.",
                            "Please hurry."},
                    {"You... you found it. Thank you.",
                            "Be careful. Please."},
                    {"I think I can finally finish my meal.",
                            "You're a hero. Please eat something."}},
            new Topic[] {
                    t("I can't eat when the hunger's near. But the smell is wonderful.",
                            "burger", "burgers", "food", "eat", "pie"),
                    t("Only a little. Stay close?",
                            "scared", "afraid", "nervous", "ok", "okay"),
                    t("Captain Brine would know. I only know it's cold down there.",
                            "cave", "spatula", "where")},
            new String[] {"Sorry, what? I'm a bit jumpy.", "Oh. Um. Yes."});

    // ------------------------------------------------------------------ fish

    private static final Persona FINNEGAN = new Persona("Finnegan",
            fishIdle(
                    new String[] {"Blub! Oh, you can understand me? Wonderful.",
                            "Have you tried kelp? I could talk about kelp for days.",
                            "Don't tap the glass. Everyone taps the glass."},
                    new String[] {"Something big is loose. I'm very glad I'm behind glass.",
                            "Blub. The spatula, friend. The spatula."},
                    new String[] {"You have it! Blub-blub, go go go!"},
                    new String[] {"Blub... peaceful. Just peaceful."}),
            new Topic[] {
                    t("Kelp is the finest thing in the sea. Crunchy. Complicated. Honest.",
                            "kelp", "food", "eat"),
                    t("It's roomy, really. Three laps and you've seen everything.",
                            "glass", "tank", "aquarium", "home")},
            new String[] {"Blub?", "I only know about kelp, I'm afraid."});

    private static final Persona GILL = new Persona("Gill",
            fishIdle(
                    new String[] {"Not now.", "If you tap the glass, I swear.",
                            "Whatever's under the reef, it's hungry."},
                    new String[] {"Told you. Told everyone. Nobody listens.",
                            "Cave. Check your compass. Take a lantern."},
                    new String[] {"Finally. Someone with sense."},
                    new String[] {"...fine. Good work."}),
            new Topic[] {
                    t("Drifters move when you aren't looking. Stare them down.",
                            "drifter", "drifters", "monster"),
                    t("Old Cave. It's on your compass. Look for a lantern. Now go away.",
                            "cave", "spatula", "heirloom", "where")},
            new String[] {"What.", "Go away."});

    private static final Persona MINNOW = new Persona("Minnow",
            fishIdle(
                    new String[] {"Are you a big fish? You look like a big fish.",
                            "Do you know how deep the reef goes?",
                            "What does 'outside' look like?"},
                    new String[] {"Is he scary? Are you scary? Is everyone scary?",
                            "Gill says follow the spinny needle. Is the needle a good place?"},
                    new String[] {"You have a shiny stick! Is it for hitting him?"},
                    new String[] {"Can I come out now? Is it all better?"}),
            new Topic[] {
                    t("Dunno! I'm just a minnow. Ask Gill, Gill knows things.",
                            "cave", "spatula", "where", "boss")},
            new String[] {"Wait, what?", "Can you say that again, but simpler?"});

    private static String[][] fishIdle(String[] early, String[] boss, String[] spatula, String[] done) {
        return new String[][] {early, boss, spatula, done};
    }

    public static Persona folk(int variant) {
        return switch (Math.floorMod(variant, 4)) {
            case 0 -> MARLOW;
            case 1 -> TILLY;
            case 2 -> BRINE;
            default -> MABEL;
        };
    }

    public static Persona fish(int variant) {
        return switch (Math.floorMod(variant, 3)) {
            case 0 -> FINNEGAN;
            case 1 -> GILL;
            default -> MINNOW;
        };
    }

    // ------------------------------------------------------------- behaviour

    public static String line(Persona persona, Player player, RandomSource random) {
        String[] lines = persona.idle()[Story.phase(player)];
        return lines[random.nextInt(lines.length)];
    }

    public static String reply(Persona persona, Player player, String message, RandomSource random) {
        String lower = message.toLowerCase();
        Set<String> tokens = new HashSet<>(Arrays.asList(lower.split("[^a-z']+")));

        for (String g : GREETING) {
            if (tokens.contains(g)) return line(persona, player, random);
        }
        for (Topic topic : persona.topics()) {
            for (String key : topic.keys()) {
                if (tokens.contains(key) || (key.length() > 3 && lower.contains(key))) return topic.reply();
            }
        }
        return persona.fallback()[random.nextInt(persona.fallback().length)];
    }

    public static Component format(Persona persona, String line) {
        return format(persona.name(), line);
    }

    public static Component format(String name, String line) {
        return Component.literal("[" + name + "] ").withStyle(ChatFormatting.AQUA)
                .append(Component.literal(line).withStyle(ChatFormatting.WHITE));
    }
}
