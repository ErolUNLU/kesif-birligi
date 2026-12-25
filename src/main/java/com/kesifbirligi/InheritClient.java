package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Güç devralma sahnesi: yiyerek güç alınca ekran kararır, kısa bir Yollar anı (kumlu-altın ışık, yıldızlar, dallanan ışık
 * çizgileri ve yazı) geçer, sonra ekran açılır. Işınlanma yok, oyun sürer; sadece görsel.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class InheritClient {
    private static final int FADE_IN = 20, PATHS = 70, FADE_OUT = 25, TOTAL = FADE_IN + PATHS + FADE_OUT;
    private static int ticks;
    private static String names = "";
    private static long seed;

    public static void start(String powerNames) {
        ticks = TOTAL;
        names = powerNames;
        seed = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.playSound(SoundEvents.BEACON_ACTIVATE, 0.6F, 0.5F);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ticks <= 0) return;
        ticks--;
        Minecraft mc = Minecraft.getInstance();
        if (ticks == FADE_OUT + PATHS - 2 && mc.player != null) mc.player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.6F);
    }

    @SubscribeEvent
    public static void overlay(RenderGuiEvent.Post event) {
        if (ticks <= 0) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = event.getWindow().getGuiScaledWidth(), h = event.getWindow().getGuiScaledHeight();
        float pt = event.getPartialTick();
        float elapsed = TOTAL - ticks + pt;
        // Siyahın yoğunluğu: kararır, Yollar sırasında yarı saydam kalır, sonunda açılır
        float black;
        if (elapsed < FADE_IN) black = elapsed / FADE_IN;
        else if (elapsed < FADE_IN + PATHS) black = 1.0F;
        else black = 1.0F - (elapsed - FADE_IN - PATHS) / FADE_OUT;
        black = Mth.clamp(black, 0.0F, 1.0F);
        g.fill(0, 0, w, h, ((int) (255 * black) << 24));
        // Yollar: kararmış ekranın üstünde altın renkli ışık ve yıldızlar
        float paths = elapsed < FADE_IN ? 0.0F : elapsed < FADE_IN + PATHS ? Math.min(1.0F, (elapsed - FADE_IN) / 15.0F)
                : Math.max(0.0F, 1.0F - (elapsed - FADE_IN - PATHS) / 10.0F);
        if (paths <= 0.0F) return;
        int glow = (int) (90 * paths);
        g.fillGradient(0, 0, w, h, (glow / 3 << 24) | 0x2A3A6A, (glow << 24) | 0xE8C27A);
        java.util.Random r = new java.util.Random(seed);
        // Yıldızlar: yavaşça parıldar
        for (int i = 0; i < 120; i++) {
            int x = r.nextInt(w), y = r.nextInt(h * 2 / 3);
            float tw = 0.5F + 0.5F * Mth.sin(elapsed * 0.15F + i);
            int a = (int) (200 * paths * tw);
            int size = r.nextInt(6) == 0 ? 2 : 1;
            g.fill(x, y, x + size, y + size, (a << 24) | 0xFFF4D6);
        }
        // Ufuktaki ağaçtan yükselen dallanan ışık çizgileri
        int cx = w / 2, base = h * 3 / 4;
        int grow = (int) (Math.min(1.0F, (elapsed - FADE_IN) / 40.0F) * h * 0.6F);
        drawBranch(g, r, cx, base, -90.0, grow, 4, paths);
        // Ufuk: kumlu ışık şeridi
        g.fillGradient(0, base, w, h, ((int) (120 * paths) << 24) | 0xF3D9A4, ((int) (200 * paths) << 24) | 0xB8925A);
        String title = "§6§oYollar...";
        String sub = "§eGüç sana akıyor: §f" + names;
        int a = (int) (255 * paths);
        if (a > 8) {
            g.drawCenteredString(Minecraft.getInstance().font, title, cx, h / 3, (a << 24) | 0xFFFFFF);
            g.drawCenteredString(Minecraft.getInstance().font, sub, cx, h / 3 + 14, (a << 24) | 0xFFFFFF);
        }
    }

    private static void drawBranch(GuiGraphics g, java.util.Random r, int x, int y, double angle, int length, int depth, float alpha) {
        if (length < 4 || depth < 0) return;
        double rad = Math.toRadians(angle);
        int steps = length / 2;
        int px = x, py = y;
        int a = (int) (160 * alpha);
        for (int i = 0; i < steps; i++) {
            px = x + (int) (Math.cos(rad) * i * 2);
            py = y + (int) (Math.sin(rad) * i * 2);
            g.fill(px, py, px + 1, py + 2, (a << 24) | 0xFFE7A8);
        }
        int children = 2;
        for (int c = 0; c < children; c++) {
            double next = angle + (c == 0 ? -1 : 1) * (18 + r.nextInt(22));
            drawBranch(g, r, px, py, next, (int) (length * (0.55 + r.nextDouble() * 0.15)), depth - 1, alpha);
        }
    }
}
