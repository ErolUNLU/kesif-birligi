package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Titan gücü taşıyan köylünün titanı. Ölümcül hasarda (izni varsa) kendi titanına dönüşür; dönüşüm etrafa hiç zarar vermez.
 * Köylü ensede saklanır (bütün kaydıyla). Kendi başına saldırana karşılık verir; panelden emir alır, admin içine girip oynayabilir,
 * Kurucu emirleri de işler. Ayarlar (dönüşme izni, taraf, kendiliğinden dönme, dayanıklılık) burada saklanır.
 */
public final class KoyluTitan extends SavedData {
    /** Dönüşme izni: 0 kendi kendine, 1 sadece emirle, 2 hiç. Taraf: 0 tarafsız, 1 dost, 2 düşman. */
    public static final int AUTO = 0, ORDER_ONLY = 1, NEVER = 2;
    public static final int NEUTRAL = 0, FRIEND = 1, HOSTILE = 2;
    /** Panel emirleri. */
    public static final int O_FREE = 0, O_FOLLOW = 1, O_STAY = 2, O_GOTO = 3, O_ATTACK = 4;

    public static final class Settings {
        public int mode = AUTO, side = NEUTRAL;
        public boolean autoRevert = true;
        float stamina = -1.0F;
        long staminaAt, exhaustedUntil;
        /** Kontrol ederken kullanılan yetenek yerleşimi (K menüsünden değiştirilir; boş: varsayılan). */
        public int[] slots = new int[0];
        /** Dövüş zorluğu: 0 kolay, 1 normal, 2 zor. */
        public int difficulty = 1;
    }

    private final Map<UUID, Settings> map = new HashMap<>();

