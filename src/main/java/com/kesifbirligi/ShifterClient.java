package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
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
    private static boolean jumpWasDown, running, useDown, crouchDown, dodgeWasDown;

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
            // Sağ tık basılı: duvara tutunma (ve Çene'de kilitlenme)
            boolean use = mc.options.keyUse.isDown() && !t.isDismounting();
            if (use != useDown) {
                useDown = use;
                Net.CHANNEL.sendToServer(new Net.ShifterInput(use ? 4 : 5));
            }
            // Eğilme ayrı paketle: vanilla binek Shift'i her tick sıfırladığı için titriyordu
            boolean crouch = mc.options.keyShift.isDown();
            if (crouch != crouchDown) {
                crouchDown = crouch;
                Net.CHANNEL.sendToServer(new Net.ShifterInput(crouch ? 6 : 7));
            }
            // DAoT kaçınma: hareket tuşuna basılıyken (eğilmeden) yöne göre ileri/geri/sol/sağ
            boolean dodge = ClientSetup.DODGE.isDown();
            if (dodge && !dodgeWasDown && !t.isDismounting()) {
                float fwd = mc.player.input.forwardImpulse, strafe = mc.player.input.leftImpulse;
                boolean hasInput = Math.abs(fwd) > 0.01F || Math.abs(strafe) > 0.01F;
                if (hasInput && !crouch) {
                    int dir = Math.abs(fwd) >= Math.abs(strafe) ? (fwd > 0.0F ? ShifterDodge.FORWARD : ShifterDodge.BACK)
                            : (strafe > 0.0F ? ShifterDodge.LEFT : ShifterDodge.RIGHT);
                    Net.CHANNEL.sendToServer(new Net.ShifterInput(8 + dir));
                }
            }
            dodgeWasDown = dodge;
            abilityKeys(mc, t);
        } else {
            jumpWasDown = false;
            dodgeWasDown = false;
            hardenKey = -1;
            for (net.minecraft.client.KeyMapping key : ClientSetup.ABILITY_KEYS) {
                while (key.consumeClick()) {
                }
            }
            boolean riding = mc.player.getVehicle() instanceof ShifterTitan;
            if (running) {
                running = false;
                if (riding) Net.CHANNEL.sendToServer(new Net.ShifterInput(3));
            }
            if (useDown) {
                useDown = false;
                if (riding) Net.CHANNEL.sendToServer(new Net.ShifterInput(5));
            }
            if (crouchDown) {
                crouchDown = false;
                if (riding) Net.CHANNEL.sendToServer(new Net.ShifterInput(7));
            }
        }
        if (ShiftClient.ANIMATOR) tickNapeAnimations(mc);
    }

    /** DAoT yetenek tuşları (1-9): sunucuya gider; Çene'nin atılması fizik için burada da başlar. */
    /** Saldırı'nın Sertleşme tuşu: kısa basış kol sertleşmesi, 1 saniye basılı tutma kristal siper. */
    private static int hardenKey = -1, hardenHeld;
    private static boolean hardenSent;
    private static final int SIPER_HOLD_TICKS = 20;

    private static void abilityKeys(Minecraft mc, ShifterTitan t) {
        boolean saldiri = AbilityCatalog.bodyOf(t) == TitanPowers.Power.SALDIRI;
        if (hardenKey >= 0) {
            if (ClientSetup.ABILITY_KEYS[hardenKey].isDown()) {
                if (++hardenHeld == SIPER_HOLD_TICKS && !hardenSent) {
                    hardenSent = true;
                    Net.CHANNEL.sendToServer(new Net.ShifterAbility(hardenKey + 1, SaldiriTitan.SIPER_HOLD, AbilityLoadoutClient.page()));
                }
            } else {
                if (!hardenSent && !t.isDismounting()) {
                    Net.CHANNEL.sendToServer(new Net.ShifterAbility(hardenKey + 1, -1, AbilityLoadoutClient.page()));
                }
                hardenKey = -1;
            }
        }
        for (int i = 0; i < ClientSetup.ABILITY_KEYS.length; i++) {
            boolean pressed = false;
            while (ClientSetup.ABILITY_KEYS[i].consumeClick()) pressed = true;
            if (!pressed || t.isDismounting()) continue;
            if (saldiri && AbilityLoadoutClient.isBodySlot(t, i, 6)) {
                // Bırakınca ya da 1 saniye dolunca gönderilir
                if (hardenKey < 0) {
                    hardenKey = i;
                    hardenHeld = 0;
                    hardenSent = false;
                }
                continue;
            }
            // Yetenek ekranındaki yerleşime göre bu tuşta Çene'nin atılması varsa kilit hedefi ve sıçrama burada da
            boolean pounce = t instanceof JawTitan && !KurucuClient.open() && AbilityLoadoutClient.isBodySlot(t, i, 1);
            int target = pounce ? JawLockOn.targetId() : -1;
            Net.CHANNEL.sendToServer(new Net.ShifterAbility(i + 1, target, AbilityLoadoutClient.page()));
            if (pounce && t instanceof JawTitan jaw) {
                Vec3 aim = JawLockOn.aimDirection(jaw);
                jaw.startPounceLeapClient(aim.x, aim.z, target);
            }
        }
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
