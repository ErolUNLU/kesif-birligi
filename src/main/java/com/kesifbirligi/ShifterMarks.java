package com.kesifbirligi;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DAoT ShifterMarkTracker: titandan çıkan şifterin yüzünde titan izleri kalır. Tamamen indikten 1 dakika sonra (gizlilik
 * açıksa hiç) 30 saniyede silinerek kaybolur.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class ShifterMarks {
    // Titandan inildiği an solmaya başlar, 1 dakikada tamamen gider (gizlilik bunu durdurmaz)
    public static final int ACTIVE_AFTER_DISMOUNT_TICKS = 0, FADE_DURATION_TICKS = 1200;

    public record MarkState(String type, long dismountedAt, long fadeStart) {}

    private static final Map<UUID, MarkState> SERVER = new HashMap<>();
    private static final Map<UUID, MarkState> CLIENT = new ConcurrentHashMap<>();
    /** Eski Şarap: izler bu oyun zamanında silinir. */
    private static final Map<UUID, Long> CLEAR_AT = new HashMap<>();

    /** DAoT clearMarksAfterDelay: izleri biraz sonra siler. */
    public static void clearAfterDelay(ServerPlayer player, int delayTicks) {
        CLEAR_AT.put(player.getUUID(), player.serverLevel().getGameTime() + Math.max(0, delayTicks));
    }

    private ShifterMarks() {
    }

    public static void entered(ServerPlayer player, ShifterTitan titan) {
        String type = titan.faceMark();
        if (type == null) return;
        MarkState existing = SERVER.get(player.getUUID());
        if (existing != null && type.equals(existing.type()) && existing.dismountedAt() == -1L) return;
        MarkState state = new MarkState(type, -1L, -1L);
        SERVER.put(player.getUUID(), state);
        broadcast(player.getUUID(), state);
    }

    public static void fullyDismounted(ServerPlayer player, ShifterTitan titan) {
        String type = titan.faceMark();
        if (type == null) return;
        MarkState existing = SERVER.get(player.getUUID());
        String resolved = existing != null && existing.type() != null ? existing.type() : type;
        MarkState state = new MarkState(resolved, player.serverLevel().getGameTime(), -1L);
        SERVER.put(player.getUUID(), state);
        broadcast(player.getUUID(), state);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        if (!CLEAR_AT.isEmpty()) {
            long now = server.overworld().getGameTime();
            CLEAR_AT.entrySet().removeIf(e -> {
                if (now < e.getValue()) return false;
                if (SERVER.remove(e.getKey()) != null) broadcast(e.getKey(), null);
                return true;
            });
        }
        if (SERVER.isEmpty()) return;
        List<UUID> finished = new ArrayList<>();
        for (Map.Entry<UUID, MarkState> entry : SERVER.entrySet()) {
            UUID id = entry.getKey();
            MarkState state = entry.getValue();
            if (state.dismountedAt() == -1L) continue;
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            ServerLevel level = player != null ? player.serverLevel() : server.overworld();
            long now = level.getGameTime();
            long elapsed = now - state.dismountedAt();
            long fade = state.fadeStart();
            if (elapsed < ACTIVE_AFTER_DISMOUNT_TICKS) {
                fade = -1L;
            } else if (fade == -1L) {
                fade = now;
            }
            if (fade != -1L && now - fade >= FADE_DURATION_TICKS) {
                finished.add(id);
                continue;
            }
            if (fade == state.fadeStart()) continue;
            MarkState updated = new MarkState(state.type(), state.dismountedAt(), fade);
            entry.setValue(updated);
            broadcast(id, updated);
        }
        for (UUID id : finished) {
            SERVER.remove(id);
            broadcast(id, null);
        }
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer joining)) return;
        for (Map.Entry<UUID, MarkState> e : SERVER.entrySet()) {
            MarkState s = e.getValue();
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> joining), new Net.ShifterMarkSync(e.getKey(), s.type(), s.dismountedAt(), s.fadeStart()));
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        CLEAR_AT.remove(id);
        if (SERVER.remove(id) != null) broadcast(id, null);
    }

    private static void broadcast(UUID player, @Nullable MarkState state) {
        Net.CHANNEL.send(PacketDistributor.ALL.noArg(), state == null ? new Net.ShifterMarkSync(player, "", -1L, -1L)
                : new Net.ShifterMarkSync(player, state.type(), state.dismountedAt(), state.fadeStart()));
    }

    // ---- İstemci ----

    @Nullable
    public static MarkState client(UUID player) {
        return CLIENT.get(player);
    }

    public static void receive(Net.ShifterMarkSync m) {
        if (m.type() == null || m.type().isEmpty()) CLIENT.remove(m.player());
        else CLIENT.put(m.player(), new MarkState(m.type(), m.dismountedAt(), m.fadeStart()));
    }

    public static void clearClient() {
        CLIENT.clear();
    }
}
