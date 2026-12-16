package com.kesifbirligi;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** DAoT ShifterStaminaHUD + FancyBar: sağda, açlık barının üstünde altın renkli dayanıklılık barı ve şimşek simgesi. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class StaminaHud {
    private static final ResourceLocation XP_ICONS = new ResourceLocation("textures/gui/icons.png");
    private static final ResourceLocation GOLD = new ResourceLocation(KesifBirligi.MODID, "textures/gui/hud/xp_bar_gold.png");
    private static final ResourceLocation RED = new ResourceLocation(KesifBirligi.MODID, "textures/gui/hud/xp_bar_red.png");
    private static final ResourceLocation BOLT = new ResourceLocation(KesifBirligi.MODID, "textures/gui/hud/shifter_bolt.png");
    private static final int W = 72;
    private static float stamina, max = 1000.0F, smooth = -1.0F, smoothY = Float.NaN;
    private static boolean shifter;

    public static void receive(Net.StaminaSync m) {
        if (m.stamina() < 0.0F) {
            shifter = false;
            smooth = -1.0F;
            return;
        }
        stamina = m.stamina();
        max = m.max();
        shifter = true;
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        shifter = false;
        smooth = -1.0F;
    }

    @SubscribeEvent
    public static void render(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.HOTBAR.type()) return;
        Minecraft mc = Minecraft.getInstance();
        if (!shifter || mc.player == null || mc.options.hideGui) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), bottom = g.guiHeight();
        int targetY = barY(mc, bottom);
        if (Float.isNaN(smoothY)) smoothY = targetY;
        smoothY += (targetY - smoothY) * 0.15F;
        int y = Math.round(smoothY);
        if (smooth < 0.0F) smooth = stamina;
        smooth += (stamina - smooth) * 0.25F;
        float ratio = max > 0.0F ? smooth / max : 0.0F;
        int x = w / 2 + 91 - W;
        draw(g, x, y, ratio < 0.1F ? RED : GOLD, ratio);
        RenderSystem.enableBlend();
        g.blit(BOLT, x - 2 - 7, y + (5 - 10) / 2, 0, 0, 7, 10, 7, 10);
        RenderSystem.disableBlend();
    }

    /** DAoT FancyBar.rightBarY: hayatta kalmada açlık barının üstü (havasızken bir sıra daha yukarı). */
    private static int barY(Minecraft mc, int bottom) {
        if (mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return bottom - 31;
        int lift = 0;
        if (mc.player.isEyeInFluid(FluidTags.WATER) || mc.player.getAirSupply() < mc.player.getMaxAirSupply()) lift += 10;
        return bottom - 47 - lift;
    }

    private static void draw(GuiGraphics g, int x, int y, ResourceLocation fill, float ratio) {
        int left = W / 2, rightU = 182 - (W - left);
        RenderSystem.enableBlend();
        g.blit(XP_ICONS, x, y, 0, 64, left, 5, 256, 256);
        g.blit(XP_ICONS, x + left, y, rightU, 64, W - left, 5, 256, 256);
        int fw = Math.round(W * Math.max(0.0F, Math.min(1.0F, ratio)));
        if (fw > 0) {
            g.blit(fill, x, y, 0, 0, Math.min(fw, left), 5, 182, 5);
            if (fw > left) g.blit(fill, x + left, y, rightU, 0, fw - left, 5, 182, 5);
        }
        RenderSystem.disableBlend();
    }
}
