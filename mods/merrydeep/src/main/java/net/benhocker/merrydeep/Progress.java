package net.benhocker.merrydeep;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * How far the errands have got. Fuses are simply how many are done, so the order doesn't matter.
 *
 * @param active the one being done now
 * @param steps  steps done in each errand that's been started
 */
public record Progress(Optional<Mission> active, Map<Mission, Integer> steps, List<Mission> done) {
    public static final Progress NONE = new Progress(Optional.empty(), Map.of(), List.of());

    /** Also reads worlds saved when Nan's round was the only errand (met_nan, delivered, fuse). */
    public static final MapCodec<Progress> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Mission.CODEC.optionalFieldOf("active").forGetter(Progress::active),
            Codec.unboundedMap(Mission.CODEC, Codec.INT).optionalFieldOf("steps", Map.of()).forGetter(Progress::steps),
            Mission.CODEC.listOf().optionalFieldOf("done", List.of()).forGetter(Progress::done),
            Codec.BOOL.optionalFieldOf("met_nan", false).forGetter(p -> false),
            Codec.INT.optionalFieldOf("delivered", 0).forGetter(p -> 0),
            Codec.BOOL.optionalFieldOf("fuse", false).forGetter(p -> false)).apply(i, Progress::read));

    private static Progress read(Optional<Mission> active, Map<Mission, Integer> steps, List<Mission> done, boolean metNan, int delivered, boolean fuse) {
        Progress p = new Progress(active, steps, done);
        if (fuse) return p.finish(Mission.JUST_DESSERTS);
        return metNan ? p.start(Mission.JUST_DESSERTS).withStep(Mission.JUST_DESSERTS, delivered) : p;
    }

    public int step(Mission m) {
        return steps.getOrDefault(m, 0);
    }

    public boolean isDone(Mission m) {
        return done.contains(m);
    }

    public boolean isActive(Mission m) {
        return active.orElse(null) == m;
    }

    public int fuses() {
        return done.size();
    }

    /** Makes it the errand being done. One that was put aside goes on from where it was. */
    public Progress start(Mission m) {
        return new Progress(Optional.of(m), with(m, step(m)), without(m));
    }

    public Progress withStep(Mission m, int step) {
        return new Progress(active, with(m, step), done);
    }

    public Progress finish(Mission m) {
        List<Mission> all = new ArrayList<>(without(m));
        all.add(m);
        return new Progress(isActive(m) ? Optional.empty() : active, with(m, m.size), List.copyOf(all));
    }

    public Progress reset(Mission m) {
        Map<Mission, Integer> left = new EnumMap<>(Mission.class);
        left.putAll(steps);
        left.remove(m);
        return new Progress(isActive(m) ? Optional.empty() : active, Map.copyOf(left), without(m));
    }

    /** Exactly this many done: keeps the ones that are, adds the next ones in order, or undoes the latest. */
    public Progress withFuses(int count) {
        Progress p = this;
        while (p.fuses() > count) p = p.reset(p.done.getLast());
        for (Mission m : Mission.values()) if (p.fuses() < count && !p.isDone(m)) p = p.finish(m);
        return p;
    }

    /**
     * What the laugh track has come to. 0: on cue. 1: late. 2: also when nothing was funny. 3: from
     * right behind you. It gets there over each errand, and between errands once there's a fuse out.
     */
    public int laughs() {
        if (active.isEmpty()) return fuses() > 0 ? 3 : 0;
        int step = step(active.get()), size = active.get().size;
        int stage = step * 6 >= size * 5 ? 3 : step * 3 >= size * 2 ? 2 : step * 3 >= size ? 1 : 0;
        return Math.max(stage, Math.min(3, fuses()));
    }

    private Map<Mission, Integer> with(Mission m, int step) {
        Map<Mission, Integer> all = new EnumMap<>(Mission.class);
        all.putAll(steps);
        all.put(m, step);
        return Map.copyOf(all);
    }

    private List<Mission> without(Mission m) {
        return done.stream().filter(d -> d != m).toList();
    }
}
