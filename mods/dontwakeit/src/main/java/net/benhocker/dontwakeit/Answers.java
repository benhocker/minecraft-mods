package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;

/**
 * What a helper says when you ask them something. A real one gives you the facts. The fake says it in just the same words, with
 * one of the facts a little wrong. Nothing here needs the game, so it can be tested without it.
 */
final class Answers {
    enum Ask {
        WAY("Which way is out?"), BAG("What are you carrying?"), DAY("What day is it?"), WANTS("What does he want?"),
        CLOSE("How close is it to waking?"), TAKEN("What has he got of mine?"), MET("When did you get here?");

        final String words;

        Ask(String words) {
            this.words = words;
        }
    }

    /**
     * @param way  blocks east and south to the way out, or null where nobody could know
     * @param bag  what they're carrying, as they'd say it: a count and a name
     * @param wants 0 for what he really wants
     */
    record Facts(boolean inMine, double[] way, List<Pile> bag, long day, int wants, int close, List<String> taken, long met) {}

    record Pile(int count, String name) {}

    private static final String[] POINTS = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};
    private static final int HERE = 10;
    private static final String[] WANTS = {"his stuff back. letters, his lunch tin, that old lamp. drop one and he'll stop for it",
            "gold i think. drop some gold and he'll stop for it", "just stand still, he only comes if you move", "bread. he's starving. drop him some bread"};
    private static final String[] CLOSE = {"fast asleep. we're good", "it's sort of stirring. not bad yet", "it's restless. i'd be careful", "it's nearly up. can't you hear it??", "it's basically awake. we should not be here"};

    private Answers() {}

    static String say(Ask ask, Facts f) {
        return switch (ask) {
            case WAY -> f.way == null ? "no clue. never been here" : far(f.way) < HERE ? "we're right by it" : (f.inMine ? "the lift's " : "home's ") + point(f.way) + " of here, about " + Math.round(far(f.way) / 10) * 10 + " blocks";
            case BAG -> f.bag.isEmpty() ? "nothing. got anything for me?" : list(f.bag);
            case DAY -> "day " + f.day + ". i've been counting";
            case WANTS -> WANTS[f.wants];
            case CLOSE -> CLOSE[f.close];
            case TAKEN -> f.taken.isEmpty() ? "nothing right now i think" : "your " + String.join(", your ", f.taken).toLowerCase(Locale.ROOT) + ". it'll be in his locker at the bottom";
            case MET -> "day " + f.met + ". feels like longer";
        };
    }

    /** The same facts with the one that matters for this question wrong. Only a place nobody could know leaves nothing to get wrong. */
    static Facts twist(Ask ask, Facts f, RandomGenerator random) {
        return switch (ask) {
            case WAY -> {
                if (f.way == null) yield f;
                double x = f.way[0], z = f.way[1];
                if (far(f.way) < HERE) yield with(f, new double[] {random.nextBoolean() ? 40 : -40, random.nextInt(-20, 21)}, f.bag, f.taken);
                yield with(f, switch (random.nextInt(3)) {
                    case 0 -> new double[] {-x, -z};
                    case 1 -> new double[] {-z, x};
                    default -> new double[] {z, -x};
                }, f.bag, f.taken);
            }
            case BAG -> {
                List<Pile> bag = new ArrayList<>(f.bag);
                if (bag.isEmpty()) bag.add(new Pile(3, "coal"));
                else bag.set(0, new Pile(bag.getFirst().count + 2 + random.nextInt(4), bag.getFirst().name));
                yield with(f, f.way, bag, f.taken);
            }
            case DAY -> new Facts(f.inMine, f.way, f.bag, wrong(f.day, random), f.wants, f.close, f.taken, f.met);
            case WANTS -> new Facts(f.inMine, f.way, f.bag, f.day, 1 + random.nextInt(WANTS.length - 1), f.close, f.taken, f.met);
            case CLOSE -> new Facts(f.inMine, f.way, f.bag, f.day, f.wants, (f.close + 1 + random.nextInt(CLOSE.length - 1)) % CLOSE.length, f.taken, f.met);
            case TAKEN -> with(f, f.way, f.bag, f.taken.isEmpty() ? List.of("sword") : List.of());
            case MET -> new Facts(f.inMine, f.way, f.bag, f.day, f.wants, f.close, f.taken, wrong(f.met, random));
        };
    }

    private static Facts with(Facts f, double[] way, List<Pile> bag, List<String> taken) {
        return new Facts(f.inMine, way, bag, f.day, f.wants, f.close, taken, f.met);
    }

    private static long wrong(long day, RandomGenerator random) {
        int off = 1 + random.nextInt(3);
        return day > off && random.nextBoolean() ? day - off : day + off;
    }

    private static double far(double[] way) {
        return Math.hypot(way[0], way[1]);
    }

    /** East is +x and south is +z, the way the game has it. */
    static String point(double[] way) {
        return POINTS[Math.floorMod(Math.round((float) Math.toDegrees(Math.atan2(-way[0], way[1])) / 45), 8)];
    }

    private static String list(List<Pile> bag) {
        StringBuilder all = new StringBuilder();
        for (Pile pile : bag.subList(0, Math.min(4, bag.size()))) all.append(all.isEmpty() ? "" : ", ").append(pile.count).append(' ').append(pile.name.toLowerCase(Locale.ROOT));
        return all + (bag.size() > 4 ? " and some other bits" : "");
    }
}
