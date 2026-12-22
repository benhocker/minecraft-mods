package net.benhocker.merrydeep;

/** The arithmetic of the finale: how close the Audience is to losing patience, tick by tick. */
public final class Rules {
    /** A meter this full means they've had enough. */
    public static final int LIMIT = 60;
    /**
     * Ticks from one beat to the next, and how many of them a drum stays lit for: time to be two seconds late, turn
     * round and run over from the furthest socket. It dims for the last FADE of them, and hitting it is forgiven for GRACE after.
     */
    public static final int BEAT = 110, LIT = 100, FADE = 20, GRACE = 20;
    public static final float SHELL = 100, CLAP = 17, OFF_BEAT = 3, CLOSING = 0.07f;

    private Rules() {}

    /** LAUGH: standing still builds up, and a spotlight on you builds up much faster. */
    public static int still(int meter, double moved, boolean lit) {
        return Math.clamp(meter + (lit ? 3 : moved < 0.05 ? 1 : -2), 0, LIMIT);
    }

    /** QUIET: only sneaking and standing still are silent. */
    public static int noise(int meter, double moved, boolean sneaking, boolean sprinting) {
        return Math.clamp(meter + (moved < 0.02 || sneaking ? -1 : sprinting ? 5 : 3), 0, LIMIT);
    }

    /** CLAP: how far down the upper teeth are, 0 to 4, for how open the shell is. */
    public static int teeth(float shell) {
        return Math.clamp((int) Math.ceil((SHELL - shell) / 25), 0, 4);
    }

    /** The drum that lights on a beat. Never the same one twice running. */
    public static int drum(int last, int random) {
        return last < 0 ? Math.floorMod(random, 4) : (last + 1 + Math.floorMod(random, 3)) % 4;
    }

    /** Which way to turn for the lit drum, as half of them are behind you. */
    static String way(float turn) {
        float t = ((turn + 180) % 360 + 360) % 360 - 180;
        return Math.abs(t) < 40 ? "\u25b2  HIT IT!  \u25b2" : Math.abs(t) > 140 ? "\u25bc  BEHIND YOU!  \u25bc" : t < 0 ? "\u25c0 \u25c0  HIT IT!" : "HIT IT!  \u25b6 \u25b6";
    }
}
