package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Titan halindeyken istemci: sol tık saldırı, zıplama (fizik burada), koşma; vanilla vuruş/kullanma kapalı.
 * Enseden çıkma/girme oyuncu animasyonları (DAoT ShifterPlayerAnimationHandler) herkes için burada oynatılır.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class ShifterClient {
    private static boolean jumpWasDown, running;

    private static final class NapeState {
        Boolean lastOut;
        String current;
        long oneshotEnd;
    }

    private static final Map<UUID, NapeState> NAPE = new HashMap<>();

    private static ShifterTitan piloting() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && p.getVehicle() instanceof ShifterTitan t && t.isShifter(p)) return t;
        return null;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            NAPE.clear();
            return;
        }
        ShifterTitan t = piloting();
        if (t != null && mc.screen == null) {
            boolean jump = mc.options.keyJump.isDown();
            if (jump && !jumpWasDown && !t.isDismounting()) {
                t.triggerJump(mc.player);
                Net.CHANNEL.sendToServer(new Net.ShifterInput(1));
            }
            jumpWasDown = jump;
            boolean moving = Math.abs(mc.player.zza) > 0.01F || Math.abs(mc.player.xxa) > 0.01F;
            boolean run = mc.options.keySprint.isDown() && moving && !t.isDismounting();
            if (run != running) {
                running = run;
                Net.CHANNEL.sendToServer(new Net.ShifterInput(run ? 2 : 3));
            }
        } else {
            jumpWasDown = false;
            if (running) {
                running = false;
                if (mc.player.getVehicle() instanceof ShifterTitan) Net.CHANNEL.sendToServer(new Net.ShifterInput(3));
            }
        }
        if (ShiftClient.ANIMATOR) tickNapeAnimations(mc);
    }

    /** DAoT: çıkış duruşuna geçerken exit_nape, geri girerken enter_nape (yarım saniye), dışarıdayken exit_idle. */
    private static void tickNapeAnimations(Minecraft mc) {
        long now = mc.level.getGameTime();
        for (AbstractClientPlayer p : mc.level.players()) {
            NapeState s = NAPE.get(p.getUUID());
            boolean rider = p.getVehicle() instanceof ShifterTitan t && t.isShifter(p);
            if (!rider) {
                if (s != null) {
                    ShiftAnim.nape(p, null);
                    NAPE.remove(p.getUUID());
                }
                continue;
            }
            if (s == null) {
                s = new NapeState();
                NAPE.put(p.getUUID(), s);
            }
            boolean out = ((ShifterTitan) p.getVehicle()).isDismounting();
            String want = null;
            if (s.lastOut != null && s.lastOut != out) {
                want = out ? "exit_nape" : "enter_nape";
                s.oneshotEnd = now + 10L;
            } else if (now < s.oneshotEnd) {
                want = s.current;
            } else if (out) {
                want = "exit_idle";
            }
            s.lastOut = out;
            if (want == null ? s.current != null : !want.equals(s.current)) {
                ShiftAnim.nape(p, want);
                s.current = want;
            }
        }
    }

    /** Titan halinde sol tık titanın saldırısı olur; sağ tık ve blok seçme kapalı. */
    @SubscribeEvent
    public static void interact(InputEvent.InteractionKeyMappingTriggered event) {
        ShifterTitan t = piloting();
        if (t == null) return;
        if (event.isAttack() && !t.isDismounting()) Net.CHANNEL.sendToServer(new Net.ShifterInput(0));
        event.setSwingHand(false);
        event.setCanceled(true);
    }
}