    public static KoyluTitan get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(KoyluTitan::load, KoyluTitan::new, "kesif_birligi_koylu_titan");
    }

    public static Settings settings(MinecraftServer server, UUID id) {
        return get(server).map.computeIfAbsent(id, u -> new Settings());
    }

    private static KoyluTitan load(CompoundTag tag) {
        KoyluTitan data = new KoyluTitan();
        ListTag list = tag.getList("Villagers", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompound(i);
            Settings s = new Settings();
            s.mode = e.getInt("Mode");
            s.side = e.getInt("Side");
            s.autoRevert = !e.getBoolean("NoRevert");
            s.stamina = e.contains("Stamina") ? e.getFloat("Stamina") : -1.0F;
            s.staminaAt = e.getLong("StaminaAt");
            s.exhaustedUntil = e.getLong("Exhausted");
            s.slots = e.getIntArray("Slots");
            s.difficulty = e.contains("Difficulty") ? e.getInt("Difficulty") : 1;
            data.map.put(e.getUUID("Id"), s);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Settings> en : map.entrySet()) {
            CompoundTag e = new CompoundTag();
            Settings s = en.getValue();
            e.putUUID("Id", en.getKey());
            e.putInt("Mode", s.mode);
            e.putInt("Side", s.side);
            e.putBoolean("NoRevert", !s.autoRevert);
            e.putFloat("Stamina", s.stamina);
            e.putLong("StaminaAt", s.staminaAt);
            e.putLong("Exhausted", s.exhaustedUntil);
            e.putIntArray("Slots", s.slots);
            e.putInt("Difficulty", s.difficulty);
            list.add(e);
        }
        tag.put("Villagers", list);
        return tag;
    }

    // ---------- Dayanıklılık ----------

    /** Köylünün bedeni (ilk bedeni olan gücü). */
    @Nullable
    public static TitanPowers.Power body(MinecraftServer server, UUID id) {
        for (TitanPowers.Power p : Titans.powersOf(server, id)) if (Titans.hasBody(p)) return p;
        return null;
    }

    public static float maxStamina(@Nullable TitanPowers.Power body) {
        if (body == null) return KbConfig.f(KbConfig.ST_SALDIRI);
        return switch (body) {
            case ZIRHLI -> KbConfig.f(KbConfig.ST_ZIRHLI);
            case SAVAS_CEKICI -> KbConfig.f(KbConfig.ST_SAVAS);
            case CENE -> KbConfig.f(KbConfig.ST_CENE);
            case YUK -> KbConfig.f(KbConfig.ST_YUK);
            case KURUCU -> KbConfig.f(KbConfig.ST_KURUCU);
            case DISI -> KbConfig.f(KbConfig.ST_DISI);
            default -> KbConfig.f(KbConfig.ST_SALDIRI);
        };
    }

    /** İnsan halindeki köylünün dayanıklılığı (zamanla dolar). */
    public static float stamina(MinecraftServer server, UUID id) {
        Settings s = settings(server, id);
        float max = maxStamina(body(server, id));
        if (s.stamina < 0.0F) return max;
        long now = server.overworld().getGameTime();
        return Math.min(max, s.stamina + KbConfig.f(KbConfig.ST_REGEN) / 20.0F * Math.max(0L, now - s.staminaAt));
    }

    public static void setStamina(MinecraftServer server, UUID id, float value) {
        Settings s = settings(server, id);
        s.stamina = Math.max(0.0F, Math.min(maxStamina(body(server, id)), value));
        s.staminaAt = server.overworld().getGameTime();
        get(server).setDirty();
    }

    // ---------- Dönüşüm ----------

    /** Titana dönüşmüş köylünün bedeni (yüklüyse). */
    @Nullable
    public static ShifterTitan titanOf(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (e instanceof ShifterTitan st && st.isVillagerTitan() && id.equals(st.getShifter())) return st;
            }
        }
        return null;
    }

    /** Gücü olan köylüye son vuran ve zamanı (dönüşünce ilk hedef olur). */
    private static final Map<UUID, UUID> RECENT = new HashMap<>();
    private static final Map<UUID, Integer> RECENT_AT = new HashMap<>();
    private static final int RECENT_TICKS = 600;

    /** Köylüye vuruldu (Titans hasar olayı): saldıran hatırlanır, titandaysa titanı. */
    static void recordHit(LivingEntity v, @Nullable Entity attacker) {
        if (!(attacker instanceof LivingEntity la) || attacker == v || v.getServer() == null) return;
        LivingEntity who = KoyluZeka.resolve(la);
        RECENT.put(v.getUUID(), who.getUUID());
        RECENT_AT.put(v.getUUID(), v.getServer().getTickCount());
        if (RECENT.size() > 64) {
            int now = v.getServer().getTickCount();
            RECENT_AT.entrySet().removeIf(e -> now - e.getValue() > RECENT_TICKS);
            RECENT.keySet().retainAll(RECENT_AT.keySet());
        }
    }

    /** Son 30 saniyede bu köylüye vuran (yoksa null). */
    @Nullable
    public static UUID recentAttacker(LivingEntity v) {
        Integer at = RECENT_AT.remove(v.getUUID());
        UUID who = RECENT.remove(v.getUUID());
        if (at == null || who == null || v.getServer() == null || v.getServer().getTickCount() - at > RECENT_TICKS) return null;
        return who;
    }

    /** Ölümcül hasar: izni ve dayanıklılığı varsa ölmez, titana dönüşür. */
    public static boolean tryAutoShift(LivingEntity v) {
        MinecraftServer server = v.getServer();
        if (server == null || settings(server, v.getUUID()).mode != AUTO) return false;
        return shift(v, null);
    }

    /** Köylüyü kendi titanına dönüştürür. by: paneldeki admin (mesaj için), null: kendiliğinden. */
    public static boolean shift(LivingEntity v, @Nullable ServerPlayer by) {
        MinecraftServer server = v.getServer();
        if (server == null || !(v.level() instanceof ServerLevel level)) return false;
        UUID id = v.getUUID();
        Settings s = settings(server, id);
        TitanPowers.Power body = body(server, id);
        String fail = null;
        if (body == null) fail = "Bu köylünün titan bedeni olan bir gücü yok.";
        else if (s.mode == NEVER) fail = "Bu köylü hiç dönüşmeyecek şekilde ayarlı.";
        else if (Paths.inPaths(v)) fail = "Ymir'in Konağı'nda dönüşülemez.";
        else if (level.getGameTime() < s.exhaustedUntil) fail = "Köylü yorgun, şu an dönüşemez.";
        else if (stamina(server, id) < maxStamina(body) * ShiftEffect.cost(List.of(body))) fail = "Dayanıklılığı yetmiyor.";
        if (fail != null) {
            if (by != null) by.displayClientMessage(Component.literal("§c✖ " + fail), true);
            return false;
        }
        float stamina = stamina(server, id) - maxStamina(body) * ShiftEffect.cost(List.of(body));
        // Bir titanın elinde ya da ağzındaysa önce kurtulur
        if (v.getVehicle() instanceof PureTitan carrier) {
            carrier.allowDismount = true;
            v.stopRiding();
            carrier.allowDismount = false;
        } else if (v.isPassenger()) {
            v.stopRiding();
        }
        EntityType<? extends ShifterTitan> type = switch (body) {
            case SALDIRI -> KesifBirligi.ATTACK_TITAN.get();
            case ZIRHLI -> KesifBirligi.ARMORED_TITAN.get();
            case DISI -> KesifBirligi.FEMALE_TITAN.get();
            case CENE -> KesifBirligi.JAW_TITAN.get();
            case YUK -> KesifBirligi.CART_TITAN.get();
            case SAVAS_CEKICI -> KesifBirligi.WARHAMMER_TITAN.get();
            default -> KesifBirligi.FOUNDING_TITAN.get();
        };
        ShifterTitan titan = type.create(level);
        if (titan == null) return false;
        float yaw = v.getYRot();
        titan.moveTo(v.getX(), v.getY(), v.getZ(), yaw, 0.0F);
        titan.yBodyRot = yaw;
        titan.setYHeadRot(yaw);
        titan.setTransformTicks(80);
        if (titan instanceof JawTitan jaw) jaw.setVariant(JawTitan.variantOf(v));
        if (titan instanceof ZirhliTitan armored) armored.setVariant(ZirhliTitan.variantOf(v));
        if (titan instanceof KurucuTitan founding) founding.setAttackVariant(KurucuTitan.friedaOf(v));
        else if (titan instanceof SaldiriTitan attack && !(titan instanceof DisiTitan)) attack.setAttackVariant(SaldiriTitan.variantOf(v));
        boolean cocoon = false;
        if (titan instanceof SavasCekiciTitan wh) {
            // Panelden ense seçildiyse köylü ensede durur; varsayılan koza (oyuncudaki gibi)
            boolean nape = v.getTags().contains(SavasCekiciTitan.NAPE_TAG);
            wh.setCrossFlag(ShifterTitan.FOUNDING_BODY, nape);
            wh.setVariant(SavasCekiciTitan.variantOf(v));
            cocoon = !nape;
        }
        // Zararsız dönüşüm: sadece görüntü olan şimşek, buhar ve ses
        ShiftBoltClient.strike(level, v.getX(), v.getY(), v.getZ());
        Titans.distantShiftSound(level, v.getX(), v.getY() + 3.0, v.getZ());
        level.playSound(null, v.getX(), v.getY(), v.getZ(), Titans.sound("titan.shift"), net.minecraft.sounds.SoundSource.HOSTILE, 8.0F, 1.0F);
        level.addFreshEntity(titan);
        if (cocoon && titan instanceof SavasCekiciTitan wh) wh.spawnCrystal(level, v.position(), v.getUUID());
        titan.enterVillager(v, stamina);
        if (by != null) by.displayClientMessage(Component.literal("§a✔ " + titan.villagerName() + " titana dönüştü."), true);
        return true;
    }

    /** Titan halinden çıktı: dayanıklılığı ve yorgunluğu saklanır. */
    static void released(MinecraftServer server, UUID id, float stamina, boolean exhausted) {
        Settings s = settings(server, id);
        s.stamina = Math.max(0.0F, stamina);
        s.staminaAt = server.overworld().getGameTime();
        if (exhausted) s.exhaustedUntil = server.overworld().getGameTime() + KbConfig.ticks(KbConfig.VILLAGER_EXHAUST);
        get(server).setDirty();
    }

    // ---------- Panel ----------

    public static final int A_SHIFT = 0, A_REVERT = 1, A_REVERT_IN = 2, A_MODE = 3, A_SIDE = 4, A_AUTOREVERT = 5, A_FILL = 6, A_EMPTY = 7,
            A_ORDER = 8, A_ABILITY = 9, A_PUPPET = 10, A_DIFFICULTY = 11, A_HARDENING = 12;

    /** Panel için köylünün sertleşmesi: 0 yok, 1 açık (Zırh İksiri yerine panelden), 2 doğuştan (Savaş Çekici). */
    static int hardeningState(MinecraftServer server, UUID id) {
        if (Titans.powersOf(server, id).contains(TitanPowers.Power.SAVAS_CEKICI)) return 2;
        ShifterTitan titan = titanOf(server, id);
        if (titan != null) return titan.villagerTags().contains(JawTitan.HARDENING_TAG) ? 1 : 0;
        Entity v = find(server, id);
        return v != null && v.getTags().contains(JawTitan.HARDENING_TAG) ? 1 : 0;
    }

    public static void panel(ServerPlayer admin, UUID id, int action, int param) {
        MinecraftServer server = admin.server;
        Settings s = settings(server, id);
        ShifterTitan titan = titanOf(server, id);
        switch (action) {
            case A_SHIFT -> {
                if (titan != null) {
                    admin.displayClientMessage(Component.literal("§7Zaten titan halinde."), true);
                    return;
                }
                Entity v = find(server, id);
                if (!(v instanceof LivingEntity l)) {
                    admin.displayClientMessage(Component.literal("§c✖ Köylü yüklü değil (uzakta)."), true);
                    return;
                }
                shift(l, admin);
            }
            case A_REVERT -> {
                if (titan != null) titan.releaseVillager(false);
            }
            case A_REVERT_IN -> {
                if (titan != null) {
                    titan.scheduleRevert(param * 20);
                    admin.displayClientMessage(Component.literal("§a✔ " + param + " saniye sonra titandan inecek."), true);
                }
            }
            case A_MODE -> s.mode = (s.mode + 1) % 3;
            case A_SIDE -> s.side = (s.side + 1) % 3;
            case A_AUTOREVERT -> s.autoRevert = !s.autoRevert;
            case A_DIFFICULTY -> s.difficulty = (s.difficulty + 1) % 3;
            case A_HARDENING -> {
                int state = hardeningState(server, id);
                if (state == 2) {
                    admin.displayClientMessage(Component.literal("§7Bu köylünün sertleşmesi doğuştan (Savaş Çekici)."), true);
                    return;
                }
                boolean on = state == 0;
                if (titan != null) {
                    titan.setVillagerTag(JawTitan.HARDENING_TAG, on);
                } else {
                    Entity v = find(server, id);
                    if (v == null) {
                        admin.displayClientMessage(Component.literal("§c✖ Köylü yüklü değil (uzakta)."), true);
                        return;
                    }
                    if (on) v.addTag(JawTitan.HARDENING_TAG);
                    else v.removeTag(JawTitan.HARDENING_TAG);
                }
                admin.displayClientMessage(Component.literal(on ? "§a✔ Sertleşme açıldı." : "§7Sertleşme kapandı."), true);
            }
            case A_FILL, A_EMPTY -> {
                float value = action == A_FILL ? maxStamina(body(server, id)) : 0.0F;
                if (titan != null) titan.setVillagerStamina(value);
                else setStamina(server, id, value);
            }
            case A_ORDER -> {
                if (titan == null) {
                    admin.displayClientMessage(Component.literal("§c✖ Köylü titan halinde değil."), true);
                    return;
                }
                if (param == O_GOTO) {
                    HitResult hit = admin.pick(128.0, 1.0F, false);
                    if (hit.getType() != HitResult.Type.BLOCK) {
                        admin.displayClientMessage(Component.literal("§c✖ Gidilecek bir yere bakmalısın."), true);
                        return;
                    }
                    titan.setVillagerOrder(O_GOTO, hit.getLocation(), null);
                } else if (param == O_ATTACK) {
                    LivingEntity target = Titans.lookTarget(admin, 128.0);
                    if (target == null || target == titan) {
                        admin.displayClientMessage(Component.literal("§c✖ Saldırılacak bir hedefe bakmalısın."), true);
                        return;
                    }
                    titan.setVillagerOrder(O_ATTACK, null, target.getUUID());
                } else if (param == O_FOLLOW) {
                    titan.setVillagerOrder(O_FOLLOW, null, admin.getUUID());
                } else {
                    titan.setVillagerOrder(param, null, null);
                }
                admin.displayClientMessage(Component.literal("§a✔ Emir verildi: " + orderName(param)), true);
            }
            case A_ABILITY -> {
                if (titan != null) titan.villagerAbility(param);
            }
            case A_PUPPET -> {
                if (titan == null) {
                    admin.displayClientMessage(Component.literal("§c✖ Köylü titan halinde değil."), true);
                    return;
                }
                titan.startPuppet(admin);
            }
            default -> {
            }
        }
        get(server).setDirty();
    }

    public static String orderName(int order) {
        return switch (order) {
            case O_FOLLOW -> "Takip et";
            case O_STAY -> "Bekle";
            case O_GOTO -> "Şuraya git";
            case O_ATTACK -> "Saldır";
            default -> "Serbest";
        };
    }

    @Nullable
    static Entity find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e != null) return e;
        }
        return null;
    }

    /** Hedefin önündeki nokta (yardımcı). */
    static Vec3 flat(Vec3 v) {
        return new Vec3(v.x, 0.0, v.z);
    }
}
