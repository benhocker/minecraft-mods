package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.benhocker.dontwakeit.Answers.Ask;

/**
 * What the player means by a line of chat, if it's anything a helper could do something about. Words are put right first (small
 * typos, short forms), and then the first rule that fits wins, the careful ones before the general ones. When in doubt it's
 * NOTHING: better to be asked twice than to do the wrong thing. Knows nothing about the game, so it can be tested without it.
 */
public final class Hearing {
    enum Says { FOLLOW, WAIT, COME, MINE, FIGHT, RETREAT, HOME, GIVE, TAKE, SHOW, EAT, HUNGRY, WHERE_HE_IS, ASK, ACCUSE, YES, NO, THANKS, SORRY, HELLO, STOP, INSULT, CRAFT, MAKES, NOTHING }

    /** What to mine. ORE is anything worth having. */
    public enum Want { ORE, COAL, IRON, COPPER, GOLD, REDSTONE, LAPIS, DIAMOND, EMERALD, STONE, WOOD }

    /**
     * @param who    which helper it's to, or -1 if it doesn't say
     * @param all    said to all of them by name
     * @param ask    for ASK, which question
     * @param want   for MINE, what
     * @param amount for MINE, how many, or 0
     * @param gear   for GIVE, their weapons and armor as well
     * @param thing  for CRAFT, what to make, in the words it was asked for in; see {@link Wares}
     */
    record Heard(int who, boolean all, Says says, Ask ask, Want want, int amount, boolean gear, String thing) {}

    private static final Map<String, Integer> NAMES = Map.ofEntries(Map.entry("dan", 0), Map.entry("biscuit", 0), Map.entry("biscuitdan", 0), Map.entry("danny", 0), Map.entry("wren", 1), Map.entry("wrenlet", 1),
            Map.entry("fog", 2), Map.entry("oldman", 2), Map.entry("oldmanfog", 2), Map.entry("foggy", 2));

    private static final Map<String, String> SHORT = Map.ofEntries(Map.entry("u", "you"), Map.entry("ya", "you"), Map.entry("r", "are"), Map.entry("ur", "your"), Map.entry("youre", "you are"), Map.entry("pls", "please"), Map.entry("plz", "please"),
            Map.entry("im", "i am"), Map.entry("ive", "i have"), Map.entry("ill", "i will"), Map.entry("dont", "do not"), Map.entry("whats", "what is"), Map.entry("wheres", "where is"), Map.entry("hes", "he is"), Map.entry("theyre", "they are"),
            Map.entry("isnt", "is not"), Map.entry("arent", "are not"), Map.entry("aint", "are not"), Map.entry("cant", "can not"), Map.entry("lets", "let us"), Map.entry("gimme", "give me"), Map.entry("lemme", "let me"), Map.entry("gonna", "going to"),
            Map.entry("wanna", "want to"), Map.entry("ty", "thanks"), Map.entry("thx", "thanks"), Map.entry("tysm", "thanks"), Map.entry("thank", "thanks"), Map.entry("tnx", "thanks"), Map.entry("srry", "sorry"), Map.entry("sry", "sorry"), Map.entry("soz", "sorry"),
            Map.entry("ppl", "people"), Map.entry("abt", "about"), Map.entry("wat", "what"), Map.entry("wut", "what"), Map.entry("whos", "who is"), Map.entry("hows", "how is"), Map.entry("n", "and"), Map.entry("k", "ok"), Map.entry("okay", "ok"),
            Map.entry("yep", "yes"), Map.entry("yeah", "yes"), Map.entry("yea", "yes"), Map.entry("yup", "yes"), Map.entry("nope", "no"), Map.entry("nah", "no"), Map.entry("hiya", "hi"), Map.entry("heya", "hey"), Map.entry("heyy", "hey"), Map.entry("yall", "you all"),
            Map.entry("gte", "get"), Map.entry("giv", "give"), Map.entry("irn", "iron"), Map.entry("teh", "the"), Map.entry("hellp", "help"), Map.entry("halp", "help"), Map.entry("cmon", "come on"), Map.entry("c'mon", "come on"), Map.entry("btw", ""), Map.entry("lol", ""), Map.entry("bro", ""), Map.entry("dude", ""), Map.entry("man", ""), Map.entry("just", ""), Map.entry("please", ""));

