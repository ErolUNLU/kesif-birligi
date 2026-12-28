package com.kesifbirligi;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** DAoT ShifterStaminaHUD + FancyBar: sağda, sağ barların en üstünde altın renkli dayanıklılık barı ve şimşek simgesi. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class StaminaHud {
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

    /** Kendi katmanı (registerAboveAll): Forge'un sağ taraf sırasına girer, başka modların barlarıyla çakışmaz. */
    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int w, int bottom) {
        Minecraft mc = gui.getMinecraft();
        if (!shifter || mc.player == null || mc.options.hideGui) return;
        gui.setupOverlayRenderState(true, false);
        int targetY;
        if (ShifterHud.abilityBarVisible()) {
            targetY = bottom - 45;
        } else {
            // rightHeight: sağdaki son barın (açlık, hava, susuzluk...) üstü; o satıra otur, sırayı bir satır büyüt
            targetY = bottom - gui.rightHeight + 2;
            gui.rightHeight += 10;
        }
        if (Float.isNaN(smoothY)) smoothY = targetY;
        smoothY += (targetY - smoothY) * 0.15F;
        int y = Math.round(smoothY);
        if (smooth < 0.0F) smooth = stamina;
        smooth += (stamina - smooth) * 0.25F;
        float ratio = max > 0.0F ? smooth / max : 0.0F;
        int x = w / 2 + 91 - W;
        ShifterHud.drawBar(g, x, y, W, ratio, ratio < 0.1F ? RED : GOLD);
        RenderSystem.enableBlend();
        g.blit(BOLT, x - 2 - 7, y + (5 - 10) / 2, 0, 0, 7, 10, 7, 10);
        RenderSystem.disableBlend();
    }
}
