package net.benhocker.dontwakeit;

/**
 * How fast everything comes. SLOW is days of small signs before anything happens. ACTION is something every few minutes from
 * the start. Times are in ticks. A wait saved at one pace is cut short at a quicker one, so switching works in any world.
 */
public enum Pace {
    SLOW(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, 240, 2 * Haunt.DAY, 0, 1, 1),
    ACTION(2400, 9600, 1500, 4400, 3600, 16000, 8000, 100, 14000, 6000, 0.25, 0.5);

    /** The longest wait for the next thing left lying about, before it's awake and after. */
    final int bait, baitAwake;
    /** The longest wait for the first sign, and for any other. */
    final int firstSign, sign;
    /** The longest wait for the first helper, for any other, and for a fake to have something to show you. */
    final int firstHelper, helper, lead;
    /** The level goes up by one this often. */
    final int creep;
    /** From being caught to when he may come for you above ground, or a nightmare may, and how long he leaves you be in the mine. */
    final long gap, rest;
    /** How much of the quiet that's been paid for you get, and how much of the usual wait there is between scares. */
    final double quiet, scares;

    Pace(int bait, int baitAwake, int firstSign, int sign, int firstHelper, int helper, int lead, int creep, long gap, long rest, double quiet, double scares) {
        this.bait = bait;
        this.baitAwake = baitAwake;
        this.firstSign = firstSign;
        this.sign = sign;
        this.firstHelper = firstHelper;
        this.helper = helper;
        this.lead = lead;
        this.creep = creep;
        this.gap = gap;
        this.rest = rest;
        this.quiet = quiet;
        this.scares = scares;
    }

    static Pace get() {
        return Config.get().pace();
    }

    static boolean action() {
        return get() == ACTION;
    }
}