    /** Words worth putting a typo right for. Nothing that's a letter away from an ordinary word that means something else. */
    private static final Set<String> KNOWN = Set.of("run", "follow", "wait", "stay", "come", "here", "mine", "fight", "attack", "defend", "protect", "retreat", "home", "give", "stuff", "everything",
            "inventory", "hungry", "eat", "food", "where", "miner", "thanks", "sorry", "hello", "stop", "help", "stone", "cobblestone", "wood", "iron", "copper",
            "gold", "diamond", "diamonds", "redstone", "lapis", "emerald", "emeralds", "coal", "carrying", "holding", "what", "which", "exit", "waking", "awake",
            "asleep", "taken", "steal", "stolen", "arrive", "join", "fake", "imposter", "impostor", "wrenlet", "everyone", "everybody", "guys", "with", "leave",
            "careful", "behind", "chop", "trees", "dig", "collect", "gather", "want", "wants", "close", "please", "monster", "monsters", "zombie", "ores",
            "backpack", "sword", "craft");
    /** Ordinary words that must stay as they are, however like one of those they look. */
    static final Set<String> ORDINARY = Set.of("there", "were", "her", "hers", "hero", "mind", "mines", "line", "nine", "fine", "mint", "store", "stove", "some", "same", "home", "good", "god",
            "goal", "coat", "goat", "boat", "cold", "gods", "wall", "want", "went", "wants", "wand", "waits", "wit", "say", "stays", "star", "stand", "start",
            "step", "shop", "top", "stops", "stopped", "help", "held", "hell", "helps", "helped", "kelp", "live", "gives", "gave", "given", "five", "dive",
            "eats", "ate", "east", "ear", "hat", "that", "wheat", "chat", "when", "then", "them", "they", "these", "those", "whale", "white", "while", "witch",
            "width", "wish", "word", "world", "would", "could", "food", "foot", "mood", "moon", "wool", "woods", "night", "light", "right", "sight", "might",
            "tight", "fights", "make", "take", "taken", "taking", "making", "talking", "walking", "working", "looking", "leaves", "lava", "love", "digs", "dug",
            "big", "did", "die", "dim", "cop", "crop", "shot", "cheap", "sheep", "chops", "sleep", "steel", "still", "stair", "stairs", "tree", "three", "treat",
            "case", "cave", "caves", "came", "comes", "coming", "core", "more", "care", "ore", "one", "ones", "once", "are", "our", "over", "have", "having",
            "real", "really", "ready", "fall", "false", "face", "lake", "wake", "wakes", "bake", "cake", "like", "hike", "side", "alone", "along", "clone",
            "chose", "closed", "closer", "house", "mouse", "hold", "told", "sold", "old", "lied", "lies", "point", "joke", "jokes", "minor", "miner", "mining",
            "fighting", "attacked", "attacking", "followed", "following", "hungry", "angry", "hurry", "sorry", "worry", "story", "sworn", "without", "guy", "gun",
            "guns", "buys", "this", "thing", "things", "think", "thanks", "tanks", "banks", "bag", "back", "pack", "black", "block", "blocks", "crafts", "crafty", "raft");

    private static final Pattern NUMBER = Pattern.compile("\\b(\\d{1,3})\\b");

    private record Rule(Pattern pattern, Says says, Ask ask) {}

    private static final List<Rule> RULES = new ArrayList<>();

    private static void rule(Says says, String... patterns) {
        for (String pattern : patterns) RULES.add(new Rule(Pattern.compile(pattern), says, null));
    }

    private static void ask(Ask ask, String... patterns) {
        for (String pattern : patterns) RULES.add(new Rule(Pattern.compile(pattern), Says.ASK, ask));
    }

    private static final String ORES = "(ores?|coal|iron|copper|gold|redstone|lapis|diamonds?|emeralds?|cobblestone|cobble|stone|rocks?|wood|logs?|trees?)";

