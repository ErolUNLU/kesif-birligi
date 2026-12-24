package com.kesifbirligi;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Yollar: kraliyet kanlı Kurucu emir çarkından girer, seçtiği oyuncuları ya da herkesi götürür. Herkes götürülünce Kurucu ve
 * seçtikleri dışında kimse yürüyemez ve yazamaz. Titanlar giremez: titandaki oyuncu titandan inip gider. Kurucu çıkınca,
 * oyundan çıkınca ya da ölünce herkes geldiği yere döner.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class Paths {
    public static final ResourceKey<Level> PATHS = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(KesifBirligi.MODID, "paths"));
    private static final String ORIGIN = "kb_paths_origin";
    private static final int CONFIRM_TICKS = 200;

    private static final class Session {
        final UUID founder;
        /** Yollar'a getirilen herkes (Kurucu hariç). */
        final Set<UUID> members = new HashSet<>();
        /** Yürüyüp yazabilenler (Kurucu'nun seçtikleri). */
        final Set<UUID> allowed = new HashSet<>();
        /** Donmuş oyuncuların yeri. */
        final Map<UUID, Vec3> anchors = new HashMap<>();

        Session(UUID founder) {
            this.founder = founder;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** Onay bekleyen seçim: oyuncu + emir -> son geçerli tik. */
    private static final Map<String, Long> CONFIRM = new HashMap<>();

    private Paths() {
    }

    public static boolean inPaths(Entity e) {
        return e.level().dimension() == PATHS;
    }

    private static boolean inPaths(ServerPlayer p) {
        return p.level().dimension() == PATHS;
    }

    @Nullable
    private static ServerLevel level(MinecraftServer server) {
        return server.getLevel(PATHS);
    }

    private static boolean able(ServerPlayer p) {
        if (!KurucuEmir.canCommand(p)) {
            p.displayClientMessage(Component.literal("§c✖ Ymir'in Konağı'na sadece kraliyet kanlı ya da uyanmış Kurucu girebilir."), true);
            return false;
        }
        return true;
    }

    /** 10 saniye içinde ikinci kez seçilince true. */
    private static boolean confirmed(ServerPlayer p, int id, String what) {
        String key = p.getUUID() + ":" + id;
        long now = p.server.getTickCount();
        Long until = CONFIRM.get(key);
        if (until != null && now <= until) {
            CONFIRM.remove(key);
            return true;
        }
        CONFIRM.put(key, now + CONFIRM_TICKS);
        p.displayClientMessage(Component.literal("§6✦ §f" + what + " §7için 10 saniye içinde bir kez daha seç."), true);
        return false;
    }

    @Nullable
    private static Session sessionOf(UUID player) {
        Session s = SESSIONS.get(player);
        if (s != null) return s;
        for (Session other : SESSIONS.values()) if (other.members.contains(player)) return other;
        return null;
    }

    // ---------- Emir çarkı ----------

    /** Çark 15: Yollar'a gir / çık (onaylı). */
    public static void toggle(ServerPlayer p) {
        if (!able(p)) return;
        boolean inside = inPaths(p);
        if (!confirmed(p, 15, inside ? "Ymir'in Konağı'ndan çıkmak" : "Ymir'in Konağı'na girmek")) return;
        if (inside) {
            end(p.server, p.getUUID(), true);
        } else {
            enter(p);
        }
    }

    /** Çark 17: herkesi götür (onaylı). Kurucu ve seçtikleri dışında kimse hareket edemez ve yazamaz. */
    public static void bringAll(ServerPlayer p) {
        if (!able(p)) return;
        if (!confirmed(p, 17, "Herkesi Ymir'in Konağı'na götürmek")) return;
        Session s = enter(p);
        if (s == null) return;
        int count = 0;
        for (ServerPlayer other : new ArrayList<>(p.server.getPlayerList().getPlayers())) {
            if (other == p || other.isSpectator()) continue;
            if (bring(s, other, false)) count++;
        }
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            other.sendSystemMessage(Component.literal("§6✦ §fKurucu herkesi Ymir'in Konağı'na çağırdı."));
        }
        p.displayClientMessage(Component.literal("§6✦ §f" + count + " oyuncu Ymir'in Konağı'na geldi."), true);
    }

    /** Çark 16: Yollar'a götür listesi. */
    public static void openList(ServerPlayer p) {
        if (!able(p)) return;
        Session s = SESSIONS.get(p.getUUID());
        List<Net.PathsEntry> entries = new ArrayList<>();
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            if (other == p || other.isSpectator()) continue;
            boolean member = s != null && s.members.contains(other.getUUID());
            boolean allowed = s != null && s.allowed.contains(other.getUUID());
            entries.add(new Net.PathsEntry(other.getUUID(), Titans.rpName(p.server, other.getUUID()), member, allowed));
        }
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.PathsList(entries));
    }

    /** Listeden seçilenler: Kurucu de girer (içeride değilse); zaten Yollar'daysa çözülür, yürüyüp yazabilir. */
    public static void bringSelected(@Nullable ServerPlayer p, List<UUID> ids) {
        if (p == null || !able(p) || ids.isEmpty()) return;
        Session s = enter(p);
        if (s == null) return;
        int count = 0;
        for (UUID id : ids) {
            ServerPlayer other = p.server.getPlayerList().getPlayer(id);
            if (other == null || other == p || other.isSpectator()) continue;
            if (bring(s, other, true)) count++;
        }
        p.displayClientMessage(Component.literal("§6✦ §f" + count + " oyuncu Ymir'in Konağı'nda seninle."), true);
    }

    // ---------- Giriş, getirme ----------

    @Nullable
    private static Session enter(ServerPlayer p) {
        ServerLevel paths = level(p.server);
        if (paths == null) {
            p.displayClientMessage(Component.literal("§c✖ Ymir'in Konağı boyutu yüklenemedi."), true);
            return null;
        }
        Session s = SESSIONS.computeIfAbsent(p.getUUID(), Session::new);
        if (inPaths(p)) return s;
        dismount(p);
        saveOrigin(p);
        Vec3 spot = spot(paths, 0, 0);
        p.teleportTo(paths, spot.x, spot.y, spot.z, p.getYRot(), p.getXRot());
        arrive(paths, spot);
        p.displayClientMessage(Component.literal("§6✦ §fYmir'in Konağı'ndasın. §7(Çıkmak için çarktan Konak: Gir/Çık)"), true);
        return s;
    }

    /** Bir oyuncuyu getirir; allowed ise yürüyüp yazabilir. */
    private static boolean bring(Session s, ServerPlayer other, boolean allowed) {
        if (Titans.inTitanForm(other) || other.getVehicle() instanceof PureTitan pt && pt.isHuman(other)) {
            sender(other.server, s).ifPresent(f -> f.displayClientMessage(
                    Component.literal("§c✖ " + Titans.rpName(other.server, other.getUUID()) + " saf titan halinde, Ymir'in Konağı'na giremez."), false));
            return false;
        }
        Session old = sessionOf(other.getUUID());
        if (old != null && old != s) return false; // başka bir Kurucu'nun yanında ya da kendisi Kurucu
        if (allowed) {
            s.allowed.add(other.getUUID());
            s.anchors.remove(other.getUUID());
        }
        if (s.members.contains(other.getUUID()) && inPaths(other)) {
            if (allowed) other.displayClientMessage(Component.literal("§6✦ §fKurucu seni seçti, artık hareket edip konuşabilirsin."), true);
            return true;
        }
        ServerLevel paths = level(other.server);
        if (paths == null) return false;
        dismount(other);
        if (!inPaths(other)) saveOrigin(other);
        s.members.add(other.getUUID());
        double a = other.getRandom().nextDouble() * Math.PI * 2.0;
        double r = 4.0 + other.getRandom().nextDouble() * 10.0;
        Vec3 spot = spot(paths, (int) Math.round(Math.cos(a) * r), (int) Math.round(Math.sin(a) * r));
        other.teleportTo(paths, spot.x, spot.y, spot.z, other.getYRot(), other.getXRot());
        arrive(paths, spot);
        if (!allowed) s.anchors.put(other.getUUID(), spot);
        other.displayClientMessage(Component.literal(allowed ? "§6✦ §fKurucu seni Ymir'in Konağı'na getirdi."
                : "§6✦ §fKurucu seni Ymir'in Konağı'na getirdi. §7Hareket edemez ve konuşamazsın."), true);
        return true;
    }

    private static java.util.Optional<ServerPlayer> sender(MinecraftServer server, Session s) {
        return java.util.Optional.ofNullable(server.getPlayerList().getPlayer(s.founder));
    }

    /** Titanlar giremez: titan kullanıcısı bedeninden iner (beden boş kalır), başka bir şeye binmişse de iner. */
    private static void dismount(ServerPlayer p) {
        if (p.getVehicle() != null) p.stopRiding();
        p.ejectPassengers();
    }

    private static Vec3 spot(ServerLevel paths, int x, int z) {
        paths.getChunk(x >> 4, z >> 4);
        int y = paths.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new Vec3(x + 0.5, Math.max(y, 65), z + 0.5);
    }

    private static void arrive(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1.0, at.z, 40, 0.4, 1.0, 0.4, 0.05);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5F, 0.6F);
    }

    // ---------- Dönüş ----------

    private static void saveOrigin(ServerPlayer p) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Dim", p.level().dimension().location().toString());
        tag.putDouble("X", p.getX());
        tag.putDouble("Y", p.getY());
        tag.putDouble("Z", p.getZ());
        tag.putFloat("Yaw", p.getYRot());
        tag.putFloat("Pitch", p.getXRot());
        persisted(p).put(ORIGIN, tag);
    }

    private static CompoundTag persisted(Player p) {
        CompoundTag data = p.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** Geldiği yere döner (kayıt yoksa dünyanın doğuş noktasına). */
    private static void sendBack(ServerPlayer p) {
        CompoundTag data = persisted(p);
        CompoundTag tag = data.getCompound(ORIGIN);
        data.remove(ORIGIN);
        if (!inPaths(p)) return;
        ServerLevel target = null;
        if (tag.contains("Dim")) {
            ResourceLocation dim = ResourceLocation.tryParse(tag.getString("Dim"));
            if (dim != null) target = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        }
        if (target == null || target.dimension() == PATHS) {
            ServerLevel overworld = p.server.overworld();
            BlockPos spawn = overworld.getSharedSpawnPos();
            p.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, p.getYRot(), p.getXRot());
            return;
        }
        p.teleportTo(target, tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"), tag.getFloat("Yaw"), tag.getFloat("Pitch"));
        p.fallDistance = 0.0F;
    }

    /** Kurucu çıktı, oyundan ayrıldı ya da öldü: herkes geldiği yere döner. */
    private static void end(MinecraftServer server, UUID founder, boolean founderBack) {
        Session s = SESSIONS.remove(founder);
        if (s != null) {
            for (UUID id : s.members) {
                ServerPlayer other = server.getPlayerList().getPlayer(id);
                if (other == null) continue;
                sendBack(other);
                other.displayClientMessage(Component.literal("§6✦ §fYmir'in Konağı'ndan döndün."), true);
            }
        }
        if (founderBack) {
            ServerPlayer p = server.getPlayerList().getPlayer(founder);
            if (p != null) {
                sendBack(p);
                p.displayClientMessage(Component.literal("§6✦ §fYmir'in Konağı'ndan çıktın."), true);
            }
        }
    }

    // ---------- Olaylar ----------

    public static boolean frozen(ServerPlayer p) {
        for (Session s : SESSIONS.values()) {
            if (s.anchors.containsKey(p.getUUID())) return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SESSIONS.isEmpty()) return;
        MinecraftServer server = event.getServer();
        for (Iterator<Session> it = SESSIONS.values().iterator(); it.hasNext(); ) {
            Session s = it.next();
            ServerPlayer founder = server.getPlayerList().getPlayer(s.founder);
            if (founder == null || !inPaths(founder)) {
                // Kurucu başka bir yoldan çıktı: herkes döner
                it.remove();
                for (UUID id : s.members) {
                    ServerPlayer other = server.getPlayerList().getPlayer(id);
                    if (other != null) sendBack(other);
                }
                if (founder != null) persisted(founder).remove(ORIGIN);
                continue;
            }
            for (Map.Entry<UUID, Vec3> e : s.anchors.entrySet()) {
                ServerPlayer other = server.getPlayerList().getPlayer(e.getKey());
                if (other == null || !inPaths(other)) continue;
                Vec3 at = e.getValue();
                if (other.getVehicle() != null) other.stopRiding();
                if (other.position().distanceToSqr(at) > 0.04) {
                    // Etrafa bakabilir ama yürüyemez
                    other.connection.teleport(at.x, at.y, at.z, 0.0F, 0.0F, EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
                }
                other.setDeltaMovement(Vec3.ZERO);
                other.fallDistance = 0.0F;
            }
        }
    }

    /** Yollar'da düşme hasarı yok. */
    @SubscribeEvent
    public static void fall(net.minecraftforge.event.entity.living.LivingFallEvent event) {
        if (inPaths(event.getEntity())) {
            event.setDistance(0.0F);
            event.setDamageMultiplier(0.0F);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void chat(ServerChatEvent event) {
        ServerPlayer p = event.getPlayer();
        if (p != null && frozen(p)) {
            event.setCanceled(true);
            p.displayClientMessage(Component.literal("§c✖ Ymir'in Konağı'ndasın, Kurucu seçmeden konuşamazsın."), true);
        }
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (SESSIONS.containsKey(p.getUUID())) {
            end(p.server, p.getUUID(), false);
            persisted(p).remove(ORIGIN);
        }
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.isEndConquered()) return;
        if (inPaths(p)) {
            sendBack(p);
        } else {
            persisted(p).remove(ORIGIN);
        }
        Session s = sessionOf(p.getUUID());
        if (s != null && !s.founder.equals(p.getUUID())) {
            s.members.remove(p.getUUID());
            s.allowed.remove(p.getUUID());
            s.anchors.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CONFIRM.keySet().removeIf(k -> k.startsWith(p.getUUID().toString()));
        if (SESSIONS.containsKey(p.getUUID())) {
            end(p.server, p.getUUID(), true);
            return;
        }
        Session s = sessionOf(p.getUUID());
        if (s != null) {
            s.members.remove(p.getUUID());
            s.allowed.remove(p.getUUID());
            s.anchors.remove(p.getUUID());
        }
    }

    /** Yollar'dayken oyundan çıkan, girince geldiği yere döner. */
    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && inPaths(p) && sessionOf(p.getUUID()) == null) sendBack(p);
    }

    /** Boyut değiştiren (komutla vb.) üye listeden düşer. */
    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getFrom() != PATHS) return;
        Session s = sessionOf(p.getUUID());
        if (s != null && !s.founder.equals(p.getUUID())) {
            s.members.remove(p.getUUID());
            s.allowed.remove(p.getUUID());
            s.anchors.remove(p.getUUID());
            persisted(p).remove(ORIGIN);
        }
    }
}
