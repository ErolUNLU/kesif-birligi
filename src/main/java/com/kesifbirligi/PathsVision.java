package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;

/**
 * Kurucu'nun Yollar görüşü (tuşu N): menzildeki saf titanlar beyaz, titan kullanıcıları altın renkte duvar arkasından
 * parlar; kraliyet kanlı Kurucu titan kullanıcılarının adlarını da görür. Sadece bu oyuncunun ekranında.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public final class PathsVision {
    private static boolean on;
    private static Set<Integer> glowing = new HashSet<>();

    private PathsVision() {
    }

    public static void toggle() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!KurucuClient.founder()) {
            mc.player.displayClientMessage(Component.literal("§c✖ Ymir'in Konağı görüşü sadece Kurucu Titan'da."), true);
            return;
        }
        on = !on;
        if (!on) clear();
        mc.player.displayClientMessage(Component.literal(on ? "§6✦ Ymir'in Konağı görüşü açık" : "§7Ymir'in Konağı görüşü kapandı"), true);
    }

    public static void disable() {
        if (!on) return;
        on = false;
        clear();
    }

    private static void clear() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) for (int id : glowing) ZekeGlowClient.setGlow(mc.level.getEntity(id), false);
        glowing = new HashSet<>();
        ShifterTitan.GOLD_GLOW.clear();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !on) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        double r = KurucuClient.range();
        Entity own = mc.player.getVehicle();
        Set<Integer> next = new HashSet<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof PureTitan || e instanceof ShifterTitan) || e == own || !e.isAlive()) continue;
            if (e instanceof ShifterTitan st && st.isShifter(mc.player)) continue;
            if (e.distanceToSqr(mc.player) > r * r) continue;
            next.add(e.getId());
            ZekeGlowClient.setGlow(e, true);
            if (e instanceof ShifterTitan) ShifterTitan.GOLD_GLOW.add(e.getId());
        }
        for (int id : glowing) {
            if (!next.contains(id)) {
                ZekeGlowClient.setGlow(mc.level.getEntity(id), false);
                ShifterTitan.GOLD_GLOW.remove(id);
            }
        }
        glowing = next;
    }

    /** Kraliyet kanlı Kurucu: titan kullanıcılarının adı titanın üstünde. */
    @SubscribeEvent
    public static void nameTag(RenderNameTagEvent event) {
        if (!on || !KurucuClient.royal() || !(event.getEntity() instanceof ShifterTitan st) || !glowing.contains(st.getId())) return;
        if (st.getShifter() == null) return;
        IdentityData.Identity i = Net.own(st.getShifter());
        String who = i.first().isEmpty() ? "?" : (i.first() + " " + i.surname()).trim();
        event.setContent(Component.literal("§6" + st.titanName() + " §7(" + who + ")"));
        event.setResult(Event.Result.ALLOW);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        on = false;
        glowing = new HashSet<>();
        ShifterTitan.GOLD_GLOW.clear();
    }
}
