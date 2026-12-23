package net.benhocker.dontwakeit;

/**
 * How far one of them trusts the player, 0 to 100, and what they do as it goes. They never go for anybody without having said
 * so twice, and each step takes something new done to them. Knows nothing about the game, so it can be tested without it.
 */
final class Trust {
    static final int START = 60, WORDS = 40, STEEL = 25, FIGHT = 12;
    /** Things only said never bring it below this, which is short of a fight. */
    static final int TALK = 26;
    /** Ticks between one warning and whatever's next: long enough to read it. */
    private static final int READ = 80;

    enum Next { NOTHING, WORDS, STEEL, FIGHT }

    private Trust() {}

    /** After something's been done to them: what now, with this much left, this many warnings given and this long since the last. */
    static Next next(int trust, int warned, long since) {
        if (warned > 0 && since < READ) return Next.NOTHING;
        return switch (warned) {
            case 0 -> trust < WORDS ? Next.WORDS : Next.NOTHING;
            case 1 -> trust < STEEL ? Next.STEEL : Next.NOTHING;
            default -> trust < FIGHT ? Next.FIGHT : Next.NOTHING;
        };
    }

    /** How many warnings still stand once they trust you this much again. */
    static int forgive(int trust, int warned) {
        return trust >= WORDS + 8 ? 0 : trust >= STEEL + 8 ? Math.min(warned, 1) : warned;
    }

    static int add(int trust, int by) {
        return Math.clamp(trust + by, 0, 100);
    }

    /** Something said, kind or not. */
    static int said(int trust, int by) {
        return by < 0 && trust <= TALK ? trust : Math.max(add(trust, by), by < 0 ? TALK : 0);
    }
}
