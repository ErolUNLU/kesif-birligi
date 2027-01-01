package com.kesifbirligi;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.NamedGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * DAoT titan ekranı: titanın içindeyken hotbar, XP, kalpler, zırh, açlık, hava ve binek kalpleri gizlenir; altta yetenek
 * barı (simgeler, tuşlar, bekleme süreleri), solda yeşil titan can barı, sağda altın dayanıklılık barı.
 * Titanın sırtındaki biri (ağızda tutulan) için binek kalpleri yerine açlık barı görünür.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public final class ShifterHud {
    private static final ResourceLocation XP_ICONS = new ResourceLocation("textures/gui/icons.png");
    private static final ResourceLocation GREEN = rl("textures/gui/hud/xp_bar_green.png");
    private static final ResourceLocation SLOT = rl("textures/gui/shifter/abilities_slot_unselected.png");
    private static final ResourceLocation SLOT_SELECTED = rl("textures/gui/shifter/abilities_slot_selected.png");
    private static final ResourceLocation[] JAW_ICONS = {
            rl("textures/gui/shifter/ability_titan_pounce.png"), rl("textures/gui/shifter/ability_titan_kickback.png"),
            rl("textures/gui/shifter/ability_titan_slash_barrage.png"), rl("textures/gui/shifter/ability_titan_jaw_nape_hardening.png"),
            rl("textures/gui/shifter/ability_titan_chomp.png")};
    /** DAoT Yük Titanı: 1 ısırma, 2 kaya toplama, 3 fırlayarak çıkma, 4 duman perdesi, 7 yük, 8 yükü aç (yazı), 9 kilit. */
    private static final ResourceLocation[] CART_ICONS = {
            rl("textures/gui/shifter/ability_titan_cart_chomp.png"), rl("textures/gui/shifter/ability_titan_collect_boulder.png"),
            rl("textures/gui/shifter/ability_titan_eject.png"), rl("textures/gui/shifter/ability_titan_smoke_screen.png"), null, null,
            rl("textures/gui/shifter/ability_titan_cargo.png"), null, rl("textures/gui/shifter/ability_titan_lock.png")};
    private static final String[] CART_LABELS = {null, null, null, null, null, null, null, "Aç", null};
    /** DAoT Saldırı Titanı: 1 yere vurma, 4 ağır yumruk, 7 tutma, 8 Kristal Kale (9 boş: Çılgınlık kaldırıldı). */
    private static final ResourceLocation[] ATTACK_ICONS = {
            rl("textures/gui/shifter/ability_titan_ground_stomp.png"), null, null,
            rl("textures/gui/shifter/ability_titan_heavy_punch.png"), null, null,
            rl("textures/gui/shifter/ability_titan_grab_female.png"),
            rl("textures/gui/shifter/ability_titan_hardened_block.png"),
            null};
    /** DAoT Dişi Titan: 1 yere vurma, 2 tekme, 3 çağrı kükremesi, 4 tel koparma, 5 korunma, 6 sertleşme, 7 tutma (8 boş, 9 kristal). */
    private static final ResourceLocation[] FEMALE_ICONS = {
            rl("textures/gui/shifter/female_ability_titan_ground_stomp.png"), rl("textures/gui/shifter/female_ability_titan_head_kick.png"),
            rl("textures/gui/shifter/female_ability_titan_summoning_roar.png"), rl("textures/gui/shifter/female_ability_titan_wire_swing.png"),
            rl("textures/gui/shifter/female_abilitiy_titan_nape_covering.png"), rl("textures/gui/shifter/female_abilitiy_titan_nape_hardening.png"),
            rl("textures/gui/shifter/ability_titan_grab_female.png"), null, null};
    /** DAoT Zırhlı Titan: 1 yere vurma, 2 tekme, 3 ağır saldırı, 4 hücum, 5 zırh kırma, 6 titan fırlatma, 7 tutma, 8 tırmanma, 9 bilinç aktarımı. */
    private static final ResourceLocation[] ARMORED_ICONS = {
            rl("textures/gui/shifter/ability_titan_hardened_stomp.png"), rl("textures/gui/shifter/ability_armored_kick.png"),
            rl("textures/gui/shifter/ability_titan_armored_heavy.png"), rl("textures/gui/shifter/ability_titan_breach.png"),
            rl("textures/gui/shifter/ability_titan_armor_shatter.png"), rl("textures/gui/shifter/ability_titan_toss.png"),
            rl("textures/gui/shifter/ability_titan_titan_hardened_grab.png"), rl("textures/gui/shifter/ability_titan_hardened_fists_tier_1.png"),
            rl("textures/gui/shifter/ability_titan_consciousness_transfer.png")};
    /** Savaş Çekici Titanı (7: Kristal Pençe). */
    private static final ResourceLocation[] WARHAMMER_ICONS = {
            rl("textures/gui/shifter/ability_titan_hammer_attack.png"), rl("textures/gui/shifter/ability_titan_ground_stomp_warhammer.png"),
            rl("textures/gui/shifter/ability_titan_ground_smash_warhammer.png"), rl("textures/gui/shifter/ability_titan_piercing_thorns.png"),
            rl("textures/gui/shifter/ability_titan_spike_field.png"), rl("textures/gui/shifter/ability_titan_hardened_block.png"),
            rl("textures/gui/shifter/ability_titan_grab_female.png"), rl("textures/gui/shifter/abilities_titan_giant_spike.png"),
            rl("textures/gui/shifter/abilities_titan_summon_hammer.png")};
    /** Kurucu Titan (15 blok): 1 yere vurma, 2 tekme, 3 korunma, 7 tutma. */
    private static final ResourceLocation[] FOUNDING_ICONS = {
            rl("textures/gui/shifter/ability_titan_ground_stomp.png"), null, null,
            rl("textures/gui/shifter/ability_titan_grab_female.png"), null, null, null, null, null};
    private static final String[] FOUNDING_LABELS = {null, "T", "K", null, null, null, null, null, null};
    /** Kurucu II (eklenti): 4 buhar, 5 dev tekme, 6 patlama (simgesi yok), 8 cehennem sıcağı (Muazzam simgeleri), 9 emir modu. */
    private static final ResourceLocation[] FOUNDING_DEV_ICONS = {
            rl("textures/gui/shifter/ability_titan_ground_stomp.png"), null, null,
            rl("textures/gui/shifter/ability_titan_colossal_steam.png"), rl("textures/gui/shifter/ability_titan_colossal_kick.png"), null,
            rl("textures/gui/shifter/ability_titan_grab_female.png"), rl("textures/gui/shifter/ability_titan_infernal_heat.png"), null};
    private static final String[] FOUNDING_DEV_LABELS = {null, "T", "K", null, null, "Patla", null, null, "Emir"};
    /** Ymir (eklentide 1-3 simgesiz): 1 çığlık, 2 ezme, 3 yumruk, 4-8 Kurucu II gibi (7 boş), 9 emir modu. */
    private static final ResourceLocation[] YMIR_ICONS = {null, null, null,
            rl("textures/gui/shifter/ability_titan_colossal_steam.png"), rl("textures/gui/shifter/ability_titan_colossal_kick.png"), null,
            null, rl("textures/gui/shifter/ability_titan_infernal_heat.png"), null};
    private static final String[] YMIR_LABELS = {"Çığlık", "Ezme", "Yumruk", null, null, "Patla", null, null, "Emir"};
    /** Kurucu emirleri: 1 Dur, 2 Serbest, 3 Gel, 4 Saldır (DAoT Canavar emir simgeleri), 5 Titanlar menüsü, 9 kapat. */
    private static final ResourceLocation[] COMMAND_ICONS = {
            rl("textures/gui/shifter/ability_titan_stop.png"), rl("textures/gui/shifter/ability_titan_continue.png"),
            rl("textures/gui/shifter/ability_titan_regroup.png"), rl("textures/gui/shifter/ability_titan_target.png"), null, null, null, null, null};
    private static final String[] COMMAND_LABELS = {null, null, null, null, "Liste", "Çağır", "Muhafız", "Dokun.", "Kapat"};
    private static final String[] COMMAND_LABELS_DEV = COMMAND_LABELS;
    /** Kraliyet Emirleri: çarktaki simgeler. */
    private static final String[] ROYAL_LABELS = {"§4✋", "§4☠", "§4👣", "§4⚔", "§4☰", "§6✦", null, null, "Kapat"};
    /** Simgesi olmayan yuvaların yazısı: 2 tekme (T), 3 korunma (K), 6 sertleşme. */
    private static final String[] ATTACK_LABELS = {null, "T", "K", null, null, "Sertleş", null, null, null};
    private static final int SLOT_SIZE = 22, SLOT_STEP = 24, BAR_WIDTH = 214;
    private static final float LABEL_SCALE = 0.6666667F;
    private static int lastVehicle = -1;

    private ShifterHud() {
    }

    private static ResourceLocation rl(String path) {
        return new ResourceLocation(KesifBirligi.MODID, path);
    }

    /** DAoT ShifterAbilityHUD.isAbilityBarVisible. */
    public static boolean abilityBarVisible() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return false;
        ShifterTitan t = ShifterView.piloted();
        return (t instanceof JawTitan || t instanceof YukTitan || t instanceof SaldiriTitan || t instanceof ZirhliTitan || t instanceof SavasCekiciTitan
                || t instanceof YmirTitan) && !t.isDismounting();
    }

    /** DAoT TitanHotbarHideMixin + MountHealthBarMixin. */
    @SubscribeEvent
    public static void hideVanilla(RenderGuiOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getVehicle() instanceof ShifterTitan t)) return;
        NamedGuiOverlay o = event.getOverlay();
        if (o == VanillaGuiOverlay.MOUNT_HEALTH.type()) {
            event.setCanceled(true);
            return;
        }
        boolean inNape = t.isShifter(mc.player) && !t.isDismounting();
        if (inNape && (o == VanillaGuiOverlay.HOTBAR.type() || o == VanillaGuiOverlay.EXPERIENCE_BAR.type()
                || o == VanillaGuiOverlay.ITEM_NAME.type() || o == VanillaGuiOverlay.PLAYER_HEALTH.type()
                || o == VanillaGuiOverlay.ARMOR_LEVEL.type() || o == VanillaGuiOverlay.FOOD_LEVEL.type()
                || o == VanillaGuiOverlay.AIR_LEVEL.type() || o == VanillaGuiOverlay.JUMP_BAR.type())) {
            event.setCanceled(true);
            return;
        }
        if (o == VanillaGuiOverlay.FOOD_LEVEL.type()) {
            // Titan binek sayılmaz: binek kalpleri yerine açlık barı (vanilla binerken açlığı gizler)
            event.setCanceled(true);
            if (mc.gui instanceof ForgeGui gui && !mc.options.hideGui && gui.shouldDrawSurvivalElements()) {
                gui.setupOverlayRenderState(true, false);
                gui.renderFood(event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight(), event.getGuiGraphics());
            }
        }
    }

    /** Titana binince çıkan "inmek için Shift'e bas" yazısı gösterilmez (DAoT). */
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        Entity vehicle = mc.player == null ? null : mc.player.getVehicle();
        int id = vehicle instanceof ShifterTitan ? vehicle.getId() : -1;
        if (id != -1 && id != lastVehicle) mc.gui.setOverlayMessage(Component.empty(), false);
        lastVehicle = id;
    }

    /** Hotbar'ın üstüne kayıtlı katman (hotbar gizlense de çizilir). */
    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = gui.getMinecraft();
        if (mc.player == null || mc.options.hideGui) return;
        gui.setupOverlayRenderState(true, false);
        ShifterTitan t = ShifterView.piloted();
        if (t == null && KraliyetClient.open() && !KurucuClient.open()) {
            // Kraliyet Emirleri: Kurucu emirleri gibi hotbar'ın üstünde (simgeler çarktakiyle aynı)
            // Simgeler yazı karakteri: yuvayı dolduracak kadar büyük çizilir
            renderBarAt(g, mc, width, height - 72, -1, new ResourceLocation[9], ROYAL_LABELS, null, new int[9], new int[9], 1.6F);
            g.drawCenteredString(mc.font, "§4👑 Kraliyet emirleri §8» §7kendi titanların", width / 2, height - 92, 0xFFFFFF);
            return;
        }
        if (t == null && KurucuClient.open()) {
            // İnsan halindeki Kurucu: emir barı hotbar'ın üstünde
            renderCommands(g, mc, width, height - 72, false);
            return;
        }
        if (t == null || t.isDismounting()) return;
        // DAoT ShifterHealthHUD: kalplerin yerinde yeşil titan can barı
        float ratio = t.getMaxHealth() > 0.0F ? t.getHealth() / t.getMaxHealth() : 0.0F;
        drawBar(g, width / 2 - 91, leftBarY(mc, height), 81, ratio, GREEN);
        // Kurucu emirleri açıksa hangi bedende olursa olsun bar emirleri gösterir (yetenek ekranından başka titana konmuş olabilir)
        if (KurucuClient.open()) renderCommands(g, mc, width, height - SLOT_SIZE - 4, t instanceof KurucuDevTitan);
        else if (t instanceof JawTitan jaw) renderJaw(g, mc, jaw, width, height);
        else if (t instanceof YukTitan cart) renderCart(g, mc, cart, width, height);
        else if (t instanceof KurucuDevTitan dev) renderFoundingDev(g, mc, dev, width, height);
        else if (t instanceof YmirTitan ymir) renderYmir(g, mc, ymir, width, height);
        else if (t instanceof DisiTitan female) renderFemale(g, mc, female, width, height);
        else if (t instanceof KurucuTitan founding) renderFounding(g, mc, founding, width, height);
        else if (t instanceof SaldiriTitan attack) renderAttack(g, mc, attack, width, height);
        else if (t instanceof ZirhliTitan armored) renderArmored(g, mc, armored, width, height);
        else if (t instanceof SavasCekiciTitan hammer) renderWarhammer(g, mc, hammer, width, height);
        // Kükreme (R) donmasının bekleme süresi: Saldırı ve Kurucu bedenleri (Ymir'de 1. yuvada)
        if (!KurucuClient.open() && t instanceof SaldiriTitan && !(t instanceof DisiTitan)) renderRoar(g, mc, t, width, height - SLOT_SIZE - 4);
    }

    /** Barın sağında, sayfa yuvasının yanında: "R Kükreme" hazır ya da kalan saniye. */
    private static void renderRoar(GuiGraphics g, Minecraft mc, ShifterTitan t, int width, int y) {
        int left = t.roarCooldownLeft();
        String key = ClientSetup.RELOAD.getTranslatedKeyMessage().getString().toUpperCase();
        int x = (width - BAR_WIDTH) / 2 + 10 * SLOT_STEP + 4;
        String text = left > 0 ? "§7" + key + " Kükreme §c" + (left + 19) / 20 + "s" : "§7" + key + " Kükreme §a✔";
        g.pose().pushPose();
        g.pose().translate(x, y + 7.0F, 0.0F);
        g.pose().scale(0.75F, 0.75F, 1.0F);
        g.drawString(mc.font, text, 0, 0, 0xFFFFFF, true);
        g.pose().popPose();
    }

    /** DAoT FancyBar.leftBarY. */
    private static int leftBarY(Minecraft mc, int bottom) {
        if (abilityBarVisible()) return bottom - 45;
        if (mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return bottom - 31;
        float maxHealth = Math.max(mc.player.getMaxHealth(), mc.player.getHealth());
        int absorption = Mth.ceil(mc.player.getAbsorptionAmount());
        int rows = Mth.ceil((maxHealth + absorption) / 2.0F / 10.0F);
        int rowHeight = Math.max(10 - (rows - 2), 3);
        int lift = Math.max(rows - 1, 0) * rowHeight;
        if (mc.player.getArmorValue() > 0) lift += 10;
        return bottom - 47 - lift;
    }

    /** DAoT FancyBar.draw: XP barı biçiminde, ortası birleştirilmiş kısa bar. */
    static void drawBar(GuiGraphics g, int x, int y, int width, float ratio, ResourceLocation fill) {
        int left = width / 2, rightU = 182 - (width - left);
        RenderSystem.enableBlend();
        g.blit(XP_ICONS, x, y, 0, 64, left, 5, 256, 256);
        g.blit(XP_ICONS, x + left, y, rightU, 64, width - left, 5, 256, 256);
        int fw = Math.round(width * Math.max(0.0F, Math.min(1.0F, ratio)));
        if (fw > 0) {
            g.blit(fill, x, y, 0, 0, Math.min(fw, left), 5, 182, 5);
            if (fw > left) g.blit(fill, x + left, y, rightU, 0, fw - left, 5, 182, 5);
        }
        RenderSystem.disableBlend();
    }

    /** DAoT ShifterAbilityHUD (Çene): 1 atılma, 2 geri tekme, 3 kazma, 4 ense sertleştirme, 5 ısırma. */
    private static void renderJaw(GuiGraphics g, Minecraft mc, JawTitan jaw, int width, int height) {
        int active = -1;
        if (jaw.isTitanAttacking() && JawTitan.isPounce(jaw.attackNumber())) active = 0;
        else if (jaw.isTitanAttacking() && jaw.attackNumber() == JawTitan.KICKBACK) active = 1;
        else if (jaw.isBarraging()) active = 2;
        else if (jaw.isChomping() || jaw.isGrabbing()) active = 4;
        else if (jaw.napeHardened()) active = 3;
        int[] remaining = new int[9], total = new int[9];
        remaining[0] = jaw.pounceCooldown();
        total[0] = JawTitan.cdPounce();
        remaining[1] = jaw.kickbackCooldown();
        total[1] = JawTitan.cdKickback();
        remaining[2] = jaw.barrageCooldown();
        total[2] = JawTitan.cdBarrage();
        remaining[4] = jaw.chompCooldown();
        total[4] = JawTitan.cdChomp();
        renderBar(g, mc, width, height, active, JAW_ICONS, null, null, remaining, total);
    }

    /** DAoT ShifterAbilityHUD (Yük): 1 ısırma, 2 kaya, 3 fırlayarak çıkma, 4 duman, 7 yük sandığı, 8 yükü aç, 9 kilit. */
    private static void renderCart(GuiGraphics g, Minecraft mc, YukTitan cart, int width, int height) {
        int active = cart.isChomping() || cart.isGrabbing() ? 0 : cart.getBoulderState() != YukTitan.BOULDER_NONE ? 1
                : cart.isEquipping() ? 6 : cart.cargoLocked() ? 8 : -1;
        int[] remaining = new int[9], total = new int[9];
        remaining[1] = cart.boulderCooldown();
        total[1] = YukTitan.BOULDER_COOLDOWN_TICKS;
        boolean[] locked = new boolean[9];
        locked[7] = !cart.isCargo();
        locked[8] = !cart.isCargo();
        renderBar(g, mc, width, height, active, CART_ICONS, CART_LABELS, locked, remaining, total);
    }

    /** DAoT ShifterAbilityHUD (Saldırı): tutarken/fırlatırken/yerken 7. yuva yanar; Zırh İksiri yoksa 6. yuva kilitli. */
    private static void renderAttack(GuiGraphics g, Minecraft mc, SaldiriTitan t, int width, int height) {
        int active = t.isWalling() ? 7 : t.isGrabbing() || t.isThrowing() || t.isEating() ? 6 : -1;
        boolean[] locked = new boolean[9];
        locked[5] = !t.riderHasHardening();
        locked[7] = !t.riderHasHardening();
        renderBar(g, mc, width, height, active, ATTACK_ICONS, ATTACK_LABELS, locked, new int[9], new int[9]);
    }

    /** DAoT getFemaleTitanActiveSlot: yere vurma 1, tekme 2, korunma 5; kükreme, tel koparma ve tutma da yanar. */
    private static void renderFemale(GuiGraphics g, Minecraft mc, DisiTitan t, int width, int height) {
        int num = t.attackNumber();
        int active = t.isRoaring() ? 2 : t.isWireYanking() ? 3 : t.isProtecting() ? 4
                : t.isGrabbing() || t.isThrowing() || t.isEating() ? 6
                : t.isTitanAttacking() && num == SaldiriTitan.GROUNDSMASH_NUM ? 0
                : t.isTitanAttacking() && num == SaldiriTitan.KICK_NUM ? 1 : -1;
        boolean[] locked = new boolean[9];
        locked[5] = !t.riderHasHardening();
        int[] remaining = new int[9], total = new int[9];
        // Kükreme her zaman atılır; geri sayım sadece donma bekleme süresi
        if (!t.isRoaring()) {
            remaining[2] = t.roarCooldownLeft();
            total[2] = ShifterTitan.cdRoarFreeze();
        }
        renderBar(g, mc, width, height, active, FEMALE_ICONS, null, locked, remaining, total);
    }

    /** DAoT ShifterAbilityHUD (Zırhlı): bekleme süreleri 1-3; bacak zırhı kırıldıysa 5, bilinç aktarımı kullanıldıysa 9 sönük. */
    private static void renderArmored(GuiGraphics g, Minecraft mc, ZirhliTitan t, int width, int height) {
        int active = -1;
        int num = t.attackNumber();
        if (t.isGrabbing() && !t.isTossing() || t.isThrowing() || t.isEating()) active = 6;
        else if (t.isTossing()) active = 5;
        else if (t.isConsciousnessTransferActive()) active = 8;
        else if (t.isClimbEnabled()) active = 7;
        else if (t.isBreaching()) active = 3;
        else if (t.isTitanAttacking() && num == ZirhliTitan.GROUNDSMASH_NUM) active = 0;
        else if (t.isTitanAttacking() && num == ZirhliTitan.KICK_NUM) active = 1;
        else if (t.isTitanAttacking() && num == ZirhliTitan.HEAVY_NUM) active = 2;
        int[] remaining = new int[9], total = new int[9];
        remaining[0] = t.stompCooldown();
        total[0] = ZirhliTitan.cdStomp();
        remaining[1] = t.kickCooldown();
        total[1] = ZirhliTitan.cdKick();
        remaining[2] = t.heavyCooldown();
        total[2] = ZirhliTitan.cdHeavy();
        boolean[] spent = new boolean[9];
        spent[4] = t.isLegsShattered();
        spent[8] = t.isConsciousnessTransferUsed() && !t.isConsciousnessTransferActive();
        renderBar(g, mc, width, height, active, ARMORED_ICONS, null, spent, remaining, total);
    }

    /** DAoT getWarhammerActiveSlot: çekiç vuruşu 1, döndürme 3, dikenler 4, tarla 5, dev diken 8. */
    private static void renderWarhammer(GuiGraphics g, Minecraft mc, SavasCekiciTitan t, int width, int height) {
        int active = -1;
        if (t.isTitanAttacking()) {
            active = switch (t.attackNumber()) {
                case SavasCekiciTitan.HAMMER_SLAM_NUM -> 0;
                case SavasCekiciTitan.SPIN_NUM -> 2;
                case SavasCekiciTitan.THORNS_NUM -> 3;
                case SavasCekiciTitan.FIELD_NUM -> 4;
                case SavasCekiciTitan.IMPALE_NUM -> 7;
                default -> -1;
            };
        }
        renderBar(g, mc, width, height, active, WARHAMMER_ICONS, null, null, new int[9], new int[9]);
    }

    /** Kurucu Titan (15 blok): tutarken/fırlatırken/yerken 7. yuva yanar. */
    private static void renderFounding(GuiGraphics g, Minecraft mc, KurucuTitan t, int width, int height) {
        int active = t.isGrabbing() || t.isThrowing() || t.isEating() ? 3 : -1;
        renderBar(g, mc, width, height, active, FOUNDING_ICONS, FOUNDING_LABELS, null, new int[9], new int[9]);
    }

    /** Kurucu II: buhar, dev tekme ve patlamanın bekleme süreleri; cehennem sıcağı açıkken 8 yanar. */
    private static void renderFoundingDev(GuiGraphics g, Minecraft mc, KurucuDevTitan t, int width, int height) {
        int state = t.foundingState();
        int active = (state & 1) != 0 ? 3 : (state & 2) != 0 ? 4 : (state & 4) != 0 ? 7
                : t.isGrabbing() || t.isThrowing() || t.isEating() ? 6 : -1;
        int[] remaining = new int[9], total = new int[9];
        remaining[3] = t.steamCooldownLeft();
        total[3] = FoundingAbilities.cdSteam();
        remaining[4] = t.kickCooldownLeft();
        total[4] = FoundingAbilities.cdKick();
        remaining[5] = t.blastCooldownLeft();
        total[5] = FoundingAbilities.cdBlast();
        renderBar(g, mc, width, height, active, FOUNDING_DEV_ICONS, FOUNDING_DEV_LABELS, null, remaining, total);
    }

    /** Ymir: çığlık, ezme, yumruk sürerken yanar; Muazzam yeteneklerinin bekleme süreleri. */
    private static void renderYmir(GuiGraphics g, Minecraft mc, YmirTitan t, int width, int height) {
        int state = t.foundingState();
        int num = t.attackNumber();
        int active = t.isScreaming() ? 0 : t.isTitanAttacking() && num == YmirTitan.SMASH_NUM ? 1
                : t.isTitanAttacking() && num == YmirTitan.PUNCH_NUM ? 2
                : (state & 1) != 0 ? 3 : (state & 2) != 0 ? 4 : (state & 4) != 0 ? 7 : -1;
        int[] remaining = new int[9], total = new int[9];
        // Çığlık her zaman atılır; geri sayım sadece donma bekleme süresi
        if (!t.isScreaming()) {
            remaining[0] = t.roarCooldownLeft();
            total[0] = ShifterTitan.cdRoarFreeze();
        }
        remaining[3] = t.steamCooldownLeft();
        total[3] = FoundingAbilities.cdSteam();
        remaining[4] = t.kickCooldownLeft();
        total[4] = FoundingAbilities.cdKick();
        remaining[5] = t.blastCooldownLeft();
        total[5] = FoundingAbilities.cdBlast();
        renderBar(g, mc, width, height, active, YMIR_ICONS, YMIR_LABELS, null, remaining, total);
    }

    /** Kurucu emirleri; seçili titan varsa 5 (Titanlar) yanar. */
    private static void renderCommands(GuiGraphics g, Minecraft mc, int width, int y, boolean fortress) {
        int active = KurucuClient.guards() ? 6 : KurucuClient.selected() > 0 ? 4 : -1;
        int[] remaining = new int[9], total = new int[9];
        remaining[5] = KurucuClient.summonCooldownLeft();
        total[5] = 1200;
        renderBarAt(g, mc, width, y, active, COMMAND_ICONS, fortress ? COMMAND_LABELS_DEV : COMMAND_LABELS, null, remaining, total);
        String info = KurucuClient.selected() > 0 ? "§6✦ Kurucu emirleri §8» §a" + KurucuClient.selected() + " seçili titan"
                : "§6✦ Kurucu emirleri §8» §7" + KurucuClient.range() + " blok";
        g.drawCenteredString(mc.font, info, width / 2, y - 20, 0xFFFFFF);
    }

    /** Bedenin barı: yetenek ekranındaki yerleşime ve 0 tuşundaki sayfaya göre dizilir. */
    private static void renderBar(GuiGraphics g, Minecraft mc, int width, int height, int active, ResourceLocation[] icons,
                                  @Nullable String[] labels, @Nullable boolean[] lockedSlots, int[] remaining, int[] total) {
        int y = height - SLOT_SIZE - 4;
        ShifterTitan t = ShifterView.piloted();
        if (t == null) {
            renderBarAt(g, mc, width, y, active, icons, labels, lockedSlots, remaining, total);
            return;
        }
        AbilityLoadoutClient.Bar bar = AbilityLoadoutClient.remap(t, active, icons, labels, lockedSlots, remaining, total);
        renderBarAt(g, mc, width, y, bar.active(), bar.icons(), bar.labels(), bar.locked(), bar.remaining(), bar.total());
        renderPageSlot(g, mc, width, y);
    }

    /** 0 slotu: sayfa oku (1. sayfada →, 2. sayfada ←), solda sayfa numarası ve o sayfanın gücü. */
    private static void renderPageSlot(GuiGraphics g, Minecraft mc, int width, int y) {
        Font font = mc.font;
        int page = AbilityLoadoutClient.page();
        boolean usable = page == 1 || AbilityLoadoutClient.hasSecondPage();
        int slotX = (width - BAR_WIDTH) / 2 + 9 * SLOT_STEP;
        String keyName = ClientSetup.ABILITY_PAGE.getTranslatedKeyMessage().getString().toUpperCase();
        float labelW = font.width(keyName) * LABEL_SCALE;
        g.pose().pushPose();
        g.pose().translate(slotX + (SLOT_SIZE - labelW) / 2.0F, y - 9.0F * LABEL_SCALE - 2.0F, 0.0F);
        g.pose().scale(LABEL_SCALE, LABEL_SCALE, 1.0F);
        g.drawString(font, keyName, 0, 0, usable ? 0xCCCCCC : 0x666666, usable);
        g.pose().popPose();
        RenderSystem.enableBlend();
        float c = usable ? 1.0F : 0.5F;
        g.setColor(c, c, c, usable ? 1.0F : 0.4F);
        g.blit(SLOT, slotX, y, SLOT_SIZE, SLOT_SIZE, 0.0F, 0.0F, 48, 46, 48, 46);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        String arrow = page == 0 ? "→" : "←";
        g.pose().pushPose();
        g.pose().translate(slotX + 11.0F, y + 11.0F, 200.0F);
        g.pose().scale(1.5F, 1.5F, 1.0F);
        g.drawString(font, arrow, -font.width(arrow) / 2, -4, usable ? 0xFFD24A : 0x777777, true);
        g.pose().popPose();
        // Solda: sayfa numarası ve o sayfanın gücü
        TitanPowers.Power pw = AbilityLoadoutClient.pagePower(page);
        String name = pw == null ? "" : pw.label.replace(" Titanı", "").replace(" Titan", "");
        int left = (width - BAR_WIDTH) / 2 - 4;
        g.drawString(font, "§6" + (page + 1), left - font.width(String.valueOf(page + 1)), y + 3, 0xFFFFFF, true);
        if (!name.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(left, y + 13.0F, 0.0F);
            g.pose().scale(0.6F, 0.6F, 1.0F);
            g.drawString(font, name, -font.width(name), 0, 0xBBBBBB, true);
            g.pose().popPose();
        }
    }

    private static void renderBarAt(GuiGraphics g, Minecraft mc, int width, int y, int active, ResourceLocation[] icons,
                                    @Nullable String[] labels, @Nullable boolean[] lockedSlots, int[] remaining, int[] total) {
        renderBarAt(g, mc, width, y, active, icons, labels, lockedSlots, remaining, total, 0.65F);
    }

    /** labelMax: simgesi olmayan yuvadaki yazının en büyük ölçeği (yazı karakteri simgeler için büyük). */
    private static void renderBarAt(GuiGraphics g, Minecraft mc, int width, int y, int active, ResourceLocation[] icons,
                                    @Nullable String[] labels, @Nullable boolean[] lockedSlots, int[] remaining, int[] total, float labelMax) {
        Font font = mc.font;
        int startX = (width - BAR_WIDTH) / 2;
        for (int i = 0; i < 9; i++) {
            int slotX = startX + i * SLOT_STEP;
            boolean cooling = remaining[i] > 0 && total[i] > 0;
            boolean locked = lockedSlots != null && lockedSlots[i];
            // Tuş adı slotun üstünde
            KeyMapping key = ClientSetup.ABILITY_KEYS[i];
            String keyName = key.getTranslatedKeyMessage().getString().toUpperCase();
            float labelW = font.width(keyName) * LABEL_SCALE;
            float labelX = slotX + (SLOT_SIZE - labelW) / 2.0F, labelY = y - 9.0F * LABEL_SCALE - 2.0F;
            g.pose().pushPose();
            g.pose().translate(labelX, labelY, 0.0F);
            g.pose().scale(LABEL_SCALE, LABEL_SCALE, 1.0F);
            g.drawString(font, keyName, 0, 0, locked ? 0x666666 : 0xCCCCCC, !locked);
            g.pose().popPose();
            boolean dim = locked || cooling;
            float c = dim ? 0.5F : 1.0F, a = dim ? 0.4F : 1.0F;
            RenderSystem.enableBlend();
            g.setColor(c, c, c, a);
            g.blit(i == active ? SLOT_SELECTED : SLOT, slotX, y, SLOT_SIZE, SLOT_SIZE, 0.0F, 0.0F, 48, 46, 48, 46);
            ResourceLocation icon = icon(icons, i);
            if (icon != null) g.blit(icon, slotX + 3, y + 3, 16, 16, 0.0F, 0.0F, 32, 32, 32, 32);
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
            if (cooling) {
                String text = (remaining[i] + 19) / 20 + "s";
                g.pose().pushPose();
                g.pose().translate(slotX + 11.0F, y + 11.0F, 200.0F);
                g.pose().scale(1.2F, 1.2F, 1.0F);
                g.drawString(font, text, -font.width(text) / 2, -9 / 2, 0xFFFFFF, true);
                g.pose().popPose();
            }
            // DAoT drawCenteredScaledText: simgesi olmayan yuvanın yazısı
            String label = labels != null && i < labels.length ? labels[i] : null;
            if (label != null && icon == null) {
                int raw = font.width(label);
                float scale = Math.min(labelMax, 18.0F / raw);
                float tx = slotX + (SLOT_SIZE - raw * scale) / 2.0F, ty = y + (SLOT_SIZE - 9.0F * scale) / 2.0F;
                g.pose().pushPose();
                g.pose().translate(tx, ty, 0.0F);
                g.pose().scale(scale, scale, 1.0F);
                g.drawString(font, label, 0, 0, locked ? 0x555555 : 0xFFFFFF, !locked);
                g.pose().popPose();
            }
        }
    }

    @Nullable
    private static ResourceLocation icon(ResourceLocation[] icons, int i) {
        return i < icons.length ? icons[i] : null;
    }
}
