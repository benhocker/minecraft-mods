package net.benhocker.merrydeep;

/** The arithmetic of things that only move while you aren't looking. */
public final class Creep {
    /** Wider than any screen shows, so nothing is ever caught moving at the edge. */
    private static final double SEEN = 0.4;

    private Creep() {}

    /** Whether a spot dx, dz away is in view of someone facing yaw, counting from above. Walls aren't considered. */
    public static boolean inView(double dx, double dz, float yaw) {
        double distance = Math.hypot(dx, dz);
        if (distance < 0.5) return true;
        double a = Math.toRadians(yaw);
        return (dx * -Math.sin(a) + dz * Math.cos(a)) / distance > SEEN;
    }

    /**
     * How far to move this tick toward someone the given distance away: forward by at most speed,
     * never nearer than near, and backwards when already closer than keepOff.
     */
    public static double step(double distance, double speed, double near, double keepOff) {
        if (distance < keepOff) return -Math.min(speed, keepOff - distance);
        return Math.clamp(distance - Math.max(near, keepOff), 0, speed);
    }
}