    private static final String MAKES = "(?:craft|make|build|smelt|forge|construct|whip up|put together)";
    /** Things nobody finds lying about, so wanting one means wanting it made. */
    private static final String MADE = "(?:pickaxes?|pick axe|pick|axes?|swords?|shovels?|hoes?|helmets?|chestplates?|leggings|boots|armou?r|shields?|bows?|arrows?|torch|torches|planks|sticks?|chests?|crafting table|workbench|furnaces?|ladders?|doors?|beds?|boats?|buckets?)";

    static {
        rule(Says.NOTHING, "^why\\b(?!.* (he|it|him) )", "\\byou (hit|killed|left|broke|lied)\\b");
        // What they aren't to do.
        rule(Says.WAIT, "\\b(do not|stop) (follow|come|coming|move|moving)", "\\bstop following");
        rule(Says.STOP, "\\b(do not|stop|quit|no more) (mine|mining|dig|digging|chop|chopping|fight|fighting|attack|attacking|hit|hitting|shoot|that|it|collect)", "\\bleave (it|him|them|that|her) alone", "^(ok )?(stop|enough|cancel|never mind|nevermind|forget it|quit it|cut it out)( it| that| now)?$", "^stop\\b(?!.*(him|he))");
        rule(Says.NOTHING, "\\bdo not (eat|give|go|leave|wait|stay)\\b", "\\bnot (hungry)\\b");
        // Making things, before anything that shares the names of what they're made of.
        rule(Says.YES, "^((yes|ok|sure) )*(go )(and )?(get|grab|find|fetch|do) (it|some|that|those|this|the stuff)( then)?$", "^((yes|ok|sure) )*(go ahead|go for it|do that|that is (fine|ok)|use (it|them)|go on|go then)( then)?$");
        rule(Says.NOTHING, "^(how|where|when) (do|did|can|to|does)\\b.* " + MAKES + "\\b", "\\bdo not " + MAKES + "\\b", "\\bmake (it|him|them|that|this) (stop|go|leave|work|die)\\b", "\\bmake (sure|sense|fun|friends|noise|a (run|mess|noise))\\b");
        rule(Says.MAKES, "\\bwhat (can|could|do) you " + MAKES + "\\b", "^(can )?you " + MAKES + " (things|stuff|anything|something)$", "^(can you |you )" + MAKES + "$");
        rule(Says.CRAFT, "(?:^|\\b(?:me|us|you|to|and|go|should|can|could|please) )" + MAKES + " (?<thing>.+)", "\\b(?:i|we) (?:need|want|could use) (?<thing>(?:a |an |some |another |new |more |\\d+ |\\w+ )*" + MADE + "\\b.*)", "\\b(?:get|bring|find) (?:me|us) (?<thing>(?:a |an |some |another |new |\\d+ |\\w+ )*" + MADE + "\\b.*)");
        // Who they are.
        rule(Says.ACCUSE, "\\byou are not (NAME|real|human|one of us|who you)", "\\b(you are|NAME is) (a |an |the )?(fake|imposter|impostor|liar|not real|miner|not NAME)\\b", "\\bNAME is not (NAME|real)", "\\bi know what you are", "\\bwho are you really", "\\bwhat are you really", "\\byou are (the|a) miner", "\\bi do not (think|believe) you are");
        // Questions, before the orders that share their words.
        rule(Says.HUNGRY, "\\b(are )?you (hungry|starving|need food|need to eat)", "^hungry$", "\\bhow hungry", "\\bneed (some |any )?food$", "\\bwant (some |any )?food");
        ask(Ask.WANTS, "\\bwhat (does|do|did) (he|it|the miner|that thing) want", "\\bwhat he wants", "\\bwhy is he (after|chasing|following)", "\\bhow (do|can) (i|we) (stop|distract|get rid of|beat|kill|escape|lose) (him|it|the miner)", "\\bwhat (stops|distracts) (him|it)", "\\bwhat should i drop", "\\bwhat is he after");
        ask(Ask.CLOSE, "\\b(how )?(close|near|far)( \\w+)* (waking|wake|awake)", "\\bis it (awake|asleep|waking|sleeping|up|still asleep)", "\\bhow awake", "\\bis (the )?(sleeper|thing|monster|it)( \\w+)* (awake|asleep|waking|sleeping)", "\\bwill it wake", "\\bhow long (until|till|before) it wakes", "\\bhow deep(ly)? is it (asleep|sleeping)");
        ask(Ask.TAKEN, "\\bwhat (has|did|does|have) (he|it|the miner|they)( \\w+)* (take|taken|took|steal|stolen|stole|got|get|have|of mine|from me)", "\\bwhat (of mine )?(is|was) (missing|taken|stolen)", "\\bwhat (is|are) (he|it) (keeping|holding)", "\\b(where is|where are) my (stuff|things|items|gear|sword|pick|pickaxe|tools?)", "\\bdid he (take|steal)", "\\bwhat did i lose");
        ask(Ask.MET, "\\bwhen (did|have) (you|we)( \\w+)* (get here|come|arrive|join|meet|met|got here|show up|start)", "\\bhow long (have you been|you been|are you)", "\\bwhat day did you", "\\bsince when");
        ask(Ask.DAY, "\\bwhat (is the )?day\\b", "\\bwhich day\\b", "\\bhow many days", "\\bwhat (is the )?(date|time)", "\\bday is it");
        ask(Ask.BAG, "\\bwhat (do|have) you( \\w+)? (have|got|carrying|holding|get)", "\\bwhat you (got|have|carrying|holding|find|found)", "\\bwhat are you (carrying|holding)", "\\bwhat is in (your|the) (bag|inventory|backpack|pockets?)", "\\b(do|have|did) you( \\w+)? (have|got|get|find|found) (any|some|a|the)\\b", "\\bgot any", "\\bwhat did you (find|get|mine)", "\\banything (good|useful)");
        ask(Ask.WAY, "\\b(which|what) (way|direction)", "\\bwhere is (the )?(exit|way out|lift|elevator|home|my house|house|base|bed|surface|shaft)", "\\bhow (do|can|did) (i|we)( \\w+)? (get|go) (out|home|back|up)", "\\b(way|get us|get me) out\\b", "\\bwhere (do|should) (i|we) go", "\\b(i am|we are|are we) lost", "\\bhow far is (home|the lift|the exit|it home)", "\\bwhere are we\\b", "\\bshow me the way", "\\blead (me|us) (out|home)");
        rule(Says.WHERE_HE_IS, "\\bwhere (is|did) (he|it|the miner|that thing|him|the monster|the ghost)", "\\bdid (he|the miner|it) (leave|go|vanish|come)", "\\bis (he|it) (leaving|going)", "\\bwhere the miner", "(\\b(can|do|did) |^)you (see|hear) (him|the miner|it|that|anything|something)", "\\bis (he|the miner|it) (here|near|close|coming|gone|around|behind|nearby|still)", "\\bhow (close|far) is (he|the miner)", "\\bis he$", "^see (him|anything)");
        rule(Says.COME, "\\b(get|come|run) (back|over) here\\b");
        // What to do.
        rule(Says.SHOW, "\\b(show|open|see|look (in|at|inside)|check)( me)? (your |the )?(bag|inventory|backpack|stuff|items|things)", "\\btrade\\b", "\\bopen (up|bag|inventory)");
        rule(Says.GIVE, "\\b(give|hand|drop|throw|pass|gives)( \\w+)? (me |us |over |it |them |all |your |the |everything|stuff|that|what)", "\\bcan i have (your|the|some|that|everything|it|all|what)", "\\bi (need|want) (your|the) (stuff|things|items|loot)", "\\b(empty|dump) (your|the) (bag|inventory|stuff)", "\\bhand it over", "\\bgive (it|them)$");
        rule(Says.TAKE, "\\b(take|have|hold|use|wear|equip|keep) (this|these|that sword|it)\\b", "\\bthis is for you", "\\bfor you$", "^here you (go|are)", "\\b(eat|try) this", "\\bhere is (some|a|your)", "\\bput this on");
        rule(Says.RETREAT, "\\b(run|run away|retreat|flee|fall back|get away|back off|back up|get back|hide|escape|get out of (here|there)|save yourself|move back)\\b(?! out of)");
        rule(Says.HOME, "\\b(go|head|walk|run|get|come|went) (back )?(to )?(home|the house|my house|the base|base|my base|back home|back to base|to bed)", "\\breturn (home|to base|to the base|to the house)", "\\bback to (base|the house|the base)", "\\bwait (at|for me at) (home|the house|base|the base)", "^home$");
        rule(Says.MINE, "\\b(mine|dig|chop|cut|collect|gather|get|grab|find|fetch|bring|farm|need|want|look for|go for|harvest|break)\\b( \\w+){0,4} " + ORES + "\\b", "\\b(help me |go |start |come |let us |you |can you |keep )(mine|mining|dig|digging|chop|chopping)\\b(?! (is|are|was))", "^(mine|dig|chop|mining|digging)( with me| for me| here| this| that| some| something| together| now| down| more| again)*$", "\\bmine (with|for) (me|us)", "\\b(go|do|start) (some )?(mining|digging)", "^(some |more )?" + ORES + "$", "\\bhelp me (mine|dig|chop)");
        rule(Says.FIGHT, "\\b(fight|attack|kill|defend|protect|shoot|hit|get|stab)( \\w+)? (him|it|them|me|us|that|those|the|zombies?|skeletons?|spiders?|monsters?|mobs?|with me|back|creepers?)", "^(fight|attack|charge|kill|defend|protect)( now| back)?$", "\\bhelp me (fight|kill|out here)", "\\b(guard|cover|watch) (me|my back|us)", "\\bget (em|him|them)\\b", "\\bbehind you\\b", "\\bbattle\\b", "\\b(back me up|need backup|backup)\\b");
        rule(Says.EAT, "\\b(eat|have|get) (some |your |something|a )?(food|something|eat|snack|lunch|dinner|bread|meal)\\b", "^(go )?(eat|have a snack|get food)( something| now| up)?$", "\\byou should eat", "\\bgo hunt", "\\bfind (some )?food");
        rule(Says.WAIT, "\\b(wait|stay|hold on|hold up|stand|remain|do not move|stay put|freeze|camp)( \\w+)? ?(here|there|put|still|back|where|for me|right here|outside|inside|by)", "^(wait|stay|hold|hold on|hold up|wait up|freeze|halt|stand still|do not move)( a \\w+| up)?$", "\\bstay (here|there|with|put)", "\\bdo not move", "\\b(i will|be) (be )?right back", "^brb$");
        rule(Says.COME, "\\b(come|get|over|move|run) (over |back |on |up |down |right )?(over )?here\\b", "^come( on| back| over| to me| now| quick)*$", "\\bcome (to|back to|find|see) me", "\\bget over here", "^(help|help me|i need help|need help|please help|help help|sos|save me)( now| please| quick)?$", "\\b(i need|need) (you|your help|help)\\b", "\\bwhere are you( all| guys)?$", "\\bover here\\b", "\\bregroup\\b", "\\bcome back\\b", "\\bhelp me$", "\\bhelp (he|it|they) ", "\\b(he|it) is (chasing|got|after) me", "^(quick )?to me$", "\\bcome quick");
        rule(Says.FOLLOW, "\\bfollow\\b", "\\b(come|walk|stick|go|tag|stay)( along)? (with|close to|near|by) (me|us)", "\\bcome along", "\\blet us (go|move|roll|leave)", "\\bstay close", "\\bon me\\b", "\\bwith me$", "^(come on|this way|keep up|move|go go go|move out)$", "\\bkeep up\\b", "\\bstick together");
        // How it's said.
        rule(Says.INSULT, "\\b(idiot|stupid|dumb|useless|trash|noob|loser|shut up|i hate you|you suck|worst|moron|annoying|ugly)\\b");
        rule(Says.SORRY, "\\b(sorry|my bad|my fault|apologi[sz]e|forgive me|did not mean( to)?|by accident|it was an accident|oops)\\b");
        rule(Says.THANKS, "\\b(thanks|cheers|appreciate|good job|nice job|nice work|good work|well done|nice one|you are the best|gj|legend|you saved me|great job|awesome)\\b");
        rule(Says.HELLO, "^(hi|hello|hey|yo|sup|howdy|greetings|good (morning|evening|night)|what is up|how are you|how is it going|you ok|are you ok|you there|anyone there|hi there|hello there)\\b( (all|everyone|guys|again|today|doing|there|friend|friends|buddy))*$", "\\bhow are you\\b", "\\bare you (ok|there|alive)\\b", "^welcome( back)?$");
        rule(Says.YES, "^(yes|yes i do|yes i am|sure|(yes |ok )?i am sure|definitely|i know|do it|yes really|ok|100|for sure|yes you are not|absolutely|i mean it)$");
        rule(Says.NO, "^(no|not really|no i do not|kidding|joking|(no )?i am (kidding|joking)|only (kidding|joking)|no sorry|never mind|forget it|i take it back)$");
    }

