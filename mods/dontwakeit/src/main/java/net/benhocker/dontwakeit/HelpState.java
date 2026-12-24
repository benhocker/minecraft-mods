package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Who's come to help, and everything they're carrying, saved with the overworld. The people you see are only ever drawn from
 * this: they're never saved themselves, so nothing they hold can be lost with them or turn up twice.
 */
public final class HelpState {
    /** Ticks of play after it wakes before the first of them turns up. */
    static final int FIRST = 12000;

    /** One of them. They keep their things wherever they are, and whatever happens to whoever you thought was them. */
    public static final class Member {
        private static final Codec<Member> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("who").forGetter(m -> m.who),
                Codec.LONG.fieldOf("met").forGetter(m -> m.met),
                ItemStack.OPTIONAL_CODEC.listOf().fieldOf("bag").forGetter(m -> List.copyOf(m.bag.getItems())),
                Codec.FLOAT.optionalFieldOf("health", 20f).forGetter(m -> m.health),
                Codec.INT.optionalFieldOf("away", 0).forGetter(m -> m.away),
                Codec.INT.optionalFieldOf("gone", 0).forGetter(m -> m.gone),
                Codec.BOOL.optionalFieldOf("left", false).forGetter(m -> m.left),
                Codec.BOOL.optionalFieldOf("replaced", false).forGetter(m -> m.replaced),
                GlobalPos.CODEC.optionalFieldOf("waiting").forGetter(m -> Optional.ofNullable(m.waiting)),
                Codec.FLOAT.optionalFieldOf("food", 20f).forGetter(m -> m.food),
                Codec.INT.optionalFieldOf("trust", Trust.START).forGetter(m -> m.trust),
                Codec.INT.optionalFieldOf("warned", 0).forGetter(m -> m.warned),
                Codec.BOOL.optionalFieldOf("tools", false).forGetter(m -> m.tools),
                Crafts.Order.CODEC.optionalFieldOf("craft").forGetter(m -> Optional.ofNullable(m.craft)),
                GlobalPos.CODEC.optionalFieldOf("station").forGetter(m -> Optional.ofNullable(m.station))).apply(i, Member::new));

        public final int who;
        /** The day they got here. */
        final long met;
        public final SimpleContainer bag = new SimpleContainer(27) {
            @Override
            public boolean stillValid(Player player) {
                return body != null && !body.isRemoved() && body.distanceTo(player) < 9;
            }
        };
        float health = 20;
        /** Ticks until they may come back, and how long it's been since anybody saw them. */
        int away, gone;
        /** Whether the chat has said they left. */
        boolean left = true;
        /** Somebody else has been here as them. */
        boolean replaced;
        /** Where they were told to stay, or null if they're to follow. */
        public GlobalPos waiting;
        public HelperEntity body;
        /** 0 to 20, like yours. */
        public float food = 20;
        /** See {@link Trust}: how much of it there is, and how many warnings they've given. */
        int trust = Trust.START, warned;
        /** Whether they've been given a pick and an axe: people who came before there was anything to dig with haven't. */
        boolean tools;
        /** What they're getting for you, if anything; not saved, so after a break they're just following again. */
        public Digs.Job job;
        /** What they're making, if anything, and where they've put their own table or furnace down to do it, until they pick it up again. */
        public Crafts.Order craft;
        GlobalPos station;
        /** Something they've offered to do if you say yes, and until when; and which kind of tool of theirs has given out. Neither's saved. */
        Crafts.Order offer;
        int offered, tryAt;
        String worn;
        /** Whether they've said they're hungry, and where they last caught something. */
        boolean hinted;
        net.minecraft.world.phys.Vec3 kill;
        /** Server ticks: when they last warned you, and when you last hit them. How far off they were last time anybody looked. */
        int warnedAt, hitAt = -10000;
        float far;

        Member(int who, long met) {
            this.who = who;
            this.met = met;
        }

        private Member(int who, long met, List<ItemStack> bag, float health, int away, int gone, boolean left, boolean replaced, Optional<GlobalPos> waiting, float food, int trust, int warned, boolean tools, Optional<Crafts.Order> craft, Optional<GlobalPos> station) {
            this(who, met);
            for (int i = 0; i < Math.min(bag.size(), this.bag.getContainerSize()); i++) this.bag.setItem(i, bag.get(i));
            this.health = health;
            this.away = away;
            this.gone = gone;
            this.left = left;
            this.replaced = replaced;
            this.waiting = waiting.orElse(null);
            this.food = food;
            this.trust = trust;
            this.warned = warned;
            this.tools = tools;
            this.craft = craft.orElse(null);
            this.station = station.orElse(null);
        }

        public String name() {
            return Helpers.NAMES.get(who);
        }
    }

    private static final Codec<HelpState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("off", false).forGetter(s -> s.off),
            Codec.INT.optionalFieldOf("next", FIRST).forGetter(s -> s.next),
            Codec.INT.optionalFieldOf("fake", -1).forGetter(s -> s.fake),
            Codec.INT.optionalFieldOf("lead", 0).forGetter(s -> s.lead),
            Member.CODEC.listOf().optionalFieldOf("members", List.of()).forGetter(s -> s.members)).apply(i, HelpState::new));
    static final AttachmentType<HelpState> TYPE = AttachmentRegistry.create(DontWakeIt.id("helpers"), b -> b.persistent(CODEC));

    /** The player would rather be alone. */
    boolean off;
    /** Ticks until the next one turns up. */
    int next;
    /** Which of them isn't, or -1, and how many ticks before it wants to show you something. */
    int fake, lead;
    final List<Member> members;

    private HelpState(boolean off, int next, int fake, int lead, List<Member> members) {
        this.off = off;
        this.next = next;
        this.fake = fake;
        this.lead = lead;
        this.members = new ArrayList<>(members);
    }

    static void register() {}

    static HelpState get(MinecraftServer server) {
        HelpState state = server.overworld().getAttached(TYPE);
        if (state == null) {
            state = new HelpState(false, FIRST, -1, 0, List.of());
            state.save(server);
        }
        return state;
    }

    void save(MinecraftServer server) {
        server.overworld().setAttached(TYPE, this);
    }

    Member member(int who) {
        for (Member member : members) if (member.who == who) return member;
        return null;
    }
}
