package com.kesifbirligi;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Zeke'nin Gözlüğü (DAoT): takan kişi, yakındaki titan gücü taşıyan oyuncu ve köylüleri duvar arkasından parlıyor görür.
 * Sadece Curios'taki Gözlük slotuna takılır (kask yerine takılmaz).
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class ZekesGlassesItem extends Item implements GeoItem, ICurioItem {
    /** Curios slotu (data/kesif_birligi/curios/slots/gozluk.json). */
    public static final String SLOT = "gozluk";
    private static final double RADIUS = 64.0;
    /** En son boş olmayan liste gönderilen oyuncular (boş listeyi bir kez göndermek için). */
    private static final Set<UUID> SENT = new HashSet<>();
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public ZekesGlassesItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Zeke'nin Gözlüğü");
    }

    /** Zeke'nin Gözlüğü asla kırılmaz. */
    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal("§bKırılmaz"));
        tip.add(Component.literal("§7Gözlük slotuna takınca yakındaki titan gücü taşıyanları"));
        tip.add(Component.literal("§7duvarların arkasından bile parlıyor görürsün."));
    }

    public static boolean wears(Player p) {
        return CuriosApi.getCuriosInventory(p).map(h -> h.findFirstCurio(stack -> stack.getItem() instanceof ZekesGlassesItem).isPresent())
                .orElse(false);
    }

    /** Eskiden kask yerine takılmış gözlük Gözlük slotuna taşınır (slot doluysa envantere, o da doluysa yere). */
    private static void migrate(ServerPlayer p) {
        ItemStack head = p.getItemBySlot(EquipmentSlot.HEAD);
        if (!(head.getItem() instanceof ZekesGlassesItem)) return;
        ItemStack stack = head.copy();
        p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        boolean placed = CuriosApi.getCuriosInventory(p).resolve().flatMap(h -> h.getStacksHandler(SLOT)).map(sh -> {
            if (sh.getStacks().getSlots() > 0 && sh.getStacks().getStackInSlot(0).isEmpty()) {
                sh.getStacks().setStackInSlot(0, stack);
                return true;
            }
            return false;
        }).orElse(false);
        if (!placed && !p.getInventory().add(stack)) p.drop(stack, false);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 10 != 0) return;
        TitanPowers powers = TitanPowers.get(server);
        founderSight(server, powers);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            migrate(p);
            if (!wears(p)) {
                if (SENT.remove(p.getUUID())) send(p, new int[0]);
                continue;
            }
            AABB box = p.getBoundingBox().inflate(RADIUS);
            List<Integer> ids = new ArrayList<>();
            for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, box,
                    e -> e != p && e.isAlive() && (e instanceof Player || Titans.isVillagerLike(e)) && powers.holds(e.getUUID()))) {
                ids.add(e.getId());
            }
            if (ids.isEmpty() && !SENT.remove(p.getUUID())) continue;
            if (!ids.isEmpty()) SENT.add(p.getUUID());
            send(p, ids.stream().mapToInt(Integer::intValue).toArray());
        }
    }

    /** En son boş olmayan Kurucu listesi gönderilenler. */
    private static final Set<UUID> SENT_FOUNDER = new HashSet<>();

    /** Kurucu (uyanmış ya da uyanmamış): emir menzilindeki insan halindeki titan gücü taşıyanlar; gözlük gerekmez. */
    private static void founderSight(MinecraftServer server, TitanPowers powers) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!KurucuEmir.holdsFounding(p)) {
                if (SENT_FOUNDER.remove(p.getUUID())) Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.KurucuGlow(new int[0]));
                continue;
            }
            double range = KurucuEmir.range(p);
            Set<Integer> ids = new HashSet<>();
            for (TitanPowers.Holder h : powers.map.values()) {
                if (h == null || h.id().equals(p.getUUID())) continue;
                Entity e = h.villager() ? p.serverLevel().getEntity(h.id()) : server.getPlayerList().getPlayer(h.id());
                if (e == null || !e.isAlive() || e.level() != p.level() || e.distanceToSqr(p) > range * range) continue;
                ids.add(e.getId());
            }
            if (ids.isEmpty() && !SENT_FOUNDER.remove(p.getUUID())) continue;
            if (!ids.isEmpty()) SENT_FOUNDER.add(p.getUUID());
            int[] arr = ids.stream().mapToInt(Integer::intValue).toArray();
            Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.KurucuGlow(arr));
        }
    }

    private static void send(ServerPlayer p, int[] ids) {
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.ZekeGlow(ids));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private ZekesGlassesRenderer item;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (item == null) item = new ZekesGlassesRenderer();
                return item;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