    /** Statements about somebody or something. They aren't orders unless one of these says so. */
    private static final Pattern TELLING = Pattern.compile("^(i (am|was|have|will|think|thought|saw|heard|got|found|like|love|died|lost|can|might|should|made|built|do not|used|could|did|would|hope|guess|killed|hit|went|remember)|my|he|she|the|there|that|this|we (are|were|have|got|should|need|could|will|found)|it|they|if|when i|wish|maybe|yesterday|tomorrow|so|then|because|and then)\\b");
    private static final Set<Says> ORDERS = Set.of(Says.FOLLOW, Says.WAIT, Says.COME, Says.MINE, Says.FIGHT, Says.RETREAT, Says.HOME, Says.GIVE, Says.TAKE, Says.SHOW, Says.EAT, Says.STOP, Says.HUNGRY, Says.CRAFT);
    private static final Pattern MEANT = Pattern.compile("\\b(i am lost|we are lost|i will be right back|this is for you|the way out|this way|he is (chasing|after)|it is (chasing|after)|we should (go|run|leave|mine|dig|fight|craft|make|build)|we (need|want) (to (craft|make|build)|(a |an |some |more |new |\\d+ |\\w+ )*" + MADE + ")\\b|we need (to |some |more |\\w+ )*(go|run|mine|dig|" + ORES.substring(1) + ")\\b");

