package com.kesifbirligi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Köylü Mührü (sadece MCA köylüleri): işaretlenen köylüye üç kısıt konur.
 * Evlenemez: başka bir köylüyle evlenirse evlilik hemen geri alınır (MCA'ya dışarıdan, yansımayla dokunur;
 * MCA'nın yapısı değişirse sadece bu kısıt kendini kapatır). Meslek alamaz: mesleği her saniye düşer.
 * Eller boş: eline konan her şey (kalkan, silah, yas çiçeği) kaldırılır.
 * Büyümesin: çocuk köylünün yaşı donar; sadece kendiliğinden yavaş büyüme geri alınır, düzenleyici ya da komutla
 * bir anda yapılan yaş değişikliği yeni donmuş yaş olarak kabul edilir.
 * Sadece işaretli ve yüklü köylülere bakılır.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class VillagerSeal {
    private VillagerSeal() {}

    public static final int NO_MARRIAGE = 1, NO_JOB = 2, EMPTY_HANDS = 4, NO_GROWTH = 8;
    private static final String TAG = "kb_seal", FLAGS = "Flags", KEEP_PARTNER = "KeepPartner", AGE = "Age";
    /** 5 tikte bundan fazla büyüdüyse kasıtlı değişiklik sayılır (kendiliğinden büyüme tik başına 1). */
    private static final int NATURAL_STEP = 100;

    /** Yüklü işaretli köylüler. */
    private static final Map<UUID, LivingEntity> MARKED = new ConcurrentHashMap<>();
    private static boolean marriageBroken;

    public static int flags(Entity e) {
        return e.getPersistentData().getCompound(TAG).getInt(FLAGS);
    }

    // ---------- Eşyayla sağ tık ----------

    /** MCA kendi panelini açmadan önce yakalar. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getItemStack().getItem() instanceof VillagerSealItem)) return;
        if (!Titans.isMcaVillager(event.getTarget())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Entity v = event.getTarget();
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.SealOpen(v.getId(), v.getDisplayName().getString(), flags(v)));
    }

    /** Panelden gelen ayar. */
    public static void apply(@Nullable ServerPlayer p, int entityId, int flags) {
        if (p == null || !(p.getMainHandItem().getItem() instanceof VillagerSealItem || p.getOffhandItem().getItem() instanceof VillagerSealItem)) return;
        Entity e = p.serverLevel().getEntity(entityId);
        if (!(e instanceof LivingEntity v) || !Titans.isMcaVillager(v) || p.distanceToSqr(v) > 12.0 * 12.0) return;
        flags &= NO_MARRIAGE | NO_JOB | EMPTY_HANDS | NO_GROWTH;
        CompoundTag tag = v.getPersistentData().getCompound(TAG);
        int old = tag.getInt(FLAGS);
        tag.putInt(FLAGS, flags);
        // Mühürlenmeden önceki evliliğe dokunulmaz
        if ((flags & NO_MARRIAGE) != 0 && (old & NO_MARRIAGE) == 0) {
            UUID partner = currentVillagerPartner(v);
            if (partner != null) tag.putUUID(KEEP_PARTNER, partner);
            else tag.remove(KEEP_PARTNER);
        }
        if ((flags & NO_MARRIAGE) == 0) tag.remove(KEEP_PARTNER);
        if ((flags & NO_GROWTH) != 0 && (old & NO_GROWTH) == 0 && v instanceof AgeableMob a) tag.putInt(AGE, a.getAge());
        if ((flags & NO_GROWTH) == 0) tag.remove(AGE);
        if (flags == 0) v.getPersistentData().remove(TAG);
        else v.getPersistentData().put(TAG, tag);
        if (flags != 0) MARKED.put(v.getUUID(), v);
        else MARKED.remove(v.getUUID());
        enforce(v, flags, true);
        p.displayClientMessage(Component.literal("§a✔ " + v.getDisplayName().getString() + " için kısıtlar kaydedildi."), true);
    }

    // ---------- Takip ----------

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity v)) return;
        if (flags(v) != 0 && Titans.isMcaVillager(v)) MARKED.put(v.getUUID(), v);
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) MARKED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || MARKED.isEmpty()) return;
        int t = event.getServer().getTickCount();
        if (t % 5 != 0) return;
        boolean full = t % 20 == 0;
        MARKED.values().removeIf(v -> {
            if (v.isRemoved() || !v.isAlive()) return true;
            int f = flags(v);
            if (f == 0) return true;
            enforce(v, f, full);
            return false;
        });
    }

    private static void enforce(LivingEntity v, int f, boolean full) {
        if ((f & EMPTY_HANDS) != 0) {
            // Eldekiler MCA'nın kendi verdiği eşyalar ya da envanterdekinin aynısı; envanter etkilenmez
            if (!v.getMainHandItem().isEmpty()) v.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            if (!v.getOffhandItem().isEmpty()) v.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        if ((f & NO_GROWTH) != 0 && v instanceof AgeableMob a) freezeAge(v, a);
        if (!full) return;
        if ((f & NO_JOB) != 0 && v instanceof Villager villager) {
            if (villager.getVillagerData().getProfession() != VillagerProfession.NONE) {
                villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.NONE));
                villager.setVillagerXp(0);
                villager.setOffers(new MerchantOffers());
            }
            if (villager.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE)) villager.releasePoi(MemoryModuleType.JOB_SITE);
            villager.getBrain().eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
        }
        if ((f & NO_MARRIAGE) != 0) undoMarriage(v);
    }

    private static void freezeAge(LivingEntity v, AgeableMob a) {
        CompoundTag tag = v.getPersistentData().getCompound(TAG);
        int cur = a.getAge();
        if (!tag.contains(AGE)) {
            tag.putInt(AGE, cur);
            return;
        }
        int keep = tag.getInt(AGE);
        if (cur == keep) return;
        // Çocukken biraz büyüdüyse geri al; büyük sıçrama ya da küçülme düzenleyiciden gelir, yeni yaş olur
        if (keep < 0 && cur > keep && cur - keep <= NATURAL_STEP) a.setAge(keep);
        else tag.putInt(AGE, cur);
    }

    // ---------- Evlilik (MCA, yansımayla) ----------

    @Nullable
    private static Object relationships(Entity v) throws ReflectiveOperationException {
        return v.getClass().getMethod("getRelationships").invoke(v);
    }

    @Nullable
    private static Method method(Object o, String name, int params) {
        for (Method m : o.getClass().getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == params) return m;
        }
        return null;
    }

    /** Köylü başka bir köylüyle evliyse eşinin UUID'si. */
    @Nullable
    private static UUID currentVillagerPartner(Entity v) {
        if (marriageBroken) return null;
        try {
            Object rel = relationships(v);
            if (rel == null) return null;
            Object state = method(rel, "getRelationshipState", 0).invoke(rel);
            if (state == null || !"MARRIED_TO_VILLAGER".equals(((Enum<?>) state).name())) return null;
            Object partner = method(rel, "getPartnerUUID", 0).invoke(rel);
            return partner instanceof java.util.Optional<?> opt && opt.orElse(null) instanceof UUID id ? id : null;
        } catch (Throwable ex) {
            disableMarriage(ex);
            return null;
        }
    }

    /** Mühürden sonra bir köylüyle evlendiyse ikisini de bekâr yapar. */
    private static void undoMarriage(LivingEntity v) {
        if (marriageBroken) return;
        UUID partner = currentVillagerPartner(v);
        if (partner == null) return;
        CompoundTag tag = v.getPersistentData().getCompound(TAG);
        if (tag.hasUUID(KEEP_PARTNER) && partner.equals(tag.getUUID(KEEP_PARTNER))) return;
        try {
            single(v);
            if (v.level() instanceof ServerLevel sl) {
                Entity mate = sl.getEntity(partner);
                if (mate != null) single(mate);
            }
        } catch (Throwable ex) {
            disableMarriage(ex);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void single(Entity e) throws ReflectiveOperationException {
        Object rel = relationships(e);
        if (rel == null) return;
        Method end = method(rel, "endRelationShip", 1);
        if (end == null) throw new NoSuchMethodException("endRelationShip");
        Class<?> type = end.getParameterTypes()[0];
        end.invoke(rel, Enum.valueOf((Class) type, "SINGLE"));
    }

    private static void disableMarriage(Throwable ex) {
        if (marriageBroken) return;
        marriageBroken = true;
        com.mojang.logging.LogUtils.getLogger().warn("[Köylü Mührü] MCA evlilik yapısı tanınmadı, 'Evlenemez' kısıtı kapatıldı: {}", ex.toString());
    }
}
