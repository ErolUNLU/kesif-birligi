package com.kesifbirligi;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Şırıngalar, enjeksiyon, saf titana dönüşme, titan gücü komutları ve titan emirleri. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class Titans {
    public static final String INJECTED = "kb_injected";
    private static final String SRC = "kb_src:";
    private static final String OWNER = "kb_owner:";
    /** Saf titana dönüşmüş, titanın içinde duran oyuncu. */
    public static final String FORM = "kb_titan_form";

    private record Session(UUID target, boolean self) {}

    private record Pending(UUID entity, ServerLevel level, @Nullable UUID owner, int at, net.minecraft.world.phys.Vec3 pos) {}

    private static final UUID FREEZE_ID = UUID.fromString("6f1d3e9a-2b7c-4c1e-9a55-1f0e7d2c4b11");

    /** Dönüşmeye başlamış mı (donmuş, hasar almaz). */
    public static boolean isTransforming(Entity e) {
        for (Pending x : PENDING) if (x.entity().equals(e.getUUID())) return true;
        return false;
    }

    /** Dönüşümü başlatır: kişi donar ve hasar almaz, kısa süre sonra titana dönüşür. */
    private static void beginTransform(LivingEntity e, @Nullable UUID owner, int delay) {
        if (!(e.level() instanceof ServerLevel level) || isTransforming(e)) return;
        PENDING.add(new Pending(e.getUUID(), level, owner, level.getServer().getTickCount() + delay, e.position()));
        // DAoT VillagerTransformEffectHandler: preshift efekti, el ısırma, güç toplanma ve çan sesi
        AaaFx.bound(level, "preshift", e, 0.4F, 0.0);
        level.playSound(null, e.getX(), e.getY(), e.getZ(), sound("shift.handbite"), SoundSource.HOSTILE, 1.0F, 1.0F);
        level.playSound(null, e.getX(), e.getY(), e.getZ(), sound("shift.chargeup"), SoundSource.HOSTILE, 1.0F, 1.0F);
        level.playSound(null, e.getX(), e.getY(), e.getZ(), net.minecraft.sounds.SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 2.0F, 1.0F);
        if (e instanceof ServerPlayer sp) sp.displayClientMessage(Component.literal("§4§lVücudun dönüşüyor..."), true);
    }

    /** Dönüşen kişiyi yerinde tutar. */
    private static void holdStill(LivingEntity e, net.minecraft.world.phys.Vec3 pos, int now) {
        if (e instanceof net.minecraft.world.entity.Mob m) m.getNavigation().stop();
        e.setDeltaMovement(0.0, Math.min(0.0, e.getDeltaMovement().y), 0.0);
        if (e instanceof ServerPlayer sp) {
            var speed = sp.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            if (speed != null && speed.getModifier(FREEZE_ID) == null) {
                speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(FREEZE_ID, "Dönüşüm",
                        -1.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
            sp.addEffect(new MobEffectInstance(MobEffects.JUMP, 5, 200, false, false, false));
            double dx = sp.getX() - pos.x, dz = sp.getZ() - pos.z;
            if (dx * dx + dz * dz > 0.09 || sp.getY() > pos.y + 0.6) sp.connection.teleport(pos.x, pos.y, pos.z, sp.getYRot(), sp.getXRot());
        }
        if (now % 5 == 0 && e.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.CLOUD, e.getX(), e.getY() + 1.0, e.getZ(), 6, 0.3, 0.6, 0.3, 0.03);
        }
    }

    private static void unfreeze(Entity e) {
        if (e instanceof ServerPlayer sp) {
            var speed = sp.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.removeModifier(FREEZE_ID);
            sp.removeEffect(MobEffects.JUMP);
        }
    }

    /** Taşınan oyuncunun okları ve fırlattıkları, onu taşıyan titanın gövdesine, ensesine ve gözüne çarpmaz. */
    @SubscribeEvent
    public static void projectileImpact(net.minecraftforge.event.entity.ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit)) return;
        Entity e = hit.getEntity();
        Entity root = e instanceof TitanPart part ? part.getParent() : e;
        Entity owner = event.getProjectile().getOwner();
        if (owner != null && root instanceof PureTitan t && t.isCarrying(owner)) {
            event.setCanceled(true); // iptal edilince ok uçmaya devam eder
        }
    }

    /** Dönüşen kişi hasar almaz. */
    @SubscribeEvent
    public static void transformingAttacked(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide()) return;
        if (isTransforming(e)) {
            event.setCanceled(true);
            return;
        }
        // Beni Koru: avuçtaki sahip, titan ölmedikçe hiç hasar almaz (/kill gibi kesin ölümler hariç)
        if (e.getVehicle() instanceof PureTitan t && t.isAlive() && t.isCarrying(e) && t.carryMode() == 1
                && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static final List<Pending> PENDING = new ArrayList<>();

    public static SoundEvent sound(String name) {
        return ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(KesifBirligi.MODID, name));
    }

    public static TitanKind randomKind(RandomSource random) {
        TitanKind[] all = TitanKind.values();
        return all[random.nextInt(all.length)];
    }

    public static boolean inTitanForm(Entity e) {
        return e.getTags().contains(FORM);
    }

    /** Oyuncunun RP adı (ad soyad). Kayıtlı değilse hesap adı. */
    public static String rpName(MinecraftServer server, UUID id) {
        IdentityData.Identity i = IdentityData.get(server).of(id);
        if (i.registered()) return (i.first() + " " + i.surname()).trim();
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p != null) return p.getGameProfile().getName();
        if (server.getProfileCache() != null) {
            Optional<GameProfile> profile = server.getProfileCache().get(id);
            if (profile.isPresent()) return profile.get().getName();
        }
        return "Bilinmeyen";
    }

    // ---------- Şırınga ----------

    private static boolean isInjected(Entity e) {
        return e.getTags().contains(INJECTED);
    }

    @Nullable
    private static UUID tagUuid(Entity e, String prefix) {
        for (String tag : e.getTags()) {
            if (tag.startsWith(prefix)) {
                try {
                    return UUID.fromString(tag.substring(prefix.length()));
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private static void clearInjection(Entity e) {
        e.removeTag(INJECTED);
        for (String tag : new ArrayList<>(e.getTags())) {
            if (tag.startsWith(SRC) || tag.startsWith(OWNER)) e.removeTag(tag);
        }
    }

    /** Enjekte edilemiyorsa sebebini döner. */
    @Nullable
    private static String injectError(ServerPlayer user, LivingEntity t) {
        if (!(t instanceof Player || t instanceof Villager)) return "Sadece oyunculara ve köylülere enjekte edilebilir.";
        if (t != user && t instanceof Player tp && (tp.isCreative() || tp.isSpectator())) return "Bu oyuncuya enjekte edilemez.";
        if (TitanPowers.get(user.server).holds(t.getUUID())) return "Zaten titan gücüne sahip.";
        if (isInjected(t)) return "Zaten enjekte edilmiş.";
        if (inTitanForm(t)) return "Zaten bir titan.";
        if (t instanceof Player && IdentityData.get(user.server).of(t.getUUID()).blood() == Bloodline.ACKERMAN) {
            return "Ackerman'lar titana dönüşemez.";
        }
        return null;
    }

    @SubscribeEvent
    public static void interact(PlayerInteractEvent.EntityInteract event) {
        Player p = event.getEntity();
        if (inTitanForm(p)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        ItemStack held = p.getItemInHand(event.getHand());
        if (!(held.getItem() instanceof SyringeItem syringe)) return;
        Entity raw = event.getTarget();
        Entity target = raw instanceof TitanPart part ? part.getParent() : raw;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (p.level().isClientSide()) {
            boolean plausible = syringe.filled ? (target instanceof Player || target instanceof Villager) : target instanceof PureTitan;
            if (plausible) p.startUsingItem(event.getHand());
            return;
        }
        if (!(p instanceof ServerPlayer sp) || p.isUsingItem()) return;

        if (!syringe.filled) {
            if (target instanceof PureTitan titan && titan.isAlive()) {
                SESSIONS.put(sp.getUUID(), new Session(titan.getUUID(), false));
                sp.startUsingItem(event.getHand());
            } else if (target instanceof Villager && TitanPowers.get(sp.server).holds(target.getUUID())) {
                sp.displayClientMessage(Component.literal("§c✖ Titan gücü taşıyan bir köylüden sıvı alınamaz."), true);
            } else {
                sp.displayClientMessage(Component.literal("§7Sıvı çekmek için canlı bir titana tıkla."), true);
            }
            return;
        }
        if (!(target instanceof LivingEntity living)) return;
        String error = injectError(sp, living);
        if (error != null) {
            sp.displayClientMessage(Component.literal("§c✖ " + error), true);
            return;
        }
        SESSIONS.put(sp.getUUID(), new Session(living.getUUID(), false));
        sp.startUsingItem(event.getHand());
    }

    /** Titan kullanıcısının eğilip kendi sıvısını çekmesi. */
    /** Eğilip dolu şırıngayı kendine enjekte etmek. */
    public static boolean beginSelfInject(ServerPlayer p) {
        String error = injectError(p, p);
        if (error != null) {
            p.displayClientMessage(Component.literal("§c✖ " + error), true);
            return false;
        }
        SESSIONS.put(p.getUUID(), new Session(p.getUUID(), true));
        return true;
    }

    public static boolean beginSelfDraw(ServerPlayer p) {
        if (!TitanPowers.get(p.server).holds(p.getUUID())) {
            p.displayClientMessage(Component.literal("§7Kendi sıvını çekmek için titan gücüne sahip olmalısın."), true);
            return false;
        }
        SESSIONS.put(p.getUUID(), new Session(p.getUUID(), true));
        return true;
    }

    public static void tickSyringe(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) {
            p.stopUsingItem();
            return;
        }
        if (!s.self()) {
            Entity target = p.serverLevel().getEntity(s.target());
            double reach = target instanceof PureTitan t ? 6.0 + t.getBbHeight() : 5.0;
            if (target == null || !target.isAlive() || p.distanceToSqr(target) > reach * reach) {
                cancelSyringe(p);
                p.stopUsingItem();
                return;
            }
        }
        int left = p.getUseItemRemainingTicks();
        p.displayClientMessage(Component.literal(String.format("§e💉 İşlem sürüyor... §f%.1f sn", left / 20.0F)), true);
    }

    public static void cancelSyringe(ServerPlayer p) {
        if (SESSIONS.remove(p.getUUID()) != null) {
            p.displayClientMessage(Component.literal("§7İşlem iptal edildi."), true);
        }
    }

    /** Kullanılan şırıngayı sonuçla değiştirir. Yaratıcı modda kullanılan şırınga harcanmaz. */
    private static ItemStack replaceOne(ServerPlayer p, ItemStack used, ItemStack result) {
        if (p.isCreative()) {
            if (!ItemStack.isSameItemSameTags(used, result) && !p.getInventory().add(result)) p.drop(result, false);
            return used;
        }
        if (used.getCount() <= 1) return result;
        used.shrink(1);
        if (!p.getInventory().add(result)) p.drop(result, false);
        return used;
    }

    public static ItemStack finishSyringe(ServerPlayer p, ItemStack stack) {
        Session s = SESSIONS.remove(p.getUUID());
        if (s == null || !(stack.getItem() instanceof SyringeItem syringe)) return stack;
        MinecraftServer server = p.server;

        if (!syringe.filled) {
            SyringeItem.Fluid fluid;
            if (s.self()) {
                if (!TitanPowers.get(server).holds(p.getUUID())) return stack;
                boolean royal = IdentityData.get(server).of(p.getUUID()).blood() == Bloodline.ROYAL;
                fluid = new SyringeItem.Fluid(rpName(server, p.getUUID()), p.getUUID(), royal, true);
                p.hurt(p.damageSources().generic(), 1.0F);
            } else {
                Entity target = p.serverLevel().getEntity(s.target());
                if (!(target instanceof PureTitan) || !target.isAlive()) return stack;
                fluid = SyringeItem.Fluid.GENERIC;
            }
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.2F);
            ItemStack filled = SyringeItem.withFluid(fluid);
            p.displayClientMessage(Component.literal("§a✔ Şırınga doldu: ").append(filled.getHoverName()), true);
            return replaceOne(p, stack, filled);
        }

        Entity raw = p.serverLevel().getEntity(s.target());
        if (!(raw instanceof LivingEntity target)) return stack;
        String error = injectError(p, target);
        if (error != null) {
            p.displayClientMessage(Component.literal("§c✖ " + error), true);
            return stack;
        }
        SyringeItem.Fluid fluid = SyringeItem.fluid(stack);
        target.addTag(INJECTED);
        if (fluid.source() != null) target.addTag(SRC + fluid.source());
        if (fluid.special()) target.addTag(OWNER + fluid.source());
        p.level().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1.0F, 0.8F);
        p.displayClientMessage(Component.literal("§a✔ Omurilik sıvısı enjekte edildi."), true);
        if (target == p) {
            p.sendSystemMessage(Component.literal("§4💉 Omurilik sıvısını kendine enjekte ettin. Ölümcül hasar aldığında saf titana dönüşeceksin..."));
        } else if (target instanceof ServerPlayer victim) {
            victim.sendSystemMessage(Component.literal("§4💉 Sana omurilik sıvısı enjekte edildi..."));
        }
        if (p.isCreative()) return stack;
        return replaceOne(p, stack, new ItemStack(KesifBirligi.EMPTY_SYRINGE.get()));
    }

    // ---------- Dönüşüm ----------

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void death(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide()) return;
        if (isInjected(e)) {
            // Ölümcül hasar: ölmez, donar ve birkaç saniye içinde titana dönüşür
            event.setCanceled(true);
            e.setHealth(1.0F);
            beginTransform(e, tagUuid(e, OWNER), 40);
            return;
        }
        // Saf titan olan oyuncu öldü (/kill vb.): titan bedeni de ölür
        if (e instanceof ServerPlayer p && inTitanForm(p)) {
            Entity body = p.getVehicle();
            leaveForm(p, false);
            if (body instanceof PureTitan t && t.isHuman(p) && t.isAlive()) {
                t.setHuman(null);
                t.kill();
            }
            DEATH_HOLD.remove(p.getUUID());
            return;
        }
        // Titan gücü olan köylü öldü: güç sadece yenerek alınır; yenmeden öldüyse güç halefine geçer
        boolean eaten = event.getSource().getEntity() instanceof PureTitan || event.getSource().getDirectEntity() instanceof PureTitan
                || e.getVehicle() instanceof PureTitan || EATER.containsKey(e.getUUID());
        if (isVillagerLike(e) && e.getServer() != null && !eaten && !powersOf(e.getServer(), e.getUUID()).isEmpty()) {
            successor(e);
        }
    }

    /** Şu an bir titan kullanıcısı tarafından yenen -> yiyen oyuncu. */
    private static final Map<UUID, UUID> EATER = new HashMap<>();

    /**
     * Titan bedenindeki oyuncunun yemesi. Yenen titan gücü taşıyorsa (köylü, yorgun düşmüş ya da istemsiz dönüşümü kapalı
     * oyuncu) ölür ve bütün güçleri yiyene geçer; dönüşebilen biri istemsiz dönüşümle kurtulabilir.
     */
    public static void eat(ShifterTitan titan, LivingEntity victim, float damage) {
        MinecraftServer server = titan.getServer();
        ServerPlayer eater = titan.getControllingPassenger() instanceof ServerPlayer sp && titan.isShifter(sp) ? sp : null;
        boolean holder = server != null && !powersOf(server, victim.getUUID()).isEmpty();
        if (eater == null || !holder) {
            victim.hurt(titan.damageSources().mobAttack(titan), damage);
            return;
        }
        EATER.put(victim.getUUID(), eater.getUUID());
        try {
            victim.invulnerableTime = 0;
            victim.hurt(titan.damageSources().mobAttack(titan), Math.max(damage, victim.getMaxHealth() * 10.0F));
        } finally {
            EATER.remove(victim.getUUID());
        }
    }

    /** Yenerek öldürülen titan gücü sahibinin güçleri yiyene geçer. */
    @SubscribeEvent
    public static void eatenOnDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        LivingEntity victim = event.getEntity();
        UUID eaterId = EATER.get(victim.getUUID());
        MinecraftServer server = victim.getServer();
        if (eaterId == null || server == null) return;
        ServerPlayer eater = server.getPlayerList().getPlayer(eaterId);
        if (eater == null || powersOf(server, victim.getUUID()).isEmpty()) return;
        String who = victim instanceof ServerPlayer ? rpName(server, victim.getUUID()) : victim.getName().getString();
        takePowers(victim, eater, " §6" + who + "'i yiyip gücünü aldı! ");
    }

    /** Ölenin bütün güçleri, alındığı sırayla öldürenin güçlerinin arkasına geçer. */
    private static void takePowers(LivingEntity victim, ServerPlayer killer, String what) {
        MinecraftServer server = killer.server;
        List<TitanPowers.Power> taken = powersOf(server, victim.getUUID());
        if (taken.isEmpty()) return;
        TitanPowers powers = TitanPowers.get(server);
        for (TitanPowers.Power pw : taken) powers.set(pw, new TitanPowers.Holder(killer.getUUID(), false));
        if (taken.contains(TitanPowers.Power.CENE)) JawTitan.assignRandomVariant(killer, -1);
        if (taken.contains(TitanPowers.Power.SAVAS_CEKICI)) SavasCekiciTitan.assignRandomVariant(killer);
        if (victim instanceof ServerPlayer vp) AbilityLoadout.powersChanged(vp);
        AbilityLoadout.powersChanged(killer);
        String names = String.join(", ", taken.stream().map(pw -> pw.label).toList());
        server.getPlayerList().broadcastSystemMessage(Component.literal("§6§l⚡ " + rpName(server, killer.getUUID()) + what + "§e(" + names + ")"), false);
    }

    /**
     * Güç halefi: titan gücü olan biri yenmeden ya da yorgunken öldürülmeden ölürse güçleri sunucudaki rastgele bir Eldian
     * kanlı oyuncuya geçer (önce gücü olmayanlar). Kimse yoksa güçler boşta kalır.
     */
    private static void successor(LivingEntity victim) {
        MinecraftServer server = victim.getServer();
        if (server == null) return;
        List<TitanPowers.Power> taken = powersOf(server, victim.getUUID());
        if (taken.isEmpty()) return;
        IdentityData ids = IdentityData.get(server);
        List<ServerPlayer> free = new ArrayList<>(), any = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p == victim || p.isSpectator() || inTitanForm(p)) continue;
            Bloodline blood = ids.of(p.getUUID()).blood();
            if (blood != Bloodline.ELDIAN && blood != Bloodline.ROYAL) continue;
            any.add(p);
            if (powersOf(server, p.getUUID()).isEmpty()) free.add(p);
        }
        List<ServerPlayer> pool = free.isEmpty() ? any : free;
        TitanPowers powers = TitanPowers.get(server);
        String names = String.join(", ", taken.stream().map(pw -> pw.label).toList());
        String who = victim instanceof ServerPlayer ? rpName(server, victim.getUUID()) : victim.getName().getString();
        if (pool.isEmpty()) {
            for (TitanPowers.Power pw : taken) powers.set(pw, null);
            if (victim instanceof ServerPlayer vp) AbilityLoadout.powersChanged(vp);
            server.getPlayerList().broadcastSystemMessage(Component.literal("§7⚡ " + who + " öldü. Güçleri bir Eldian bulamadı ve boşta kaldı. §8(" + names + ")"), false);
            return;
        }
        ServerPlayer heir = pool.get(victim.getRandom().nextInt(pool.size()));
        for (TitanPowers.Power pw : taken) powers.set(pw, new TitanPowers.Holder(heir.getUUID(), false));
        if (taken.contains(TitanPowers.Power.CENE)) JawTitan.assignRandomVariant(heir, -1);
        if (taken.contains(TitanPowers.Power.SAVAS_CEKICI)) SavasCekiciTitan.assignRandomVariant(heir);
        if (victim instanceof ServerPlayer vp) AbilityLoadout.powersChanged(vp);
        AbilityLoadout.powersChanged(heir);
        heir.sendSystemMessage(Component.literal("§6§l⚡ İçinde yeni bir güç uyanıyor... §e(" + names + ")"));
        server.getPlayerList().broadcastSystemMessage(Component.literal("§6⚡ " + who + " öldü. Güçleri bir Eldian'a geçti. §e(" + names + ")"), false);
    }

    /** Yenmeden, yorgunken öldürülmeden ölen titan kullanıcısının güçleri halefe geçer (saf titan yiyorsa o alır). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void heirOnDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer victim)) return;
        if (powersOf(victim.server, victim.getUUID()).isEmpty() || KristalUyku.sealed(victim)) return;
        // Saf titan ya da titan kullanıcısı yiyorsa güçler yiyene geçer
        if (EATER.containsKey(victim.getUUID())) return;
        if (event.getSource().getEntity() instanceof PureTitan || event.getSource().getDirectEntity() instanceof PureTitan
                || victim.getVehicle() instanceof PureTitan) return;
        successor(victim);
    }

    /** Vanilla ya da MCA köylüsü. */
    public static boolean isVillagerLike(Entity e) {
        if (e instanceof Villager) return true;
        net.minecraft.resources.ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        return id != null && id.getNamespace().equals("mca") && id.getPath().startsWith("male_villager")
                || id != null && id.getNamespace().equals("mca") && id.getPath().startsWith("female_villager");
    }

    /** Saf titan oyuncunun eğilme tuşunu basılı tuttuğu süre (tick). */
    private static final Map<UUID, Integer> DEATH_HOLD = new HashMap<>();
    private static final int DEATH_HOLD_TICKS = 100;
    /** Basılı tutarken tuşun gelmediği en fazla bu kadar tick hoş görülür. */
    private static final Map<UUID, Integer> DEATH_GAP = new HashMap<>();
    private static final int DEATH_GAP_TICKS = 6;

    /** Tick başında çalışır: binerken eğilme tuşu, oyuncu tick'inde sıfırlanmadan önce okunur. */
    @SubscribeEvent
    public static void tickStart(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) tickDeathHold(event.getServer());
    }

    private static void tickDeathHold(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean riding = inTitanForm(p) && p.getVehicle() instanceof PureTitan pt && pt.isHuman(p);
            if (!riding || !p.isShiftKeyDown()) {
                // Binerken eğilme tuşu sunucuya her tick gelmeyebilir (gecikme dalgalanması); kısa boşluklar sayılmaz
                int gap = riding && DEATH_HOLD.containsKey(p.getUUID()) ? DEATH_GAP.merge(p.getUUID(), 1, Integer::sum) : DEATH_GAP_TICKS + 1;
                if (gap <= DEATH_GAP_TICKS) continue;
                DEATH_GAP.remove(p.getUUID());
                Integer was = DEATH_HOLD.remove(p.getUUID());
                if (was != null && was >= 20 && inTitanForm(p)) p.displayClientMessage(Component.literal("§7Pes etmekten vazgeçtin."), true);
                continue;
            }
            DEATH_GAP.remove(p.getUUID());
            PureTitan t = (PureTitan) p.getVehicle();
            int held = DEATH_HOLD.merge(p.getUUID(), 1, Integer::sum);
            if (held >= DEATH_HOLD_TICKS) {
                DEATH_HOLD.remove(p.getUUID());
                server.getPlayerList().broadcastSystemMessage(Component.literal(
                        "§8☠ " + rpName(server, p.getUUID()) + " titan bedeninde can verdi."), false);
                t.kill();
                if (p.isAlive()) {
                    leaveForm(p, true);
                }
                continue;
            }
            if (held >= 20 && held % 5 == 0) {
                int left = (DEATH_HOLD_TICKS - held + 19) / 20;
                int bars = held * 20 / DEATH_HOLD_TICKS;
                p.displayClientMessage(Keys.line("§4☠ Pes etmek için basılı tut ", Keys.SNEAK, " §c" + "▮".repeat(bars) + "§8" + "▮".repeat(20 - bars)
                        + " §f" + left), true);
            }
        }
    }

    /** Kraliyet çığlığı: çığlık atanın özel sıvısı enjekte edilmiş olanlar dönüşür. */
    public static void royalScream(ServerPlayer p) {
        String tag = OWNER + p.getUUID();
        AABB box = p.getBoundingBox().inflate(200.0);
        int at = p.server.getTickCount();
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, box, e -> e.getTags().contains(tag))) {
            beginTransform(e, p.getUUID(), 40 + p.getRandom().nextInt(30));
        }
    }

    public static void transform(LivingEntity e, @Nullable UUID owner) {
        if (Paths.inPaths(e)) return; // Yollar'a titan giremez
        if (!(e.level() instanceof ServerLevel level)) return;
        clearInjection(e);
        if (Cuffs.isCuffed(e)) Cuffs.uncuff(e, null);
        if (e.getVehicle() instanceof PureTitan carrier) {
            carrier.allowDismount = true;
            e.stopRiding();
            carrier.allowDismount = false;
        } else {
            e.stopRiding();
        }

        ShiftBoltClient.strike(level, e.getX(), e.getY(), e.getZ());
        AaaFx.play(level, "shift", e.getX(), e.getY(), e.getZ(), 0.25F);
        level.playSound(null, e.getX(), e.getY(), e.getZ(), sound("titan.shift"), SoundSource.HOSTILE, 8.0F, 1.0F);

        PureTitan titan = KesifBirligi.PURE_TITAN.get().create(level);
        if (titan == null) return;
        TitanKind kind = randomKind(level.random);
        titan.setKind(kind);
        titan.setVariant(level.random.nextInt(kind.textures.length));
        titan.moveTo(e.getX(), e.getY(), e.getZ(), e.getYRot(), 0.0F);
        titan.yBodyRot = e.getYRot();
        titan.yHeadRot = e.getYRot();
        titan.setOwner(owner);
        level.addFreshEntity(titan);

        if (e instanceof ServerPlayer sp) {
            titan.setHuman(sp.getUUID());
            enterForm(sp, titan);
            level.getServer().getPlayerList().broadcastSystemMessage(Component.literal(
                    "§4☠ " + rpName(level.getServer(), sp.getUUID()) + " saf titana dönüştü!"), false);
        } else {
            e.discard();
        }
    }

    private static void enterForm(ServerPlayer p, PureTitan titan) {
        p.addTag(FORM);
        p.setInvulnerable(true);
        p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, -1, 0, false, false, false));
        p.startRiding(titan, true);
        p.sendSystemMessage(Component.literal("§4Artık zihinsiz bir saf titansın. Titanın ensesi kesilirse ölürsün."));
    }

    private static void leaveForm(ServerPlayer p, boolean die) {
        p.removeTag(FORM);
        p.setInvulnerable(false);
        p.removeEffect(MobEffects.INVISIBILITY);
        if (p.getVehicle() instanceof PureTitan t) {
            t.allowDismount = true;
            p.stopRiding();
            t.allowDismount = false;
        }
        if (die) p.kill();
    }

    /**
     * Saf titan, titan gücü taşıyan birini yedi. İçinde insan varsa insan haline döner ve gücü alır (Ymir, Falco gibi).
     * İçinde insan yoksa titan gücü taşıyan bir köylüye dönüşür.
     */
    /** Sertleşme yetenekleri açık mı: Zırh İksiri içmiş ya da doğuştan (Savaş Çekici, uyanmış Kurucu). */
    public static boolean hasHardening(ServerPlayer p) {
        return p.getTags().contains(JawTitan.HARDENING_TAG) || innateHardening(p);
    }

    public static boolean innateHardening(ServerPlayer p) {
        List<TitanPowers.Power> held = powersOf(p.server, p.getUUID());
        return held.contains(TitanPowers.Power.SAVAS_CEKICI) || held.contains(TitanPowers.Power.KURUCU) && KurucuEmir.isRoyal(p);
    }

    /** Bu kişinin/köylünün taşıdığı güçler. */
    public static List<TitanPowers.Power> powersOf(@Nullable MinecraftServer server, UUID id) {
        List<TitanPowers.Power> list = new ArrayList<>();
        if (server == null) return list;
        TitanPowers data = TitanPowers.get(server);
        for (Map.Entry<TitanPowers.Power, TitanPowers.Holder> e : data.map.entrySet()) {
            if (e.getValue().id().equals(id)) list.add(e.getKey());
        }
        // Alındığı sıraya göre: ilk güç beden
        list.sort(Comparator.comparingLong(data::orderOf));
        return list;
    }

    /** Bedeni olan güçler (henüz bedeni olmayanlar dönüşemez). */
    public static boolean hasBody(TitanPowers.Power p) {
        return p == TitanPowers.Power.KURUCU || p == TitanPowers.Power.SALDIRI || p == TitanPowers.Power.ZIRHLI
                || p == TitanPowers.Power.CENE || p == TitanPowers.Power.SAVAS_CEKICI;
    }

    /** Dönüşünce girilecek beden: alınan ilk (bedeni olan) güç. */
    @Nullable
    public static TitanPowers.Power bodyPower(@Nullable MinecraftServer server, UUID id) {
        for (TitanPowers.Power p : powersOf(server, id)) if (hasBody(p)) return p;
        return null;
    }

    public static void inherit(PureTitan titan, List<TitanPowers.Power> taken, @Nullable EntityType<?> eatenType, int eatenJawVariant) {
        MinecraftServer server = titan.getServer();
        if (server == null || !(titan.level() instanceof ServerLevel level)) return;
        TitanPowers powers = TitanPowers.get(server);
        if (taken.isEmpty()) return;
        String names = String.join(", ", taken.stream().map(p -> p.label).toList());

        level.sendParticles(ParticleTypes.CLOUD, titan.getX(), titan.getY() + titan.getBbHeight() * 0.5, titan.getZ(),
                120, titan.getBbWidth(), titan.getBbHeight() * 0.4, titan.getBbWidth(), 0.05);
        level.playSound(null, titan.getX(), titan.getY(), titan.getZ(), sound("titan.steam"), SoundSource.HOSTILE, 4.0F, 0.8F);

        UUID humanId = titan.getHuman();
        ServerPlayer human = humanId != null ? server.getPlayerList().getPlayer(humanId) : null;
        if (human != null && inTitanForm(human)) {
            for (TitanPowers.Power p : taken) powers.set(p, new TitanPowers.Holder(human.getUUID(), false));
            AbilityLoadout.powersChanged(human);
            // DAoT: Çene yeni sahibine yenen kişininkinden farklı rastgele bir varyantla geçer
            if (taken.contains(TitanPowers.Power.CENE)) JawTitan.assignRandomVariant(human, eatenJawVariant);
            if (taken.contains(TitanPowers.Power.SAVAS_CEKICI)) SavasCekiciTitan.assignRandomVariant(human);
            leaveForm(human, false);
            titan.setHuman(null);
            titan.discard();
            human.teleportTo(titan.getX(), titan.getY(), titan.getZ());
            server.getPlayerList().broadcastSystemMessage(Component.literal("§6§l⚡ " + rpName(server, human.getUUID())
                    + " §6bir titan kullanıcısını yiyerek insan haline döndü! §e(" + names + ")"), false);
            return;
        }

        // Yenen köylü hangi türdense (MCA köylüsü dahil) o türde biri doğar
        Entity made = eatenType != null && eatenType != EntityType.VILLAGER ? eatenType.create(level) : null;
        LivingEntity villager = made instanceof LivingEntity l && isVillagerLike(l) ? l : EntityType.VILLAGER.create(level);
        titan.discard();
        if (villager == null) {
            for (TitanPowers.Power p : taken) powers.set(p, null);
            return;
        }
        villager.moveTo(titan.getX(), titan.getY(), titan.getZ(), titan.getYRot(), 0.0F);
        if (villager instanceof net.minecraft.world.entity.Mob mob) {
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), net.minecraft.world.entity.MobSpawnType.CONVERSION, null, null);
            mob.setPersistenceRequired();
        }
        level.addFreshEntity(villager);
        for (TitanPowers.Power p : taken) powers.set(p, new TitanPowers.Holder(villager.getUUID(), true));
        server.getPlayerList().broadcastSystemMessage(Component.literal(
                "§6§l⚡ Bir saf titan, titan gücü taşıyan birini yiyerek insana dönüştü! §e(" + names + ")"), false);
    }

    /** Titan ölünce içindeki insan da ölür. */
    public static void titanDied(PureTitan titan) {
        UUID human = titan.getHuman();
        if (human == null || titan.getServer() == null) return;
        ServerPlayer p = titan.getServer().getPlayerList().getPlayer(human);
        if (p == null || !inTitanForm(p)) return;
        titan.getServer().getPlayerList().broadcastSystemMessage(Component.literal(
                "§8☠ " + rpName(titan.getServer(), human) + " saf titan olarak öldü."), false);
        leaveForm(p, true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = event.getServer();
        int now = server.getTickCount();

        PENDING.removeIf(x -> {
            Entity e = x.level().getEntity(x.entity());
            if (now < x.at()) {
                if (e instanceof LivingEntity living && living.isAlive()) {
                    holdStill(living, x.pos(), now);
                    return false;
                }
                if (e != null) unfreeze(e);
                return e == null && now > x.at() + 200;
            }
            if (e != null) unfreeze(e);
            if (e instanceof LivingEntity living && living.isAlive() && isInjected(living)) transform(living, x.owner());
            return true;
        });

        tickPowerMoves(server, now);
        if (now % 20 == 0) tickAttacks(server);
        if (now % 10 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!inTitanForm(p)) continue;
            if (p.getVehicle() instanceof PureTitan t && t.isHuman(p) && t.isAlive()) {
                if (!p.isInvulnerable()) p.setInvulnerable(true);
                if (!p.hasEffect(MobEffects.INVISIBILITY)) {
                    p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, -1, 0, false, false, false));
                }
                continue;
            }
            List<PureTitan> bodies = p.serverLevel().getEntitiesOfClass(PureTitan.class, p.getBoundingBox().inflate(64.0),
                    t -> t.isAlive() && t.isHuman(p));
            if (!bodies.isEmpty()) {
                p.startRiding(bodies.get(0), true);
            } else {
                leaveForm(p, false);
                p.sendSystemMessage(Component.literal("§7Titan bedenin bulunamadı, insan haline döndün."));
            }
        }
    }

    @SubscribeEvent
    public static void mount(EntityMountEvent event) {
        // Sadece sunucuda: istemcide "eldeki" bilgisi gecikmeli gelir, inişi engellerse canlı ekranda havada/görünmez kalır
        if (event.getLevel().isClientSide()) return;
        if (!event.isDismounting() || !(event.getEntityBeingMounted() instanceof PureTitan t)) return;
        if (t.allowDismount || !t.isAlive() || t.isRemoved()) return;
        Entity rider = event.getEntityMounting();
        if (t.isCarrying(rider)) {
            // Taşınan sahip inmek istedi: düşmesin, titan yere bıraksın
            event.setCanceled(true);
            t.releaseCarry = true;
            return;
        }
        if (t.isHuman(rider) || t.getHeld() == rider.getId()) event.setCanceled(true);
    }

    // Titan halindeki oyuncu hiçbir şey yapamaz
    @SubscribeEvent
    public static void attack(AttackEntityEvent event) {
        if (inTitanForm(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (inTitanForm(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void rightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (inTitanForm(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void leftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (inTitanForm(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void breakBlock(BlockEvent.BreakEvent event) {
        if (inTitanForm(event.getPlayer())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void placeBlock(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() != null && inTitanForm(event.getEntity())) event.setCanceled(true);
    }

    // ---------- Titan emirleri (emir çarkı) ----------

    public static List<PureTitan> owned(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(PureTitan.class, p.getBoundingBox().inflate(160.0),
                t -> t.isAlive() && p.getUUID().equals(t.getOwner()));
    }

    /** Sahibi -> saldırı hedefleri (sırayla). Her titan kendi hedefini PureTitan.orderTarget'ta tutar. */
    private static final Map<UUID, List<UUID>> ATTACKS = new ConcurrentHashMap<>();
    private static final int IGNORE_TICKS = 600;

    private static Component header() {
        return Component.literal("§4§l⚔ Titanlar §8» ");
    }

    static void tell(ServerPlayer p, String text) {
        p.displayClientMessage(header().copy().append(Component.literal(text)), true);
    }

    /** DAoT'taki gibi: emri veren kişinin sesi ve 200 blok içindekilere altın renkli mesaj. */
    static void command(ServerPlayer p, @Nullable SoundEvent sound, float pitch, String text) {
        if (sound != null) {
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, 4.0F, pitch);
        }
        IdentityData.Identity i = IdentityData.get(p.server).of(p.getUUID());
        Component name = i.registered() ? NameStyle.of(i) : Component.literal(p.getGameProfile().getName());
        Component msg = Component.literal("§6§l<").append(name).append(Component.literal("§6§l> " + text));
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other.distanceToSqr(p) <= 200.0 * 200.0) other.sendSystemMessage(msg);
        }
    }

    /** Emrin gideceği titanlardan en az biri seni takip ediyor mu (çarkta "Takibi Bırak" görünür). */
    public static boolean anyFollowing(ServerPlayer p) {
        return TitanControl.commanded(p, false).stream().anyMatch(t -> t.getMode() == PureTitan.FOLLOW);
    }

    /** 8: Dur, 9: Takip / Takibi Bırak, 10: Saldır, 11: Serbest. */
    public static void order(ServerPlayer p, int id) {
        if (id >= 12) {
            TitanControl.order(p, id);
            return;
        }
        List<PureTitan> titans = TitanControl.commanded(p, true);
        if (titans.isEmpty()) return;
        switch (id) {
            case 8 -> {
                stopAttack(p, titans, false);
                titans.forEach(Titans::calm);
                titans.forEach(t -> t.setMode(PureTitan.STAY));
                command(p, sound("command.stop"), 1.0F, "Bekleyin.");
            }
            case 9 -> {
                stopAttack(p, titans, false);
                titans.forEach(Titans::calm);
                if (titans.stream().anyMatch(t -> t.getMode() == PureTitan.FOLLOW)) {
                    titans.forEach(t -> t.setMode(PureTitan.STAY));
                    tell(p, "§fTakibi bıraktık, burada bekliyoruz.");
                } else {
                    titans.forEach(t -> t.setMode(PureTitan.FOLLOW));
                    command(p, SoundEvents.RAVAGER_STUNNED, 0.9F, "Gelin.");
                }
            }
            case 10 -> attackOrder(p, titans);
            case 11 -> {
                stopAttack(p, titans, false);
                titans.forEach(Titans::calm);
                titans.forEach(t -> t.setMode(PureTitan.FREE));
                command(p, sound("command.continue"), 1.0F, "Artık hepiniz hareket edebilirsiniz.");
            }
            default -> {
            }
        }
    }

    /** Saldırı emri için bakılan hedef. Taşınırken kendi titanları hiç hedef olamaz. */
    @Nullable
    private static LivingEntity attackLook(ServerPlayer p) {
        if (p.getVehicle() instanceof PureTitan) {
            LivingEntity e = rayTarget(p, 96.0, true);
            if (e == null && rayTarget(p, 96.0, false) instanceof PureTitan t && p.getUUID().equals(t.getOwner())) {
                p.displayClientMessage(Component.literal("§c✖ Taşınırken kendi titanlarına saldırtamazsın."), true);
            }
            return e;
        }
        LivingEntity seen = lookTarget(p, 96.0);
        return seen == p ? null : seen;
    }

    private static List<UUID> queue(ServerPlayer p) {
        return ATTACKS.computeIfAbsent(p.getUUID(), u -> new ArrayList<>());
    }

    private static void attackOrder(ServerPlayer p, List<PureTitan> titans) {
        final LivingEntity look = attackLook(p);
        if (KurucuEmir.isFounder(look) || look instanceof ShifterTitan founderBody && KurucuEmir.isFounder(founderBody)) {
            p.displayClientMessage(Component.literal("§c✖ Titanların Kurucu'ya saldırmaz."), true);
            return;
        }
        List<UUID> q = queue(p);
        boolean ongoing = titans.stream().anyMatch(PureTitan::isOrdered);

        if (!ongoing) {
            // Emir yokken titanların kendi yakaladıkları: Saldır ile bırakılır
            List<PureTitan> holding = titans.stream().filter(t -> t.getHeld() >= 0).toList();
            if (!holding.isEmpty()) {
                // Elindekine bakarak Saldır: kaldığı yerden yemeye devam eder; boşluğa bakarak: yere bırakır
                List<PureTitan> onLook = look == null ? List.of() : holding.stream().filter(t -> t.getHeld() == look.getId()).toList();
                if (!onLook.isEmpty()) {
                    q.remove(look.getUUID());
                    q.add(0, look.getUUID());
                    onLook.forEach(t -> t.setOrderTarget(look.getUUID()));
                    tell(p, "§fYiyin! §8(§c" + look.getDisplayName().getString() + "§8)");
                    return;
                }
                holding.forEach(t -> t.releaseHeldAndIgnore(IGNORE_TICKS));
                if (look == null) {
                    tell(p, "§fBırakın!");
                    return;
                }
            }
            if (look == null) {
                p.displayClientMessage(Component.literal("§c✖ Saldırılacak bir hedefe bakmıyorsun."), true);
                return;
            }
            q.remove(look.getUUID());
            q.add(0, look.getUUID());
            List<PureTitan> awake = titans.stream().filter(t -> t != look && !t.isSleeping()).toList();
            if (awake.isEmpty()) {
                tell(p, "§7Titanların uyuyor, sadece vurulunca uyanırlar.");
                return;
            }
            for (PureTitan t : awake) assign(t, look);
            command(p, null, 1.0F, "Öldürün: " + look.getDisplayName().getString() + ".");
            tell(p, "§fSaldırın! §8(§c" + look.getDisplayName().getString() + "§8)");
            return;
        }

        // Saldırı sürüyor: hedeflerden birine ya da boşluğa bakmak iptal eder
        boolean lookingAtTarget = look != null && titans.stream().anyMatch(t -> look.getUUID().equals(t.getOrderTarget()));
        if (look == null || lookingAtTarget) {
            stopAttack(p, titans, true);
            tell(p, "§fSaldırıyı bırakın!");
            return;
        }
        // Yeni hedef sıraya eklenir: eli boş titanlar hedefleri paylaşır, yiyenler bitirince sıradakine geçer
        if (!q.contains(look.getUUID())) q.add(look.getUUID());
        distribute(p, titans);
        command(p, null, 1.0F, "Sonra da: " + look.getDisplayName().getString() + ".");
        tell(p, "§fSıradaki: §c" + look.getDisplayName().getString());
    }

    private static void assign(PureTitan t, LivingEntity target) {
        t.setOrderTarget(target.getUUID());
        if (t.getHeld() < 0) t.orderAttack(target);
    }

    /** Eli boş (kimseyi yemeyen) titanları, en az titanın uğraştığı hedefe dağıtır. */
    private static void distribute(ServerPlayer p, List<PureTitan> titans) {
        List<UUID> q = queue(p);
        List<LivingEntity> alive = new ArrayList<>();
        for (UUID id : q) {
            if (p.serverLevel().getEntity(id) instanceof LivingEntity l && l.isAlive() && !l.isDeadOrDying()) alive.add(l);
        }
        if (alive.isEmpty()) return;
        Map<UUID, Integer> count = new HashMap<>();
        for (PureTitan t : titans) {
            if (t.getHeld() >= 0 && t.getOrderTarget() != null) count.merge(t.getOrderTarget(), 1, Integer::sum);
        }
        for (PureTitan t : titans) {
            if (t.getHeld() >= 0 || t.isSleeping() || !t.isOrdered()) continue;
            LivingEntity best = null;
            int bestCount = Integer.MAX_VALUE;
            for (LivingEntity l : alive) {
                if (l == t) continue;
                int c = count.getOrDefault(l.getUUID(), 0);
                if (c < bestCount) {
                    bestCount = c;
                    best = l;
                }
            }
            if (best == null) continue;
            count.merge(best.getUUID(), 1, Integer::sum);
            assign(t, best);
        }
    }

    /** Sıradaki hedeflerden en az titanın uğraştığı. */
    @Nullable
    private static LivingEntity leastBusy(ServerPlayer p, List<PureTitan> titans, PureTitan self) {
        LivingEntity best = null;
        int bestCount = Integer.MAX_VALUE;
        for (UUID id : queue(p)) {
            if (!(p.serverLevel().getEntity(id) instanceof LivingEntity l) || !l.isAlive() || l.isDeadOrDying() || l == self) continue;
            int c = 0;
            for (PureTitan t : titans) if (t != self && id.equals(t.getOrderTarget())) c++;
            if (c < bestCount) {
                bestCount = c;
                best = l;
            }
        }
        return best;
    }

    /**
     * Serbestken kendi bulduğu avı bırakır (emirle verilen saldırı stopAttack ile ayrıca iptal edilir).
     * Av bir süre tekrar kovalanmaz; elindeki kişiyi bırakmaz, sadece bekletir.
     */
    static void calm(PureTitan t) {
        LivingEntity target = t.getTarget();
        if (target == null || t.isOrdered()) return;
        t.ignore(target.getUUID(), IGNORE_TICKS);
        t.setTarget(null);
        t.getNavigation().stop();
    }

    /** Bu titanların saldırı emrini kaldırır. Hiçbir titan saldırmıyorsa hedef sırası da silinir. */
    private static void stopAttack(ServerPlayer p, List<PureTitan> titans, boolean release) {
        for (PureTitan t : titans) {
            UUID target = t.getOrderTarget();
            if (target == null) continue;
            t.setOrderTarget(null);
            if (t.getTarget() != null && t.getTarget().getUUID().equals(target)) t.setTarget(null);
            t.ignore(target, IGNORE_TICKS);
            if (release) t.releaseHeld();
        }
        if (owned(p).stream().noneMatch(PureTitan::isOrdered)) ATTACKS.remove(p.getUUID());
    }

    /** Sahibi bu titanın öldürülmesini emretti mi (diğer titanları ona saldırıyor). */
    public static boolean isCondemned(PureTitan t) {
        UUID owner = t.getOwner();
        List<UUID> q = owner == null ? null : ATTACKS.get(owner);
        return q != null && q.contains(t.getUUID());
    }

    private static void tickAttacks(MinecraftServer server) {
        ATTACKS.entrySet().removeIf(e -> {
            ServerPlayer owner = server.getPlayerList().getPlayer(e.getKey());
            if (owner == null) return true;
            List<UUID> q = e.getValue();
            List<PureTitan> titans = owned(owner);
            // Ölen hedefler sıradan düşer
            boolean killed = q.removeIf(id -> !(owner.serverLevel().getEntity(id) instanceof LivingEntity l) || !l.isAlive() || l.isDeadOrDying());
            if (q.isEmpty()) {
                titans.forEach(t -> t.setOrderTarget(null));
                if (killed) owner.displayClientMessage(header().copy().append(Component.literal("§a✔ Bütün hedefler öldürüldü.")), true);
                return true;
            }
            // Hedefi ölen titanlar (yemeyi bitirenler dahil) en az uğraşılan hedefe geçer
            for (PureTitan t : titans) {
                UUID mine = t.getOrderTarget();
                if (mine != null && !q.contains(mine) && t.getHeld() < 0) {
                    LivingEntity next = leastBusy(owner, titans, t);
                    t.setOrderTarget(next != null ? next.getUUID() : null);
                }
            }
            boolean anyOrdered = false;
            for (PureTitan t : titans) {
                if (!t.isOrdered()) continue;
                anyOrdered = true;
                if (t.getHeld() < 0 && t.getTarget() == null && !t.isSleeping()
                        && owner.serverLevel().getEntity(t.getOrderTarget()) instanceof LivingEntity l && l != t) {
                    t.orderAttack(l);
                }
            }
            if (!anyOrdered) return true;
            if (killed) {
                Entity next = owner.serverLevel().getEntity(q.get(0));
                tell(owner, "§a✔ Hedef öldürüldü. §fSıradaki: §c" + (next != null ? next.getDisplayName().getString() : "?"));
            }
            return false;
        });
    }

    /** Bakılan hedef. Önce kendi titanlarının içinden bakılır, arkada bir şey yoksa kendi titanın seçilir. */
    @Nullable
    private static LivingEntity lookTarget(ServerPlayer p, double range) {
        LivingEntity through = rayTarget(p, range, true);
        return through != null ? through : rayTarget(p, range, false);
    }

    @Nullable
    static LivingEntity rayTarget(ServerPlayer p, double range, boolean skipOwn) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(range));
        AABB box = p.getBoundingBox().expandTowards(p.getLookAngle().scale(range)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, eye, end, box, e -> {
            if (e == p || e.isSpectator() || !e.isPickable()) return false;
            if (!skipOwn) return true;
            Entity root = e instanceof TitanPart part ? part.getParent() : e;
            return !(root instanceof PureTitan t && p.getUUID().equals(t.getOwner()));
        }, range * range);
        if (hit == null) return null;
        Entity e = hit.getEntity();
        if (e instanceof TitanPart part) e = part.getParent();
        return e instanceof LivingEntity l ? l : null;
    }

    // ---------- /titan komutları ----------

    private static int stamina(CommandContext<CommandSourceStack> ctx, boolean fill) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer target = PlayerArg.resolve(ctx, "isim");
        String who = rpName(ctx.getSource().getServer(), target.getUUID());
        if (!ShifterStamina.isShifter(target)) {
            ctx.getSource().sendFailure(Component.literal("Bu oyuncunun titan gücü yok: " + who));
            return 0;
        }
        ShifterStamina.set(target, fill ? ShifterStamina.maxStamina(target) : 0.0F);
        ctx.getSource().sendSuccess(() -> Component.literal(fill ? "§a✔ " + who + " dayanıklılığı dolduruldu."
                : "§a✔ " + who + " dayanıklılığı sıfırlandı, dönüşemez."), true);
        return 1;
    }

    /** /kb titan ... */
    /** Ver, al ve değiştir komutlarında çıkan güçler: sadece bedeni olan titanlar (Muazzam, Dişi, Canavar, Yük henüz yok). */
    static final TitanPowers.Power[] COMMAND_POWERS = {TitanPowers.Power.KURUCU, TitanPowers.Power.SALDIRI,
            TitanPowers.Power.ZIRHLI, TitanPowers.Power.CENE, TitanPowers.Power.SAVAS_CEKICI};

    public static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> titan() {
        var root = Commands.literal("titan").requires(s -> s.hasPermission(2)).executes(ctx -> KbCommands.help(ctx, "titan"));

        // ver <oyuncu|köylü> <güç>
        var ver = Commands.literal("ver");
        PlayerArg.player(ver, "isim", target -> {
            for (TitanPowers.Power pw : COMMAND_POWERS) target.then(Commands.literal(pw.word()).executes(ctx -> addPlayer(ctx, pw)));
            return target;
        });
        PlayerArg.literal(ver, lit -> {
            for (TitanPowers.Power pw : COMMAND_POWERS) lit.then(Commands.literal(pw.word()).executes(ctx -> addVillager(ctx, pw)));
            return lit;
        }, "köylü");
        root.then(ver);

        // al <oyuncu|köylü|güç>
        var al = Commands.literal("al");
        PlayerArg.literal(al, lit -> lit.executes(Titans::removeVillager), "köylü");
        for (TitanPowers.Power pw : COMMAND_POWERS) al.then(Commands.literal(pw.word()).executes(ctx -> removePower(ctx, pw)));
        al.then(Commands.argument("hedef", StringArgumentType.string()).suggests(PlayerArg::suggest).executes(Titans::remove));
        al.then(Commands.literal("@s").executes(Titans::remove));
        al.then(Commands.literal("@p").executes(Titans::remove));
        root.then(al);

        root.then(Commands.literal("kontrol").executes(Titans::list));

        // değiştir <oyuncu> <güç>
        PlayerArg.literal(root, lit -> {
            PlayerArg.player(lit, "isim", target -> {
                for (TitanPowers.Power pw : COMMAND_POWERS) target.then(Commands.literal(pw.word()).executes(ctx -> change(ctx, pw)));
                return target;
            });
            return lit;
        }, "değiştir");

        // varyant [seçim]: kendi titanının görünümü (DAoT /daot shifter variant)
        // Öneriler komutu yazanın gücüne göre: Kurucu eren/ymir, Çene dört varyant, diğerleri sadece varsayılan
        var varyant = Commands.literal("varyant").executes(Titans::listVariants);
        varyant.then(Commands.argument("seçim", StringArgumentType.greedyString()).suggests(Titans::suggestVariants)
                .executes(ctx -> setVariant(ctx, StringArgumentType.getString(ctx, "seçim").trim())));
        root.then(varyant);

        // geridönüştür <oyuncu>
        PlayerArg.literal(root, lit -> {
            PlayerArg.player(lit, "isim", target -> target.executes(Titans::release));
            return lit;
        }, "geridönüştür");

        // çağır <tür>
        PlayerArg.literal(root, lit -> {
            for (TitanKind k : TitanKind.values()) lit.then(Commands.literal(k.id()).executes(ctx -> summon(ctx, k)));
            return lit;
        }, "çağır");

        // enjekte <hedef|köylü> [kaynak]
        var enjekte = Commands.literal("enjekte");
        PlayerArg.player(enjekte, "hedef", target -> {
            target.executes(ctx -> inject(ctx, PlayerArg.resolve(ctx, "hedef"), false));
            PlayerArg.player(target, "kaynak", src -> src.executes(ctx -> inject(ctx, PlayerArg.resolve(ctx, "hedef"), true)));
            return target;
        });
        PlayerArg.literal(enjekte, lit -> {
            lit.executes(ctx -> {
                LivingEntity v = lookedVillager(ctx);
                return v == null ? 0 : inject(ctx, v, false);
            });
            PlayerArg.player(lit, "kaynak", src -> src.executes(ctx -> {
                LivingEntity v = lookedVillager(ctx);
                return v == null ? 0 : inject(ctx, v, true);
            }));
            return lit;
        }, "köylü");
        root.then(enjekte);

        // temizle <hedef|köylü>
        var temizle = Commands.literal("temizle");
        PlayerArg.player(temizle, "hedef", target -> target.executes(ctx -> clean(ctx, PlayerArg.resolve(ctx, "hedef"))));
        PlayerArg.literal(temizle, lit -> lit.executes(ctx -> {
            LivingEntity v = lookedVillager(ctx);
            return v == null ? 0 : clean(ctx, v);
        }), "köylü");
        root.then(temizle);

        // panel: admin titan paneli
        root.then(Commands.literal("panel").executes(ctx -> {
            AdminPanel.open(ctx.getSource().getPlayerOrException());
            return 1;
        }));

        // kristal [saniye]: Kristal Uyku süresi
        root.then(Commands.literal("kristal").executes(ctx -> {
            int sec = TitanPowers.get(ctx.getSource().getServer()).crystalSeconds();
            ctx.getSource().sendSuccess(() -> Component.literal("§bKristal Uyku süresi: §f" + sec + " sn"), false);
            return sec;
        }).then(Commands.argument("saniye", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 3600)).executes(ctx -> {
            int sec = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "saniye");
            TitanPowers.get(ctx.getSource().getServer()).setCrystalSeconds(sec);
            ctx.getSource().sendSuccess(() -> Component.literal("§a✔ Kristal Uyku süresi " + sec + " saniye oldu."), true);
            return sec;
        })));

        // uyanış <oyuncu> aç|kapat: Kurucu'nun Koordinat'ı (kan yemini yerine admin)
        PlayerArg.literal(root, lit -> {
            PlayerArg.player(lit, "isim", target -> {
                target.then(Commands.literal("aç").executes(ctx -> awaken(ctx, true)));
                target.then(Commands.literal("kapat").executes(ctx -> awaken(ctx, false)));
                return target;
            });
            return lit;
        }, "uyanış");

        // dayanıklılık ver|al <oyuncu>: şifter dayanıklılığını fuller ya da sıfırlar
        PlayerArg.literal(root, lit -> {
            var full = Commands.literal("ver");
            PlayerArg.player(full, "isim", target -> target.executes(ctx -> stamina(ctx, true)));
            var empty = Commands.literal("al");
            PlayerArg.player(empty, "isim", target -> target.executes(ctx -> stamina(ctx, false)));
            lit.then(full);
            lit.then(empty);
            return lit;
        }, "dayanıklılık");

        return root;
    }

    private static int summon(CommandContext<CommandSourceStack> ctx, TitanKind kind) throws CommandSyntaxException {
        ServerLevel level = ctx.getSource().getLevel();
        Vec3 at = ctx.getSource().getPosition();
        if (ctx.getSource().getEntity() instanceof ServerPlayer p) {
            // Baktığın yere (en fazla 48 blok), yoksa birkaç blok önüne
            net.minecraft.world.phys.HitResult hit = p.pick(48.0, 1.0F, false);
            at = hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? hit.getLocation()
                    : p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(4.0 + kind.width));
        }
        PureTitan titan = KesifBirligi.PURE_TITAN.get().create(level);
        if (titan == null) return 0;
        titan.setKind(kind);
        titan.setVariant(level.random.nextInt(kind.textures.length));
        float yaw = ctx.getSource().getEntity() != null ? ctx.getSource().getEntity().getYRot() + 180.0F : 0.0F;
        titan.moveTo(at.x, at.y, at.z, yaw, 0.0F);
        titan.yBodyRot = yaw;
        titan.yHeadRot = yaw;
        level.addFreshEntity(titan);
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + kind.display + " çağrıldı."), true);
        return 1;
    }

    /** Hedefe kaynağın omurilik sıvısını doğrudan enjekte eder (şırıngayla aynı sonuç). */
    private static int inject(CommandContext<CommandSourceStack> ctx, LivingEntity target, boolean withSource) throws CommandSyntaxException {
        MinecraftServer server = ctx.getSource().getServer();
        ServerPlayer source = withSource ? PlayerArg.resolve(ctx, "kaynak") : null;
        String error = commandInjectError(server, target);
        if (error != null) {
            ctx.getSource().sendFailure(Component.literal(error));
            return 0;
        }
        target.addTag(INJECTED);
        if (source != null) {
            target.addTag(SRC + source.getUUID());
            boolean royal = IdentityData.get(server).of(source.getUUID()).blood() == Bloodline.ROYAL;
            if (royal || TitanPowers.get(server).holds(source.getUUID())) target.addTag(OWNER + source.getUUID());
        }
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1.0F, 0.8F);
        if (target instanceof ServerPlayer victim) victim.sendSystemMessage(Component.literal("§4💉 Sana omurilik sıvısı enjekte edildi..."));
        String who = target instanceof ServerPlayer tp ? rpName(server, tp.getUUID()) : "Köylü";
        String from = source == null ? "kimsesiz sıvı" : rpName(server, source.getUUID()) + "'in sıvısı";
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + who + " enjekte edildi §7(" + from + ")"), true);
        return 1;
    }

    private static String commandInjectError(MinecraftServer server, LivingEntity t) {
        if (!(t instanceof Player || isVillagerLike(t))) return "Sadece oyunculara ve köylülere enjekte edilebilir.";
        if (TitanPowers.get(server).holds(t.getUUID())) return "Zaten titan gücüne sahip.";
        if (isInjected(t)) return "Zaten enjekte edilmiş. Önce /kb titan temizle ile temizle.";
        if (inTitanForm(t)) return "Zaten bir titan.";
        if (t instanceof Player && IdentityData.get(server).of(t.getUUID()).blood() == Bloodline.ACKERMAN) {
            return "Ackerman'lar titana dönüşemez.";
        }
        return null;
    }

    private static int clean(CommandContext<CommandSourceStack> ctx, LivingEntity target) {
        if (!isInjected(target)) {
            ctx.getSource().sendFailure(Component.literal("Bu kişide omurilik sıvısı yok."));
            return 0;
        }
        clearInjection(target);
        if (target instanceof ServerPlayer victim) victim.sendSystemMessage(Component.literal("§a✔ Vücudundaki omurilik sıvısı temizlendi."));
        String who = target instanceof ServerPlayer tp ? rpName(tp.server, tp.getUUID()) : "Köylü";
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + who + " temizlendi, artık titana dönüşmeyecek."), true);
        return 1;
    }

    private static int rename(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        PureTitan t = TitanControl.looked(p);
        if (t == null) {
            ctx.getSource().sendFailure(Component.literal("Titanlarından birine bakarak yaz."));
            return 0;
        }
        String clean = name.replaceAll("§.", "").trim();
        TitanControl.name(p, t, clean.length() > 24 ? clean.substring(0, 24) : clean);
        return 1;
    }

    /** Varyant önerileri: sadece komutu yazanın gücünün varyantları. */
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestVariants(
            CommandContext<CommandSourceStack> ctx, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        if (!(ctx.getSource().getEntity() instanceof ServerPlayer p)) return b.buildFuture();
        List<TitanPowers.Power> held = powersOf(p.server, p.getUUID());
        if (held.isEmpty()) return b.buildFuture();
        List<String> options = new ArrayList<>();
        if (held.contains(TitanPowers.Power.CENE)) options.addAll(Arrays.asList(JawTitan.VARIANT_IDS));
        if (held.contains(TitanPowers.Power.KURUCU)) options.addAll(List.of("eren", "ymir"));
        if (held.contains(TitanPowers.Power.SAVAS_CEKICI)) options.addAll(Arrays.asList(SavasCekiciTitan.VARIANT_IDS));
        if (options.isEmpty()) options.add(DEFAULT_VARIANT);
        return SharedSuggestionProvider.suggest(options, b);
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestPowers(
            CommandContext<CommandSourceStack> ctx, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return SharedSuggestionProvider.suggest(Arrays.stream(TitanPowers.Power.values()).map(p -> p.id), b);
    }

    @Nullable
    private static TitanPowers.Power power(CommandContext<CommandSourceStack> ctx) {
        TitanPowers.Power power = TitanPowers.Power.byId(StringArgumentType.getString(ctx, "titan"));
        if (power == null) ctx.getSource().sendFailure(Component.literal("Böyle bir titan yok. Seçenekler: "
                + String.join(", ", Arrays.stream(TitanPowers.Power.values()).map(p -> p.id).toList())));
        return power;
    }

    private static boolean free(CommandContext<CommandSourceStack> ctx, TitanPowers powers, TitanPowers.Power power) {
        TitanPowers.Holder h = powers.map.get(power);
        if (h == null) return true;
        ctx.getSource().sendFailure(Component.literal(power.label + " zaten " + holderName(ctx.getSource().getServer(), h)
                + " üzerinde. Önce /kb titan al ile kaldır."));
        return false;
    }

    /** Herkeste en fazla bir güç: zaten gücü olana ikincisi verilmez. */
    private static boolean single(CommandContext<CommandSourceStack> ctx, UUID id, String who) {
        List<TitanPowers.Power> held = powersOf(ctx.getSource().getServer(), id);
        if (held.isEmpty()) return true;
        ctx.getSource().sendFailure(Component.literal(who + " zaten " + held.get(0).label
                + " gücüne sahip. Değiştirmek için /kb titan değiştir kullan."));
        return false;
    }

    /** /kb titan değiştir <oyuncu> <güç>: mevcut gücü alır, yenisini verir. Titan halindeyse önce insana döner. */
    private static int change(CommandContext<CommandSourceStack> ctx, TitanPowers.Power power) throws CommandSyntaxException {
        ServerPlayer target = PlayerArg.resolve(ctx, "isim");
        MinecraftServer server = ctx.getSource().getServer();
        TitanPowers powers = TitanPowers.get(server);
        String name = rpName(server, target.getUUID());
        List<TitanPowers.Power> held = powersOf(server, target.getUUID());
        if (held.size() == 1 && held.get(0) == power) {
            ctx.getSource().sendFailure(Component.literal(name + " zaten " + power.label + " gücüne sahip."));
            return 0;
        }
        TitanPowers.Holder owner = powers.map.get(power);
        if (owner != null && !owner.id().equals(target.getUUID())) {
            ctx.getSource().sendFailure(Component.literal(power.label + " zaten " + holderName(server, owner)
                    + " üzerinde. Önce /kb titan al ile kaldır."));
            return 0;
        }
        // Titan kullanıcısı bedenindeyse orada kalır (yeni güç bir sonraki dönüşümde); saf titan halindeyse insana döner
        boolean staysInBody = target.getVehicle() instanceof ShifterTitan shifter && shifter.isShifter(target);
        if (!staysInBody && inTitanForm(target)) {
            Entity vehicle = target.getVehicle();
            leaveForm(target, false);
            if (vehicle instanceof PureTitan t) {
                t.setHuman(null);
                t.discard();
            }
        }
        String old = held.isEmpty() ? "gücü yoktu" : held.get(0).label;
        powers.removeAll(target.getUUID());
        powers.set(power, new TitanPowers.Holder(target.getUUID(), false));
        AbilityLoadout.powersChanged(target);
        if (ShifterStamina.isShifter(target)) {
            ShifterStamina.set(target, Math.min(ShifterStamina.get(target), ShifterStamina.maxStamina(target)));
        }
        String note = power == TitanPowers.Power.CENE ? " §7(" + JawTitan.assignRandomVariant(target, -1) + ")"
                : power == TitanPowers.Power.SAVAS_CEKICI ? " §7(" + SavasCekiciTitan.assignRandomVariant(target) + ")" : "";
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + name + ": §7" + old + " §a→ §6" + power.label + note), true);
        target.sendSystemMessage(Component.literal("§6⚡ Titan gücün değişti: artık " + power.label + "."
                + (staysInBody ? " §7(Bu bedenden çıkınca bir sonraki dönüşümünde geçerli.)" : "")));
        return 1;
    }

    private static int addPlayer(CommandContext<CommandSourceStack> ctx, TitanPowers.Power power) throws CommandSyntaxException {
        ServerPlayer target = PlayerArg.resolve(ctx, "isim");
        TitanPowers powers = TitanPowers.get(ctx.getSource().getServer());
        if (!free(ctx, powers, power)) return 0;
        boolean extra = !powersOf(target.server, target.getUUID()).isEmpty();
        powers.set(power, new TitanPowers.Holder(target.getUUID(), false));
        AbilityLoadout.powersChanged(target);
        String name = rpName(target.server, target.getUUID());
        String note = power == TitanPowers.Power.CENE ? " §7(" + JawTitan.assignRandomVariant(target, -1) + ")"
                : power == TitanPowers.Power.SAVAS_CEKICI ? " §7(" + SavasCekiciTitan.assignRandomVariant(target) + ")" : "";
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + name + " artık §6" + power.label + "§a gücüne sahip."
                + (extra ? " §7(ek güç)" : "") + note), true);
        target.sendSystemMessage(Component.literal("§6⚡ " + power.label + " gücü sana geçti."
                + (extra ? " §7Yeteneklerini yetenek ekranından (K) yerleştirebilirsin." : "")));
        return 1;
    }

    @Nullable
    private static LivingEntity lookedVillager(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        LivingEntity e = lookTarget(p, 8.0);
        if (e != null && isVillagerLike(e)) return e;
        ctx.getSource().sendFailure(Component.literal("Bir köylüye bakarak yaz (en fazla 8 blok)."));
        return null;
    }

    private static int addVillager(CommandContext<CommandSourceStack> ctx, TitanPowers.Power power) throws CommandSyntaxException {
        LivingEntity v = lookedVillager(ctx);
        if (v == null) return 0;
        TitanPowers powers = TitanPowers.get(ctx.getSource().getServer());
        if (!free(ctx, powers, power)) return 0;
        if (!single(ctx, v.getUUID(), "Bu köylü")) return 0;
        powers.set(power, new TitanPowers.Holder(v.getUUID(), true));
        if (v instanceof net.minecraft.world.entity.Mob mob) mob.setPersistenceRequired();
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ Köylü artık §6" + power.label + "§a gücüne sahip."), true);
        return 1;
    }

    private static int removeVillager(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        LivingEntity v = lookedVillager(ctx);
        if (v == null) return 0;
        int n = TitanPowers.get(ctx.getSource().getServer()).removeAll(v.getUUID());
        if (n == 0) {
            ctx.getSource().sendFailure(Component.literal("Bu köylüde titan gücü yok."));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ Köylünün titan gücü kaldırıldı."), true);
        return n;
    }

    private static final String DEFAULT_VARIANT = "varsayılan";

    private static int listVariants(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        List<TitanPowers.Power> held = powersOf(p.server, p.getUUID());
        if (held.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("Bir titan gücün yok."));
            return 0;
        }
        if (held.contains(TitanPowers.Power.CENE)) {
            int current = JawTitan.variantOf(p);
            StringBuilder sb = new StringBuilder("§6" + TitanPowers.Power.CENE.label + " varyantları: §f");
            for (int i = 0; i < JawTitan.VARIANT_IDS.length; i++) {
                if (i > 0) sb.append(", ");
                sb.append(JawTitan.VARIANT_IDS[i]);
                if (i == current) sb.append(" §7(şu anki)§f");
            }
            String msg = sb.toString();
            ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
            return JawTitan.VARIANT_IDS.length;
        }
        if (held.contains(TitanPowers.Power.KURUCU)) {
            boolean ymir = p.getTags().contains(KurucuEmir.YMIR_TAG);
            boolean royal = KurucuEmir.isRoyal(p);
            String msg = "§6" + TitanPowers.Power.KURUCU.label + " varyantları: §feren" + (ymir ? "" : " §7(şu anki)") + "§f, ymir"
                    + (ymir ? " §7(şu anki)" : "") + (royal ? "" : "\n§7Koordinat uyanmadı: her zaman 15 blokluk Kurucu Titan'a dönüşürsün.");
            ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
            return 2;
        }
        if (held.contains(TitanPowers.Power.SAVAS_CEKICI)) {
            String msg = savasVariants(p);
            ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
            return 2;
        }
        String label = held.get(0).label;
        ctx.getSource().sendSuccess(() -> Component.literal("§6" + label + " varyantları: §f" + DEFAULT_VARIANT + " §7(şu anki)"), false);
        return 1;
    }

    private static String savasVariants(ServerPlayer p) {
        int current = SavasCekiciTitan.variantOf(p);
        boolean founder = powersOf(p.server, p.getUUID()).contains(TitanPowers.Power.KURUCU);
        return "§6" + TitanPowers.Power.SAVAS_CEKICI.label + " varyantları: §fnormal" + (current == 0 ? " §7(seçili)" : "") + "§f, ii"
                + (current == 1 ? " §7(seçili)" : "") + (founder ? "\n§7Kurucu gücün olduğu için Savaş Çekici bedenine hep III ile dönüşürsün." : "");
    }

    private static int awaken(CommandContext<CommandSourceStack> ctx, boolean on) throws CommandSyntaxException {
        ServerPlayer target = PlayerArg.resolve(ctx, "isim");
        MinecraftServer server = target.server;
        if (!powersOf(server, target.getUUID()).contains(TitanPowers.Power.KURUCU)) {
            ctx.getSource().sendFailure(Component.literal(rpName(server, target.getUUID()) + " Kurucu Titan gücünü taşımıyor."));
            return 0;
        }
        TitanPowers powers = TitanPowers.get(server);
        if (on) {
            if (powers.awakened(target.getUUID())) {
                ctx.getSource().sendFailure(Component.literal("Koordinat zaten uyanmış."));
                return 0;
            }
            BloodOath.awaken(target, null);
        } else {
            if (!powers.awakened(target.getUUID())) {
                ctx.getSource().sendFailure(Component.literal("Koordinat zaten uyanmamış."
                        + (KurucuEmir.isRoyal(target) ? " (Kraliyet kanı olduğu için Kurucu'nun güçleri zaten açık.)" : "")));
                return 0;
            }
            powers.setAwakened(null);
            AbilityLoadout.sync(target);
            target.displayClientMessage(Component.literal("§7Koordinat uykuya daldı."), false);
        }
        String name = rpName(server, target.getUUID());
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + name + " için Koordinat " + (on ? "uyandırıldı." : "kapatıldı.")), true);
        return 1;
    }

    private static int setVariant(CommandContext<CommandSourceStack> ctx, String variant) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        List<TitanPowers.Power> held = powersOf(p.server, p.getUUID());
        if (held.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("Bir titan gücün yok."));
            return 0;
        }
        int savas = Arrays.asList(SavasCekiciTitan.VARIANT_IDS).indexOf(variant);
        if (savas >= 0 && held.contains(TitanPowers.Power.SAVAS_CEKICI)) {
            SavasCekiciTitan.setVariantTag(p, savas);
            boolean founder = held.contains(TitanPowers.Power.KURUCU);
            ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + TitanPowers.Power.SAVAS_CEKICI.label + " varyantı " + variant + " olarak ayarlandı."
                    + (founder ? " §7(Kurucu gücün olduğu için yine III ile dönüşürsün.)" : "")), false);
            return 1;
        }
        if (held.contains(TitanPowers.Power.CENE) && (Arrays.asList(JawTitan.VARIANT_IDS).contains(variant)
                || !held.contains(TitanPowers.Power.KURUCU) && !held.contains(TitanPowers.Power.SAVAS_CEKICI))) {
            int index = Arrays.asList(JawTitan.VARIANT_IDS).indexOf(variant);
            if (index < 0) {
                ctx.getSource().sendFailure(Component.literal("Bilinmeyen " + TitanPowers.Power.CENE.label + " varyantı. Seçenekler: "
                        + String.join(", ", JawTitan.VARIANT_IDS)));
                return 0;
            }
            JawTitan.setVariantTag(p, index);
            ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + TitanPowers.Power.CENE.label + " varyantı " + variant + " olarak ayarlandı."), false);
            return 1;
        }
        if (held.contains(TitanPowers.Power.KURUCU) && (variant.equals("eren") || variant.equals("ymir") || !held.contains(TitanPowers.Power.SAVAS_CEKICI))) {
            if (!variant.equals("eren") && !variant.equals("ymir")) {
                ctx.getSource().sendFailure(Component.literal("Bilinmeyen " + TitanPowers.Power.KURUCU.label + " varyantı. Seçenekler: eren, ymir"));
                return 0;
            }
            if (variant.equals("ymir")) p.addTag(KurucuEmir.YMIR_TAG);
            else p.removeTag(KurucuEmir.YMIR_TAG);
            AbilityLoadout.sync(p);
            boolean royal = KurucuEmir.isRoyal(p);
            ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + TitanPowers.Power.KURUCU.label + " varyantı " + variant + " olarak ayarlandı."
                    + (royal ? "" : " §7(Koordinat uyanmadığı için yine 15 blokluk Kurucu Titan'a dönüşürsün.)")), false);
            return 1;
        }
        if (held.contains(TitanPowers.Power.SAVAS_CEKICI)) {
            ctx.getSource().sendFailure(Component.literal("Bilinmeyen " + TitanPowers.Power.SAVAS_CEKICI.label + " varyantı. Seçenekler: "
                    + String.join(", ", SavasCekiciTitan.VARIANT_IDS)));
            return 0;
        }
        String label = held.get(0).label;
        if (!DEFAULT_VARIANT.equals(variant)) {
            ctx.getSource().sendFailure(Component.literal("Bilinmeyen " + label + " varyantı. Seçenekler: " + DEFAULT_VARIANT));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + label + " varyantı " + DEFAULT_VARIANT + " olarak ayarlandı."), false);
        return 1;
    }

    private static int removePower(CommandContext<CommandSourceStack> ctx, TitanPowers.Power power) {
        TitanPowers powers = TitanPowers.get(ctx.getSource().getServer());
        if (powers.map.get(power) == null) {
            ctx.getSource().sendFailure(Component.literal(power.label + " zaten kimsede değil."));
            return 0;
        }
        UUID holderId = powers.map.get(power).id();
        powers.set(power, null);
        ServerPlayer holder = ctx.getSource().getServer().getPlayerList().getPlayer(holderId);
        if (holder != null) AbilityLoadout.powersChanged(holder);
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + power.label + " gücü kaldırıldı."), true);
        return 1;
    }

    private static int remove(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        TitanPowers powers = TitanPowers.get(ctx.getSource().getServer());
        ServerPlayer target = PlayerArg.resolve(ctx, "hedef");
        int n = powers.removeAll(target.getUUID());
        AbilityLoadout.powersChanged(target);
        if (n == 0) {
            ctx.getSource().sendFailure(Component.literal("Bu oyuncuda titan gücü yok."));
            return 0;
        }
        String name = rpName(target.server, target.getUUID());
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + name + " artık titan gücüne sahip değil."), true);
        return n;
    }

    private static String holderName(MinecraftServer server, TitanPowers.Holder h) {
        if (!h.villager()) return rpName(server, h.id());
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(h.id());
            if (e != null) {
                String name = e.hasCustomName() ? e.getCustomName().getString() + ", " : "";
                return "bir köylüde (" + name + e.getBlockX() + " " + e.getBlockY() + " " + e.getBlockZ() + ")";
            }
        }
        return "bir köylüde (uzakta)";
    }

    /** Güç sahibi köylü dünyadan kalıcı olarak kaybolursa (zombileşme, /kill, despawn) güç boşa düşer. */
    @SubscribeEvent
    public static void leave(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {
        Entity e = event.getEntity();
        if (event.getLevel().isClientSide() || e instanceof Player || e.getServer() == null) return;
        Entity.RemovalReason reason = e.getRemovalReason();
        if (reason == null || !reason.shouldDestroy()) return;
        TitanPowers powers = TitanPowers.get(e.getServer());
        if (!powers.holds(e.getUUID())) return;
        if (reason == Entity.RemovalReason.KILLED || !(e.level() instanceof ServerLevel level)) {
            powers.removeAll(e.getUUID());
            return;
        }
        // Ölmeden silindi (MCA köylüyü kendi köylüsüyle değiştirirken böyle yapar): güç, yerine gelen köylüye geçer
        MOVES.add(new PowerMove(e.getUUID(), level, e.position(), e.getServer().getTickCount() + 10));
    }

    private record PowerMove(UUID from, ServerLevel level, net.minecraft.world.phys.Vec3 pos, int until) {}

    private static final List<PowerMove> MOVES = new ArrayList<>();

    private static void tickPowerMoves(MinecraftServer server, int now) {
        if (MOVES.isEmpty()) return;
        TitanPowers powers = TitanPowers.get(server);
        MOVES.removeIf(m -> {
            if (!powers.holds(m.from())) return true;
            AABB box = new AABB(m.pos(), m.pos()).inflate(2.0);
            for (LivingEntity c : m.level().getEntitiesOfClass(LivingEntity.class, box,
                    c -> c.isAlive() && isVillagerLike(c) && !c.getUUID().equals(m.from()) && !powers.holds(c.getUUID()))) {
                for (TitanPowers.Power p : powersOf(server, m.from())) powers.set(p, new TitanPowers.Holder(c.getUUID(), true));
                if (c instanceof net.minecraft.world.entity.Mob mob) mob.setPersistenceRequired();
                return true;
            }
            if (now < m.until()) return false;
            powers.removeAll(m.from());
            return true;
        });
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        TitanPowers powers = TitanPowers.get(server);
        StringBuilder sb = new StringBuilder("§6§l⚡ Titan Güçleri");
        for (TitanPowers.Power p : TitanPowers.Power.values()) {
            TitanPowers.Holder h = powers.map.get(p);
            sb.append("\n§e").append(p.label).append("§7: ").append(h == null ? "§8boşta" : "§f" + holderName(server, h));
        }
        sb.append("\n§6§l💉 Enjekte edilmişler");
        int count = 0;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity e : level.getAllEntities()) {
                if (!(e instanceof LivingEntity l) || !isInjected(l) || !l.isAlive()) continue;
                count++;
                String who = l instanceof ServerPlayer sp ? rpName(server, sp.getUUID())
                        : "Köylü (" + l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ() + ")";
                UUID src = tagUuid(l, SRC);
                sb.append("\n§f").append(who).append("§7: ").append(src == null ? "§8kimsesiz sıvı" : "§f" + rpName(server, src) + "'in sıvısı");
                if (tagUuid(l, OWNER) != null) sb.append(" §6(dönüşünce onun titanı olur)");
                if (isTransforming(l)) sb.append(" §c(dönüşüyor)");
            }
        }
        if (count == 0) sb.append("\n§8Kimse yok.");
        String text = sb.toString();
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    /** OP: titana dönüşmüş oyuncuyu insan haline geri getirir, titan buharlaşır. */
    private static int release(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer target = PlayerArg.resolve(ctx, "isim");
        if (!inTitanForm(target)) {
            ctx.getSource().sendFailure(Component.literal("Bu oyuncu titan halinde değil."));
            return 0;
        }
        Entity vehicle = target.getVehicle();
        leaveForm(target, false);
        if (vehicle instanceof PureTitan t) {
            t.setHuman(null);
            target.serverLevel().sendParticles(ParticleTypes.CLOUD, t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(),
                    80, t.getBbWidth(), t.getBbHeight() * 0.4, t.getBbWidth(), 0.05);
            t.discard();
        }
        String name = rpName(target.server, target.getUUID());
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ " + name + " insan haline döndü."), true);
        return 1;
    }
}
