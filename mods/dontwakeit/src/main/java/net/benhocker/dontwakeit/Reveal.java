package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

/** Boxes to draw through the walls for a while, for whoever used one of the miner's tools: where, and what color. */
public record Reveal(List<BlockPos> at, List<Integer> colors) implements CustomPacketPayload {
    private static final int MOST = 512;
    public static final Type<Reveal> TYPE = new Type<>(DontWakeIt.id("reveal"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Reveal> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(MOST)), Reveal::at, ByteBufCodecs.INT.apply(ByteBufCodecs.list(MOST)), Reveal::colors, Reveal::new);
    /** How long they stay, in ticks. */
    public static final int LASTS = 160;
    private static final int REACH = 12, FAKE = 0xFF7CFF5A;
    private static final Map<String, Integer> COLORS = Map.of("diamond", 0xFF4AEDD9, "emerald", 0xFF2EE66B, "gold", 0xFFFFD83D, "redstone", 0xFFFF3030, "lapis", 0xFF3F6BFF,
            "iron", 0xFFE0B090, "copper", 0xFFE07A4A, "coal", 0xFF707078, "quartz", 0xFFF4EEE6, "debris", 0xFFB06A50);


    @Override
    public Type<Reveal> type() {
        return TYPE;
    }

    /** Every ore near the player. */
    public static void ores(ServerPlayer player) {
        ServerLevel level = player.level();
        Reveal reveal = new Reveal(new ArrayList<>(), new ArrayList<>());
        for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(player.blockPosition(), REACH, REACH, REACH)) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(ConventionalBlockTags.ORES) || reveal.at.size() >= MOST) continue;
            String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            reveal.at.add(pos.immutable());
            reveal.colors.add(COLORS.entrySet().stream().filter(e -> name.contains(e.getKey())).map(Map.Entry::getValue).findFirst().orElse(0xFFFFFFFF));
        }
        send(player, reveal, reveal.at.isEmpty() ? "The pick hangs straight down. Nothing here." : null);
    }

    /** Everything near the player that isn't what it looks like. */
    public static void fakes(ServerPlayer player) {
        ServerLevel level = player.level();
        Reveal reveal = new Reveal(new ArrayList<>(), new ArrayList<>());
        for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(player.blockPosition(), 2 * REACH, 6, 2 * REACH)) {
            if (!level.getBlockState(pos).is(Things.FAKES) || reveal.at.size() >= MOST) continue;
            reveal.at.add(pos.immutable());
            reveal.colors.add(FAKE);
        }
        send(player, reveal, reveal.at.isEmpty() ? "The flame burns steady. Everything here is what it seems." : null);
    }

    private static void send(ServerPlayer player, Reveal reveal, String nothing) {
        player.level().playSound(null, player.blockPosition(), Things.TOOL_HUM, SoundSource.PLAYERS, 0.7f, 1f);
        if (nothing != null) player.sendOverlayMessage(net.minecraft.network.chat.Component.literal(nothing));
        else if (ServerPlayNetworking.canSend(player, TYPE)) ServerPlayNetworking.send(player, reveal);
    }
}
