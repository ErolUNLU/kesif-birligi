package com.kesifbirligi;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Dokunulmaz emri. Kurucu yaparsa hiçbir titan (saf ya da kullanıcı) o kişiye saldıramaz, tutamaz, yiyemez, hasar veremez;
 * kraliyet kanı yaparsa sadece o kişinin emrindeki saf titanlar. Kişinin hem insan hali hem titan hali korunur.
 * Emirle kaldırılamaz, sadece admin panelinden.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class Dokunulmaz {
    public static final String TAG = "kb_dokunulmaz", ROYAL = "kb_dokunulmaz_r:";

    private Dokunulmaz() {
    }

    /** Korunan kişinin etiketleri: titan ise içindeki kişininki (köylü titanında saklanan köylününki). */
    static Set<String> tagsOf(@Nullable Entity e) {
        if (e == null) return Set.of();
        if (e instanceof ShifterTitan st) {
            if (st.isVillagerTitan()) return st.villagerTags();
            if (st.getShifter() != null && st.getServer() != null) {
                ServerPlayer p = st.getServer().getPlayerList().getPlayer(st.getShifter());
                return p != null ? p.getTags() : Set.of();
            }
            return Set.of();
        }
        if (e instanceof PureTitan pt) {
            if (pt.getHuman() != null && pt.getServer() != null) {
                ServerPlayer p = pt.getServer().getPlayerList().getPlayer(pt.getHuman());
                return p != null ? p.getTags() : Set.of();
            }
            return Set.of();
        }
        return e.getTags();
    }

    /** Kurucu'nun koruması: hiçbir titan dokunamaz. */
    public static boolean global(@Nullable Entity e) {
        return tagsOf(e).contains(TAG);
    }

    /** Vuran (ya da tutan) bir titansa ve kurban ondan korunuyorsa true. */
    public static boolean blocks(@Nullable Entity victim, @Nullable Entity attacker) {
        if (victim == null || attacker == null) return false;
        Entity a = attacker;
        // Titanın içindeki oyuncu (titan kullanıcısı ya da saf titan oyuncu) titan sayılır
        if (a instanceof Player p && a.getVehicle() instanceof ShifterTitan st && st.isShifter(p)) a = st;
        if (a instanceof Player p && Titans.inTitanForm(p) && p.getVehicle() != null) a = p.getVehicle();
        if (!(a instanceof ShifterTitan || a instanceof PureTitan)) return false;
        Set<String> tags = tagsOf(victim);
        if (tags.isEmpty()) return false;
        if (tags.contains(TAG)) return true;
        return a instanceof PureTitan pt && pt.getOwner() != null && tags.contains(ROYAL + pt.getOwner());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attacked(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (blocks(event.getEntity(), event.getSource().getEntity())) event.setCanceled(true);
    }

    /** Emir: baktığı oyuncu ya da köylü dokunulmaz olur (kurucu: herkese karşı, kraliyet: kendi titanlarına karşı). */
    public static void give(ServerPlayer giver, boolean founder) {
        LivingEntity target = Titans.lookTarget(giver, 64.0);
        if (target == null || !(target instanceof Player) && !Titans.isVillagerLike(target)) {
            giver.displayClientMessage(Component.literal("§c✖ Bir oyuncuya ya da köylüye bakmalısın."), true);
            return;
        }
        String tag = founder ? TAG : ROYAL + giver.getUUID();
        if (target.getTags().contains(tag) || founder && target.getTags().contains(TAG)) {
            giver.displayClientMessage(Component.literal("§7Zaten dokunulmaz."), true);
            return;
        }
        target.addTag(tag);
        if (target.level() instanceof ServerLevel sl) {
            DustParticleOptions gold = new DustParticleOptions(new Vector3f(1.0F, 0.82F, 0.3F), 1.4F);
            sl.sendParticles(gold, target.getX(), target.getY() + target.getBbHeight() + 0.3, target.getZ(), 30, 0.4, 0.15, 0.4, 0.0);
            sl.sendParticles(gold, target.getX(), target.getY() + 0.1, target.getZ(), 30, 0.5, 0.05, 0.5, 0.0);
            sl.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 12, 0.4, 0.6, 0.4, 0.02);
            sl.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 2.0F, 0.6F);
        }
        String who = target instanceof ServerPlayer sp ? Titans.rpName(sp.server, sp.getUUID()) : target.getName().getString();
        giver.displayClientMessage(Component.literal("§6✦ " + who + " artık dokunulmaz"
                + (founder ? " §7(hiçbir titan ona dokunamaz)" : " §7(titanların ona dokunamaz)")), true);
        if (target instanceof ServerPlayer sp) {
            sp.sendSystemMessage(Component.literal(founder ? "§6✦ Artık titanlar sana dokunamaz." : "§6✦ Artık "
                    + Titans.rpName(sp.server, giver.getUUID()) + "'in titanları sana dokunamaz."));
        }
    }

    /** Panel: dokunulmazlar listesi (çevrimiçi oyuncular ve yüklü köylüler). */
    public record Entry(UUID id, String name, String by) {}

    public static List<Entry> list(MinecraftServer server) {
        List<Entry> out = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (!(e instanceof LivingEntity l) || !seen.add(l.getUUID())) continue;
                String by = describe(server, l.getTags());
                if (by == null) continue;
                String name = l instanceof ServerPlayer sp ? Titans.rpName(server, sp.getUUID()) : l.getName().getString();
                out.add(new Entry(l.getUUID(), name, by));
            }
        }
        return out;
    }

    @Nullable
    private static String describe(MinecraftServer server, Set<String> tags) {
        List<String> parts = new ArrayList<>();
        if (tags.contains(TAG)) parts.add("Kurucu: herkese karşı");
        for (String t : tags) {
            if (!t.startsWith(ROYAL)) continue;
            try {
                parts.add(Titans.rpName(server, UUID.fromString(t.substring(ROYAL.length()))) + "'in titanlarına karşı");
            } catch (IllegalArgumentException ignored) {
            }
        }
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    /** Panel: bütün dokunulmazlık etiketlerini kaldırır. */
    public static boolean remove(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e == null) continue;
            boolean any = e.removeTag(TAG);
            for (String t : new ArrayList<>(e.getTags())) if (t.startsWith(ROYAL)) any |= e.removeTag(t);
            if (any && e instanceof ServerPlayer sp) sp.sendSystemMessage(Component.literal("§7Dokunulmazlığın kaldırıldı."));
            return any;
        }
        return false;
    }

    /** NBT'deki "Tags" listesini kümeye çevirir (köylü titanında saklanan köylü için). */
    static Set<String> readTags(net.minecraft.nbt.CompoundTag tag) {
        Set<String> out = new HashSet<>();
        ListTag list = tag.getList("Tags", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) out.add(list.getString(i));
        return out;
    }
}
