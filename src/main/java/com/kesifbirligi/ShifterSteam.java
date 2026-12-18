package com.kesifbirligi;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DAoT NapeSmokeHelper + DismountSmokeHelper:
 * - Enseden çıkınca buhar püfü, çıkış duruşunda ensenin iki yanından buhar akışı ve arkada buhar izi, 1,5 saniyede bir gaz
 *   sesi; tamamen inince bu buhar 50 saniye daha sürer.
 * - Dönüşünce titan bedeninden 10 saniye tıslama; titandan tamamen inen oyuncu 5 blok uzaklaşınca 10 saniye üstünden duman
 *   tüter.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class ShifterSteam {
    private static final int POST_DISMOUNT_TICKS = 1000, SOUND_INTERVAL = 30, SIDE_STREAM_TICKS = 100;
    private static final int SMOKE_TICKS = 200, SMOKE_SOUND_INTERVAL = 10, MAX_PENDING_TICKS = 600;
    private static final Map<Integer, Integer> POST_DISMOUNT = new ConcurrentHashMap<>();
    private static final Map<Integer, Integer> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> PLAYER_SMOKE = new ConcurrentHashMap<>();
    private static final Map<Integer, Integer> BODY_SMOKE = new ConcurrentHashMap<>();

    private record Pending(double x, double y, double z, int armedAt) {}

    private ShifterSteam() {
    }

    // ---- Ense buharı (NapeSmokeHelper) ----

    /** Her sunucu tikinde titandan çağrılır. */
    public static void tickNape(ShifterTitan titan, Vec3 nape, boolean dismounting) {
        if (!(titan.level() instanceof ServerLevel level)) return;
        int id = titan.getId();
        boolean post = POST_DISMOUNT.containsKey(id);
        if (!dismounting && !post) {
            ACTIVE.remove(id);
            return;
        }
        int elapsed = ACTIVE.getOrDefault(id, 0);
        ACTIVE.put(id, elapsed + 1);
        boolean sideStreams = elapsed < SIDE_STREAM_TICKS;
        if (post) {
            int remaining = POST_DISMOUNT.get(id);
            if (remaining <= 0) {
                POST_DISMOUNT.remove(id);
                return;
            }
            POST_DISMOUNT.put(id, remaining - 1);
        }
        double x = nape.x, y = nape.y + titan.napeSteamLift(), z = nape.z;
        float yawRad = (float) Math.toRadians(titan.getYRot());
        double rightX = Math.cos(yawRad), rightZ = Math.sin(yawRad);
        double forwardX = -Math.sin(yawRad), forwardZ = Math.cos(yawRad);
        double side = 0.9, speed = 0.18;
        if (sideStreams) {
            level.sendParticles(KesifBirligi.NAPE_STEAM.get(), x + rightX * side, y, z + rightZ * side, 0, rightX * speed, 0.0, rightZ * speed, 1.0);
            level.sendParticles(KesifBirligi.NAPE_STEAM.get(), x - rightX * side, y, z - rightZ * side, 0, -rightX * speed, 0.0, -rightZ * speed, 1.0);
        }
        double behindX = x - forwardX * 0.5, behindZ = z - forwardZ * 0.5;
        for (int i = 0; i < 3; i++) {
            double r = Math.sqrt(titan.getRandom().nextDouble()) * 1.5;
            double a = titan.getRandom().nextDouble() * Math.PI * 2.0;
            level.sendParticles(KesifBirligi.SHIFTER_TRAIL.get(), behindX + Math.cos(a) * r, y, behindZ + Math.sin(a) * r, 1, 0.05, 0.05, 0.05, 0.01);
        }
        if (titan.tickCount % SOUND_INTERVAL == 0) {
            level.playSound(null, x, y, z, Titans.sound("odm.gas_boost"), SoundSource.HOSTILE, 0.6F, 1.2F);
        }
    }

    /** Enseden çıkış başladı: buhar püfü. */
    public static void dismountStart(ShifterTitan titan, Vec3 nape) {
        if (!(titan.level() instanceof ServerLevel level)) return;
        level.sendParticles(KesifBirligi.NAPE_STEAM.get(), nape.x, nape.y, nape.z, 120, 1.2, 0.8, 1.2, 0.04);
        level.playSound(null, nape.x, nape.y, nape.z, Titans.sound("shifter.steam_poof"), SoundSource.HOSTILE, 1.5F, 1.0F);
    }

    /** Titandan tamamen inildi: ense buharı 50 saniye daha sürer; oyuncunun dumanı uzaklaşınca başlar. */
    public static void fullDismount(ShifterTitan titan, ServerPlayer player) {
        POST_DISMOUNT.put(titan.getId(), POST_DISMOUNT_TICKS);
        PENDING.put(player.getUUID(), new Pending(player.getX(), player.getY(), player.getZ(), player.server.getTickCount()));
    }

    /** Dönüşüm: beden 10 saniye tıslar, oyuncunun bekleyen dumanı iptal olur. */
    public static void shifterSpawn(ShifterTitan titan, ServerPlayer player) {
        BODY_SMOKE.put(titan.getId(), SMOKE_TICKS);
        PENDING.remove(player.getUUID());
    }

    public static void cleanup(int id) {
        POST_DISMOUNT.remove(id);
        ACTIVE.remove(id);
        BODY_SMOKE.remove(id);
    }

    // ---- İniş dumanı (DismountSmokeHelper) ----

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        int now = server.getTickCount();
        if (!PENDING.isEmpty()) {
            Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Pending> e = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                Pending pd = e.getValue();
                if (p == null || !p.isAlive() || now - pd.armedAt() > MAX_PENDING_TICKS) {
                    it.remove();
                    continue;
                }
                if (p.distanceToSqr(pd.x(), pd.y(), pd.z()) < 25.0) continue;
                PLAYER_SMOKE.put(e.getKey(), SMOKE_TICKS);
                it.remove();
            }
        }
        if (!PLAYER_SMOKE.isEmpty()) {
            Iterator<Map.Entry<UUID, Integer>> it = PLAYER_SMOKE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Integer> e = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p == null || !p.isAlive()) {
                    it.remove();
                    continue;
                }
                playerSmoke(p, now);
                int next = e.getValue() - 1;
                if (next <= 0) it.remove();
                else e.setValue(next);
            }
        }
        if (!BODY_SMOKE.isEmpty()) {
            Iterator<Map.Entry<Integer, Integer>> it = BODY_SMOKE.entrySet().iterator();
            outer:
            while (it.hasNext()) {
                Map.Entry<Integer, Integer> e = it.next();
                for (ServerLevel level : server.getAllLevels()) {
                    Entity body = level.getEntity(e.getKey());
                    if (body == null) continue;
                    if (!body.isAlive() || body.isRemoved()) break;
                    bodySmoke(level, body, now);
                    int next = e.getValue() - 1;
                    if (next <= 0) it.remove();
                    else e.setValue(next);
                    continue outer;
                }
                it.remove();
            }
        }
    }

    private static void playerSmoke(ServerPlayer p, int now) {
        ServerLevel level = p.serverLevel();
        double px = p.getX(), py = p.getY() + p.getBbHeight() * 0.5, pz = p.getZ();
        double ox = (p.getRandom().nextDouble() - 0.5) * 0.8, oy = (p.getRandom().nextDouble() - 0.5) * 0.6;
        double oz = (p.getRandom().nextDouble() - 0.5) * 0.8;
        level.sendParticles(KesifBirligi.PLAYER_DISMOUNT.get(), px + ox, py + oy, pz + oz, 1, 0.0, 0.02, 0.0, 0.01);
        if (now % SMOKE_SOUND_INTERVAL == 0) level.playSound(null, px, py, pz, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.15F, 1.0F);
    }

    private static void bodySmoke(ServerLevel level, Entity body, int now) {
        AABB bb = body.getBoundingBox();
        double cx = (bb.minX + bb.maxX) * 0.5, cz = (bb.minZ + bb.maxZ) * 0.5, height = bb.maxY - bb.minY;
        // DAoT: Saldırı ailesinde (Çene dahil) bedenin kendi buharı olduğu için burada sadece tıslama sesi var
        if (body instanceof ShifterTitan titan && !titan.hasSkeletonSteam()) {
            double halfX = (bb.maxX - bb.minX) * 0.5, halfZ = (bb.maxZ - bb.minZ) * 0.5;
            for (int i = 0; i < 6; i++) {
                double ox = (titan.getRandom().nextDouble() * 2.0 - 1.0) * halfX;
                double oz = (titan.getRandom().nextDouble() * 2.0 - 1.0) * halfZ;
                double oy = titan.getRandom().nextDouble() * height;
                level.sendParticles((ParticleOptions) KesifBirligi.SHIFTER_TRAIL.get(), cx + ox, bb.minY + oy, cz + oz, 1, 0.05, 0.02, 0.05, 0.01);
            }
        }
        if (now % SMOKE_SOUND_INTERVAL == 0) {
            level.playSound(null, cx, bb.minY + height * 0.5, cz, SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 0.6F, 1.0F);
        }
    }
}
