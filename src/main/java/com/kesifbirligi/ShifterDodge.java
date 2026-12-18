package com.kesifbirligi;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DAoT ShifterDodgeManager: titan halindeyken kaçınma tuşu (varsayılan Sol Alt) titanı 5 tick boyunca hızla yana/geriye
 * kaydırır. 6 dayanıklılık harcar, 1 saniye bekleme süresi var, kaçınma sürerken canlıların vuruşları işlemez.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class ShifterDodge {
    public static final int DURATION = 5, COOLDOWN = 20;
    public static final float STAMINA_COST = 6.0F;
    public static final double SPEED = 2.6;
    public static final int BACK = 0, FORWARD = 1, LEFT = 2, RIGHT = 3;

    private static final Map<UUID, Long> END = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> NEXT = new ConcurrentHashMap<>();
    private static final Map<UUID, Vec3> VELOCITY = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> TITAN = new ConcurrentHashMap<>();

    private ShifterDodge() {
    }

    public static void tryStart(ServerPlayer player, int direction) {
        if (player == null || !(player.getVehicle() instanceof ShifterTitan titan) || !titan.canDodge()) return;
        UUID id = player.getUUID();
        long now = player.level().getGameTime();
        Long next = NEXT.get(id);
        if (next != null && now < next) return;
        if (titan.crouchHeld() || titan.isDismounting() || titan.dodgeLocked()) return;
        if (ShifterStamina.get(player) < STAMINA_COST) return;
        ShifterStamina.set(player, ShifterStamina.get(player) - STAMINA_COST);
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double rx = -fz, rz = fx;
        double dx, dz;
        switch (direction) {
            case FORWARD -> {
                dx = fx;
                dz = fz;
            }
            case LEFT -> {
                dx = -rx;
                dz = -rz;
            }
            case RIGHT -> {
                dx = rx;
                dz = rz;
            }
            default -> {
                dx = -fx;
                dz = -fz;
            }
        }
        Vec3 vel = new Vec3(dx * SPEED, 0.0, dz * SPEED);
        END.put(id, now + DURATION);
        NEXT.put(id, now + COOLDOWN);
        VELOCITY.put(id, vel);
        TITAN.put(id, titan.getId());
        apply(titan, vel);
        if (player.level() instanceof ServerLevel sl) {
            Net.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> sl.getChunkAt(titan.blockPosition())),
                    new Net.ShifterDodgeFx(titan.getId(), (float) dx, (float) dz));
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || END.isEmpty()) return;
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        Iterator<Map.Entry<UUID, Long>> it = END.entrySet().iterator();
        outer:
        while (it.hasNext()) {
            Map.Entry<UUID, Long> e = it.next();
            UUID id = e.getKey();
            if (now >= e.getValue()) {
                it.remove();
                VELOCITY.remove(id);
                TITAN.remove(id);
                continue;
            }
            Integer titanId = TITAN.get(id);
            Vec3 vel = VELOCITY.get(id);
            if (titanId == null || vel == null) continue;
            for (ServerLevel level : server.getAllLevels()) {
                Entity titan = level.getEntity(titanId);
                if (!(titan instanceof LivingEntity living)) continue;
                apply(living, vel);
                continue outer;
            }
        }
    }

    private static void apply(LivingEntity titan, Vec3 vel) {
        titan.setDeltaMovement(vel.x, 0.0, vel.z);
        titan.fallDistance = 0.0F;
        titan.hasImpulse = true;
        titan.hurtMarked = true;
    }

    /** Kaçınma sürerken titan canlıların vuruşlarını almaz. */
    public static boolean inIFrames(LivingEntity titan) {
        if (titan == null || titan.level().isClientSide() || !(titan.getControllingPassenger() instanceof ServerPlayer rider)) return false;
        Long end = END.get(rider.getUUID());
        if (end == null) return false;
        if (titan.level().getGameTime() >= end) {
            END.remove(rider.getUUID());
            VELOCITY.remove(rider.getUUID());
            TITAN.remove(rider.getUUID());
            return false;
        }
        return true;
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        END.remove(id);
        NEXT.remove(id);
        VELOCITY.remove(id);
        TITAN.remove(id);
    }
}
