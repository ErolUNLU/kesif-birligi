package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class ClientIdentity {
    public static void open(boolean readOnly) {
        Minecraft.getInstance().setScreen(new IdentityRegistrationScreen(readOnly));
    }

    public static void openCard(java.util.UUID owner) {
        Minecraft.getInstance().setScreen(new IdentityRegistrationScreen(true, owner));
    }

    public static void openSurname() {
        Minecraft.getInstance().setScreen(new SurnameScreen());
    }

    public static void openWheel(Net.Wheel wheel) {
        if (Minecraft.getInstance().screen == null) Minecraft.getInstance().setScreen(new WheelScreen(wheel));
    }

    private static Net.Power power = new Net.Power(-1, false);

    /** Ackerman barı ekranda mı (gaz barı onunla çakışmasın diye). */
    public static boolean ackermanBarVisible() {
        return power.percent() >= 0;
    }

    /** Ackerman gücü şu an açık mı (ODM'de hız bonusu için). */
    public static boolean powerActive() {
        return power.active();
    }

    public static void power(Net.Power p) {
        power = p;
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        power = new Net.Power(-1, false);
        Net.HOODED.clear();
    }

    private static float shown = -1;

    private static int argb(int a, int r, int g, int b) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // Ackerman güç barı
    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        if (power.percent() < 0) {
            shown = -1;
            return;
        }
        if (shown < 0) shown = power.percent();
        shown += (power.percent() - shown) * 0.2F;

        GuiGraphics g = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        boolean active = power.active();
        boolean low = power.percent() < 20 && !active;
        double time = System.currentTimeMillis() / 1000.0;
        float pulse = (float) (0.5 + 0.5 * Math.sin(time * (active ? 6.0 : 3.0)));

        int w = 84, h = 4;
        int x = event.getWindow().getGuiScaledWidth() / 2 - w / 2;
        int y = event.getWindow().getGuiScaledHeight() - 68;

        // Gölge, ince çerçeve ve koyu zemin
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, 0x99000000);
        int rim = active ? argb((int) (110 + 110 * pulse), 255, 80, 60) : 0x44FFFFFF;
        g.renderOutline(x - 3, y - 3, w + 6, h + 6, rim);
        g.fill(x, y, x + w, y + h, 0xFF14141A);

        // Dolgu: üstten alta geçişli, üstte ince parlama
        int fill = Math.round(w * Math.max(0, shown) / 100.0F);
        if (fill > 0) {
            int top = active ? 0xFFFF7A52 : 0xFFB8443A;
            int bottom = active ? 0xFFC0261B : 0xFF7A2A25;
            if (low && pulse > 0.5F) {
                top = 0xFFF2B33D;
                bottom = 0xFFA66A12;
            }
            g.fillGradient(x, y, x + fill, y + h, top, bottom);
            g.fill(x, y, x + fill, y + 1, 0x66FFFFFF);
        }

        // Beş bölmeli ayraçlar
        for (int i = 1; i < 5; i++) {
            g.fill(x + i * w / 5, y, x + i * w / 5 + 1, y + h, 0x99000000);
        }

        // Küçük yazılar
        g.pose().pushPose();
        g.pose().scale(0.65F, 0.65F, 1.0F);
        String pct = Math.round(Math.max(0, shown)) + "%";
        g.drawString(font, (active ? "§c" : "§7") + "⚡ ACKERMAN GÜCÜ", (int) (x / 0.65F), (int) ((y - 10) / 0.65F), 0xFFFFFF, true);
        g.drawString(font, "§f" + pct, (int) ((x + w) / 0.65F) - font.width(pct), (int) ((y - 10) / 0.65F), 0xFFFFFF, true);
        g.pose().popPose();
    }

    @SubscribeEvent
    public static void keys(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && Minecraft.getInstance().player != null) {
            while (ClientSetup.WHEEL.consumeClick()) Net.CHANNEL.sendToServer(new Net.Action(-1));
            // Titanın içindeyken R bıçak takmaz; Saldırı Titanı'nda kükreme (DAoT varsayılanı da R)
            ShifterTitan titan = ShifterView.piloted();
            boolean inTitan = Minecraft.getInstance().player.getVehicle() instanceof ShifterTitan;
            while (ClientSetup.RELOAD.consumeClick()) {
                if (titan instanceof SaldiriTitan && !titan.isDismounting()) Net.CHANNEL.sendToServer(new Net.ShifterInput(12));
                else if (!inTitan) Net.CHANNEL.sendToServer(new Net.Reload());
            }
            while (ClientSetup.SHIFT.consumeClick()) Net.CHANNEL.sendToServer(new Net.ShiftRequest());
            for (int i = 0; i < ClientSetup.ORDER_KEYS.length; i++) {
                // Sunucu, çarktaki gibi hak ve bekleme süresine bakar
                while (ClientSetup.ORDER_KEYS[i].consumeClick()) Net.CHANNEL.sendToServer(new Net.Action(ClientSetup.ORDER_KEY_IDS[i]));
            }
        }
    }

    public static void refresh() {
        if (Minecraft.getInstance().level == null) return;
        for (Player p : Minecraft.getInstance().level.players()) {
            p.refreshDimensions();
            p.refreshDisplayName();
        }
    }

    // Boyu görsel olarak uygula
    @SubscribeEvent
    public static void before(RenderPlayerEvent.Pre event) {
        float s = AoTSurnames.cmToScale(Net.own(event.getEntity().getUUID()).height());
        event.getPoseStack().pushPose();
        event.getPoseStack().scale(s, s, s);
    }

    @SubscribeEvent
    public static void after(RenderPlayerEvent.Post event) {
        event.getPoseStack().popPose();
    }
}
