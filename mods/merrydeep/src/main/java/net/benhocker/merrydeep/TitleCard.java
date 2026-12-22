package net.benhocker.merrydeep;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Tells the client to put a cartoon title card on screen for a few seconds. */
public record TitleCard(String title, String subtitle) implements CustomPacketPayload {
    public static final Type<TitleCard> TYPE = new Type<>(Merrydeep.id("title_card"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TitleCard> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, TitleCard::title, ByteBufCodecs.STRING_UTF8, TitleCard::subtitle, TitleCard::new);

    @Override
    public Type<TitleCard> type() {
        return TYPE;
    }

    public static void show(ServerPlayer player, String title, String subtitle) {
        Scares.interrupt(player);
        if (ServerPlayNetworking.canSend(player, TYPE)) ServerPlayNetworking.send(player, new TitleCard(title, subtitle));
    }
}
