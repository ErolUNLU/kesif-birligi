package com.kesifbirligi;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * Kristal Uyku (DAoT FemaleCrystalShellEntity): titan kullanıcısı ensede kristale kapanır. İçindeki görünmez ve
 * hasarsızdır, yenemez, gücü alınamaz; süre bitince kristal kırılır. İnsan halindeki biri eğilip sağ tıklayarak sırtına alır.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class KristalUyku extends Entity implements GeoEntity {
    public static final String TAG = "kb_kristal_uyku";
    private static final EntityDataAccessor<Optional<UUID>> SHIFTER = SynchedEntityData.defineId(KristalUyku.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> REMAINING = SynchedEntityData.defineId(KristalUyku.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CARRIER = SynchedEntityData.defineId(KristalUyku.class, EntityDataSerializers.INT);
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private boolean shattering;

    public KristalUyku(EntityType<?> type, Level level) {
        super(type, level);
        blocksBuilding = false;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(SHIFTER, Optional.empty());
        entityData.define(REMAINING, 1200);
        entityData.define(CARRIER, -1);
    }

    @Nullable
    public UUID shifter() {
        return entityData.get(SHIFTER).orElse(null);
    }

    public void setShifter(@Nullable UUID id) {
        entityData.set(SHIFTER, Optional.ofNullable(id));
    }

    public int remaining() {
        return entityData.get(REMAINING);
    }

    public void setRemaining(int ticks) {
        entityData.set(REMAINING, ticks);
    }

    public int carrierId() {
        return entityData.get(CARRIER);
    }

    public boolean isShattering() {
        return shattering;
    }

    // ---------- Kapanma ----------

    /** Yetenek: titan halindeyken basınca titan çöker, kullanıcı ensede kristale kapanır. */
    public static void seal(ServerPlayer p, ShifterTitan titan) {
        if (titan.isDefeated() || titan.isTransforming() || titan.isDismounting() || !(titan.level() instanceof ServerLevel sl)) return;
        if (!Titans.hasHardening(p)) {
            p.sendSystemMessage(Component.literal("§cKristal Uyku için önce Zırh İksiri içmelisin."));
            return;
        }
        double yaw = Math.toRadians(titan.getYRot());
        double back = titan.getBbWidth() * 0.25;
        double x = titan.getX() + Math.sin(yaw) * back;
        double y = titan.getY() + titan.getBbHeight() * 0.85;
        double z = titan.getZ() - Math.cos(yaw) * back;
        titan.collapseSpent();
        if (p.getVehicle() != null) p.stopRiding();
        KristalUyku crystal = KesifBirligi.CRYSTAL_SLEEP.get().create(sl);
        if (crystal == null) return;
        crystal.moveTo(x, y, z, titan.getYRot(), 0.0F);
        crystal.setShifter(p.getUUID());
        crystal.setRemaining(TitanPowers.get(p.server).crystalSeconds() * 20);
        sl.addFreshEntity(crystal);
        p.startRiding(crystal, true);
        p.setInvisible(true);
        p.setInvulnerable(true);
        p.addTag(TAG);
        p.fallDistance = 0.0F;
        sl.playSound(null, x, y, z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 3.0F, 0.4F);
        sl.playSound(null, x, y, z, SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.PLAYERS, 4.0F, 0.6F);
        sl.sendParticles(ParticleTypes.END_ROD, x, y + 1.0, z, 40, 1.0, 1.5, 1.0, 0.02);
        sl.sendParticles(ParticleTypes.CLOUD, x, y + 0.5, z, 20, 0.8, 1.2, 0.8, 0.03);
    }

    /** Bu oyuncu kristalde mi (saf titan elleyemez, gücü alınamaz). */
    public static boolean sealed(Entity e) {
        return e.getVehicle() instanceof KristalUyku || e.getTags().contains(TAG);
    }

    // ---------- Tik ----------

    @Override
    public void tick() {
        super.tick();
        Entity carrier = carrierId() >= 0 ? level().getEntity(carrierId()) : null;
        if (carrier instanceof Player c && c.isAlive() && !(c.getVehicle() instanceof ShifterTitan)) {
            // Sırtında: taşıyanın arkasında durur
            double yaw = Math.toRadians(c.getYRot());
            setPos(c.getX() + Math.sin(yaw) * 0.9, c.getY() + 0.1, c.getZ() - Math.cos(yaw) * 0.9);
            setYRot(c.getYRot());
            setDeltaMovement(Vec3.ZERO);
            if (!level().isClientSide() && tickCount % 10 == 0) {
                c.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1, false, false, true));
                c.setSprinting(false);
            }
        } else {
            if (carrierId() >= 0 && !level().isClientSide()) entityData.set(CARRIER, -1);
            if (!isNoGravity()) setDeltaMovement(getDeltaMovement().add(0.0, -0.04, 0.0));
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(onGround() ? getDeltaMovement().multiply(0.5, 0.0, 0.5) : getDeltaMovement().scale(0.98));
        }
        if (level().isClientSide()) return;
        UUID id = shifter();
        if (id == null) {
            discard();
            return;
        }
        ServerPlayer p = getServer() == null ? null : getServer().getPlayerList().getPlayer(id);
        // Oyunda değilken süre durur (oyundan çıkıp girince kaldığı yerden devam eder)
        if (p == null) return;
        if (p.level() != level()) return;
        if (p.getVehicle() != this) p.startRiding(this, true);
        p.setInvisible(true);
        p.setInvulnerable(true);
        p.fallDistance = 0.0F;
        int left = remaining();
        p.displayClientMessage(Component.literal("§b❄ Kristal Uyku (" + Math.max(0, (left + 19) / 20) + ")"), true);
        setRemaining(--left);
        if (left > 0 && left <= 200) {
            int interval = left <= 60 ? 10 : 30;
            if (left % interval == 0) {
                float pitch = 0.6F + (1.0F - left / 200.0F) * 0.8F;
                level().playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1.5F, pitch);
                ((ServerLevel) level()).sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 1.5, getZ(), 5, 0.5, 0.8, 0.5, 0.01);
            }
        }
        if (left <= 0) shatter(p);
    }

    /** Panelden: bu oyuncunun kristali kırılır (çevrimdışıysa girişte kristalden çıkar). */
    public static boolean breakFor(net.minecraft.server.MinecraftServer server, java.util.UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            for (KristalUyku c : level.getEntities(KesifBirligi.CRYSTAL_SLEEP.get(), c -> id.equals(c.shifter()))) {
                c.shatter(server.getPlayerList().getPlayer(id));
                return true;
            }
        }
        return false;
    }

    /** Süre bitti: kristal kırılır, içindeki çıkar. */
    private void shatter(@Nullable ServerPlayer p) {
        if (!(level() instanceof ServerLevel sl)) return;
        shattering = true;
        if (p != null) release(p, position());
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 3.0F, 0.5F);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 3.0F, 0.7F);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 1.5, getZ(), 60, 1.5, 2.0, 1.5, 0.05);
        sl.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1.0, getZ(), 30, 1.0, 1.5, 1.0, 0.08);
        discard();
    }

    private static void release(ServerPlayer p, Vec3 at) {
        p.removeTag(TAG);
        p.stopRiding();
        p.setInvisible(false);
        p.setInvulnerable(p.isCreative() || p.isSpectator());
        p.teleportTo(at.x, at.y, at.z);
        p.displayClientMessage(Component.literal("§bKristal kırıldı!"), true);
    }

    // ---------- Taşıma ----------

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()) return InteractionResult.PASS;
        if (player.getUUID().equals(shifter()) || player.getVehicle() instanceof ShifterTitan || Titans.inTitanForm(player)) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (carrierId() == player.getId()) {
            // Önüne bırakır
            entityData.set(CARRIER, -1);
            double yaw = Math.toRadians(player.getYRot());
            setPos(player.getX() - Math.sin(yaw) * 2.0, player.getY(), player.getZ() + Math.cos(yaw) * 2.0);
            player.displayClientMessage(Component.literal("§7Kristali yere bıraktın."), true);
        } else if (carrierId() < 0) {
            entityData.set(CARRIER, player.getId());
            player.displayClientMessage(Component.literal("§bKristali sırtına aldın. §7(Bırakmak için eğilip sağ tıkla)"), true);
        }
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_STEP, SoundSource.PLAYERS, 1.5F, 0.6F);
        return InteractionResult.CONSUME;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty();
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        move.accept(passenger, getX(), getY() + 1.0, getZ());
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 65536.0;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Shifter")) setShifter(tag.getUUID("Shifter"));
        if (tag.contains("Remaining")) setRemaining(tag.getInt("Remaining"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        UUID id = shifter();
        if (id != null) tag.putUUID("Shifter", id);
        tag.putInt("Remaining", remaining());
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    // ---------- Olaylar ----------

    /** Kristaldeki kendi kendine inemez (Shift ile). */
    /** Kristalin içindeki konuşamaz (sohbet engellenir). */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void chat(net.minecraftforge.event.ServerChatEvent event) {
        ServerPlayer p = event.getPlayer();
        if (p != null && sealed(p)) {
            event.setCanceled(true);
            p.displayClientMessage(Component.literal("§b✖ Kristalin içindesin, konuşamazsın."), true);
        }
    }

    @SubscribeEvent
    public static void mount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof KristalUyku crystal && !crystal.isShattering()
                && !crystal.isRemoved() && event.getEntityMounting() instanceof ServerPlayer p && p.getUUID().equals(crystal.shifter())) {
            event.setCanceled(true);
        }
    }

    /** Kristal yok olduysa (admin vb.) oyuncunun kristal hali temizlenir. */
    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        // Girişten sonra kristalin yüklenmesi için 10 saniye beklenir
        if (!p.getTags().contains(TAG) || p.getVehicle() instanceof KristalUyku) return;
        for (KristalUyku c : p.serverLevel().getEntitiesOfClass(KristalUyku.class, new AABB(p.blockPosition()).inflate(64.0))) {
            if (p.getUUID().equals(c.shifter())) {
                p.startRiding(c, true);
                return;
            }
        }
        if (p.tickCount > 200) release(p, p.position());
    }

    /** /kill gibi kesin bir ölümde kristal de kaybolur. */
    @SubscribeEvent
    public static void death(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.getTags().contains(TAG)) return;
        if (p.getVehicle() instanceof KristalUyku c) c.discard();
        p.removeTag(TAG);
        p.setInvisible(false);
    }
}
