package net.benhocker.merrydeep.client;

import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.Mission;
import net.benhocker.merrydeep.TitleCard;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** Draws the cartoon title card over the game: fades in, holds, fades out. */
public final class TitleCardHud {
    private static final Identifier CARD = Merrydeep.id("textures/gui/title_card.png");
    /** Each errand's card has its own picture on it. */
    private static Identifier art(TitleCard card) {
        for (Mission m : Mission.values()) if (m != Mission.JUST_DESSERTS && m.title.equals(card.title())) return Merrydeep.id("textures/gui/title_card_" + m.id + ".png");
        return CARD;
    }

    private static final int CARD_W = 256, CARD_H = 144;
    private static final int TICKS = 90, FADE = 12;
    private static TitleCard card;
    private static int left;

    private TitleCardHud() {}

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(TitleCard.TYPE, (payload, context) -> {
            card = payload;
            left = TICKS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null) left = 0;
            else if (left > 0 && client.gui.screen() == null && !client.isPaused()) left--;
        });
        HudElementRegistry.addLast(Merrydeep.id("title_card"), TitleCardHud::draw);
    }

    /** The title on screen now, or null. */
    public static String showing() {
        return left > 0 ? card.title() : null;
    }

    private static void draw(GuiGraphicsExtractor g) {
        if (left <= 0) return;
        float alpha = Math.min(1f, Math.min(left, TICKS - left + 1) / (float) FADE);
        int tint = ARGB.color(Math.round(alpha * 255), 255, 255, 255);
        float scale = Math.min(g.guiWidth() / (float) CARD_W, g.guiHeight() / (float) CARD_H) * 0.8f;
        g.pose().pushMatrix();
        g.pose().translate(g.guiWidth() / 2f, g.guiHeight() / 2f);
        g.pose().scale(scale, scale);
        g.blit(GuiPipeline.TEXTURED, art(card), -CARD_W / 2, -CARD_H / 2, 0f, 0f, CARD_W, CARD_H, CARD_W, CARD_H, tint);
        line(g, card.title(), -22, Math.min(2.6f, 176f / Math.max(1, Minecraft.getInstance().font.width(card.title()))), 0xC2385A, alpha);
        line(g, card.subtitle(), 10, 1f, 0x2F5D62, alpha);
        g.pose().popMatrix();
    }

    private static void line(GuiGraphicsExtractor g, String text, int y, float size, int rgb, float alpha) {
        Font font = Minecraft.getInstance().font;
        g.pose().pushMatrix();
        g.pose().translate(0, y);
        g.pose().scale(size, size);
        g.text(font, text, -font.width(text) / 2, 0, ARGB.color(Math.round(alpha * 255), rgb), false);
        g.pose().popMatrix();
    }
}
