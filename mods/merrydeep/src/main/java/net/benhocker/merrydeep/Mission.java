package net.benhocker.merrydeep;

import com.mojang.serialization.Codec;

/** The four errands. They can be done in any order, one at a time, and each pays a broadcast fuse. */
public enum Mission {
    JUST_DESSERTS("just_desserts", "Nan Dollop", "JUST DESSERTS", "in which nothing is spilled", 6),
    /** Even steps: fetch the next wig. Odd steps: it's in your hands. */
    BIG_HAIR_DAY("big_hair_day", "Coco Plume", "BIG HAIR DAY", "in which everyone sits very still", 6),
    /** Clocks caught. */
    WRONG_OCLOCK("wrong_oclock", "Mr. Thimble", "WRONG O'CLOCK", "in which time is made to behave", 5),
    /** Smudges polished off, then the way down in the dark. */
    SUNNY_FOREVER("sunny_forever", "Gale Flatly", "SUNNY FOREVER", "in which it is sunny forever", 6);

    public static final Codec<Mission> CODEC = Codec.STRING.xmap(Mission::byId, m -> m.id);

    public final String id, giver, title, subtitle;
    /** Steps until the giver pays up. */
    public final int size;

    Mission(String id, String giver, String title, String subtitle, int size) {
        this.id = id;
        this.giver = giver;
        this.title = title;
        this.subtitle = subtitle;
        this.size = size;
    }

    public static Mission byId(String id) {
        for (Mission m : values()) if (m.id.equals(id)) return m;
        throw new IllegalArgumentException("no mission " + id);
    }
}