    private Hearing() {}

    static Heard hear(String said) {
        String line = said.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("biscuit[_ ]dan", "biscuitdan").replaceAll("old ?man ?fog", "oldmanfog").replace("'", "").replaceAll("[^a-z0-9 ]", " ").replaceAll("(.)\\1{2,}", "$1$1").replaceAll("\\bcome hear\\b", "come here").trim();
        List<String> words = new ArrayList<>();
        for (String word : line.split(" +")) {
            String full = SHORT.getOrDefault(word, word);
            for (String part : full.split(" ")) if (!part.isEmpty()) words.add(right(part));
        }
        if (words.isEmpty()) return new Heard(-1, false, Says.NOTHING, null, null, 0, false, null);

        // Who it's to: a name at either end. In the middle it's only talk about them, except in an accusation.
        int who = -1, named = -1;
        for (int i = 0; i < words.size(); i++) {
            Integer name = name(words.get(i));
            if (name == null) continue;
            named = name;
            if (who < 0 && (i <= 1 || i == words.size() - 1)) who = name;
            words.set(i, "NAME");
        }
        boolean all = words.removeIf(w -> w.equals("everyone") || w.equals("everybody") || w.equals("guys")) | String.join(" ", words).matches("(.* )?(you all|all of you|both of you)( .*)?");
        String full = String.join(" ", words);
        String bare = full.replaceAll("^((hey|hi|yo|ok|so|well|um|oh|oi|and|now) )*NAME( |$)", "").replaceAll(" NAME$", "").replaceAll("^(ok|well|um|oh|oi|hey|yo|now|so) (?=.+)", "").replaceAll("^(can|could|will|would) you (please )?", "you ").trim();
        if (bare.isEmpty()) return new Heard(who, all, Says.HELLO, null, null, 0, false, null);

        boolean telling = TELLING.matcher(bare).find() && !MEANT.matcher(bare).find();
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern.matcher(rule.says == Says.ACCUSE ? full : bare);
            if (!matcher.find()) continue;
            Says says = rule.says;
            if (telling && ORDERS.contains(says)) continue;
            if (says == Says.NOTHING) break;
            // A long story with an order's words somewhere in it probably isn't one.
            if (ORDERS.contains(says) && words.size() > 14) continue;
            if (says == Says.ACCUSE) who = named >= 0 ? named : who;
            return new Heard(who, all, says, rule.ask, says == Says.MINE ? want(bare) : null, says == Says.MINE ? amount(bare) : 0, says == Says.GIVE && bare.matches(".*\\b(everything|all|sword|armor|weapons?|gear)\\b.*"), says == Says.CRAFT ? (bare.contains("smelt") ? "smelt " : "") + matcher.group("thing") : null);
        }
        return new Heard(who, all, Says.NOTHING, null, null, 0, false, null);
    }

    private static Want want(String line) {
        Map<String, Want> words = new LinkedHashMap<>();
        for (Want want : List.of(Want.COAL, Want.IRON, Want.COPPER, Want.GOLD, Want.REDSTONE, Want.LAPIS, Want.DIAMOND, Want.EMERALD)) words.put(want.name().toLowerCase(Locale.ROOT), want);
        words.put("ston", Want.STONE);
        words.put("cobble", Want.STONE);
        words.put("rock", Want.STONE);
        for (String word : List.of("wood", "log", "tree", "chop")) words.put(word, Want.WOOD);
        // "redstone" has "stone" in it, so whole words, near enough.
        for (String word : line.split(" ")) for (var entry : words.entrySet()) if (word.startsWith(entry.getKey())) return entry.getValue();
        return Want.ORE;
    }

    private static int amount(String line) {
        Matcher number = NUMBER.matcher(line);
        if (number.find()) return Math.clamp(Integer.parseInt(number.group(1)), 1, 128);
        return line.contains("stack") ? 64 : 0;
    }

    private static Integer name(String word) {
        Integer name = NAMES.get(word);
        if (name != null || word.length() < 6) return name;
        for (var entry : NAMES.entrySet()) if (entry.getKey().length() >= 6 && apart(word, entry.getKey()) <= 2) return entry.getValue();
        return null;
    }

    /** A word with a small slip in it put right, if there's one word it must be. */
    private static String right(String word) {
        // "runnn" is "run" with feeling.
        if (word.length() > 3 && word.charAt(word.length() - 1) == word.charAt(word.length() - 2) && KNOWN.contains(word.substring(0, word.length() - 1))) return word.substring(0, word.length() - 1);
        if (word.length() < 4 || KNOWN.contains(word) || ORDINARY.contains(word) || NAMES.containsKey(word)) return word;
        String best = null;
        int least = word.length() >= 8 ? 3 : 2;
        boolean tie = false;
        for (String known : KNOWN) {
            if (letters(word).equals(letters(known))) return known;
            int far = apart(word, known);
            if (far < least) {
                least = far;
                best = known;
                tie = false;
            } else if (far == least && best != null) tie = true;
        }
        // The first letter is hardly ever the one that's wrong.
        return best == null || tie || best.charAt(0) != word.charAt(0) ? word : best;
    }

    private static String letters(String word) {
        char[] letters = word.toCharArray();
        Arrays.sort(letters);
        return new String(letters);
    }

    /** Letters missing, added, changed or swapped with the next. */
    static int apart(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 2) return 9;
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) Arrays.setAll(d[i], j -> j);
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int i = 1; i <= a.length(); i++) for (int j = 1; j <= b.length(); j++) {
            int swap = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
            d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + swap);
            if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
        }
        return d[a.length()][b.length()];
    }
}
