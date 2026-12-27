package com.kesifbirligi;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.core.animation.RawAnimation;

/**
 * Spring DAoT eklentisi Founding2TitanEntity (Eren'in Kurucu Titanı): aynı model 4,67 kat büyük çizilir (yaklaşık 70 blok),
 * kırmızı deri; vuruş menzili ve hasarı 4,67 kat, binici 56 blok yukarıda ve 4,67 blok önde. Çarpışma kutusu eklentideki
 * gibi Saldırı Titanı'nınki. Kraliyet kanlı Kurucu'nun formu: 1, 2, 3, 7 Kurucu Titan'daki gibi; 4 buhar, 5 dev tekme,
 * 6 patlama, 8 cehennem sıcağı; 9 emir modu (açıkken 1-5 Kurucu emirleri). Can 1000.
 */
public class KurucuDevTitan extends KurucuTitan implements KurucuEmir.Founder {
    public static final float SCALE = 4.6666665F;
    /** Ekran için: yeteneklerin bekleme sürelerinin bittiği oyun tiki ve durum (1 buhar, 2 dev tekme, 4 cehennem sıcağı). */
    private static final EntityDataAccessor<Integer> STEAM_END = SynchedEntityData.defineId(KurucuDevTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> KICK_END = SynchedEntityData.defineId(KurucuDevTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BLAST_END = SynchedEntityData.defineId(KurucuDevTitan.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FOUNDING_STATE = SynchedEntityData.defineId(KurucuDevTitan.class, EntityDataSerializers.INT);

    /** Dev tekme: modelin tekme animasyonu yavaşlatılır, ayak 3. saniyede (vuruş anı) iner. Normalde 0,9 saniyede iner. */
    private static final RawAnimation GIANT_KICK = RawAnimation.begin().thenPlayAndHold("idlekick");
    private static final RawAnimation VENT_ROAR = RawAnimation.begin().thenPlayAndHold("roar");
    private static final double KICK_SPEED = 18.0 / FoundingAbilities.KICK_EFFECT_TICK;

    private final FoundingAbilities founding = new FoundingAbilities();

    public KurucuDevTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(STEAM_END, 0);
        entityData.define(KICK_END, 0);
        entityData.define(BLAST_END, 0);
        entityData.define(FOUNDING_STATE, 0);
    }

    @Override
    public String titanName() {
        return "Kurucu Titan";
    }

    @Override
    public String modelName() {
        return "founding2titan";
    }

    @Override
    public String textureName() {
        return "founding2titan";
    }

    @Override
    public float visualHeight() {
        return 70.0F;
    }

    @Override
    public float cameraHeight() {
        return 70.0F;
    }

    @Override
    public double renderScale() {
        return SCALE;
    }

    @Override
    protected float partSize() {
        return 4.666667F;
    }

    @Override
    protected float damageMultiplier() {
        return 4.6666665F;
    }

    @Override
    protected double configHealth() {
        return KbConfig.d(KbConfig.HP_KURUCU_DEV);
    }

    @Override
    protected double reachScale() {
        return 4.666666666666667;
    }

    /** Eklenti: binici 56 blok yukarıda, 4,67 blok önde. */
    @Override
    protected double riderHeight(boolean dismounting) {
        return 56.0;
    }

    @Override
    protected double riderForward(boolean dismounting) {
        return 4.666666666666667;
    }

    @Override
    protected Vec3 napeModel() {
        return super.napeModel().scale(SCALE);
    }

    @Override
    protected Vec3 eyeModel() {
        return super.eyeModel().scale(SCALE);
    }

    @Override
    protected Vec3 mouthModel() {
        return super.mouthModel().scale(SCALE);
    }

    @Override
    protected boolean slotAllowed(int slot) {
        return true;
    }

    @Override
    protected int mapSlot(int slot) {
        return slot;
    }

    @Override
    public double commandRange() {
        return KbConfig.d(KbConfig.CMD_RANGE);
    }

    @Override
    public void ability(ServerPlayer player, int slot, int target) {
        if (level().isClientSide()) return;
        if (slot == 9) {
            KurucuEmir.toggleHud(player);
            return;
        }
        if (KurucuEmir.hudOpen(player) && slot <= 8) {
            KurucuEmir.command(player, slot);
            return;
        }
        if (knockedInput()) return;
        if (founding.trigger(this, slot)) return;
        if (slot == 1 || slot == 2 || slot == 3 || slot == 7) super.ability(player, slot, target);
    }

    /** Emir modunda 8: titanın etrafında 40 blok yüksek, 3 kalın kristal kale (Kurucu çökmez). */
    public void startCrystalFortress(ServerPlayer player) {
        if (isWalling() || isGrabbing() || isThrowing() || isEating() || isProtecting() || attackOnCooldown() || !onGround()
                || isDefeated() || isTransforming() || isDismounting()) return;
        startFortress(player, 16, 40, 3, 100, false);
    }

    @Override
    protected void tickAbilities() {
        super.tickAbilities();
        founding.tick(this);
        int now = (int) level().getGameTime();
        syncEnd(STEAM_END, founding.steamCooldown(), now);
        syncEnd(KICK_END, founding.kickCooldown(), now);
        syncEnd(BLAST_END, founding.blastCooldown(), now);
        int state = (founding.steaming() ? 1 : 0) | (founding.kicking() ? 2 : 0) | (founding.heatActive() ? 4 : 0)
                | (founding.roaring() ? 8 : 0);
        if (entityData.get(FOUNDING_STATE) != state) entityData.set(FOUNDING_STATE, state);
    }

    private void syncEnd(EntityDataAccessor<Integer> key, int cooldown, int now) {
        int end = cooldown > 0 ? now + cooldown : 0;
        if (Math.abs(entityData.get(key) - end) > 2) entityData.set(key, end);
    }

    // ---------- Ekran ----------

    private int left(EntityDataAccessor<Integer> key) {
        int end = entityData.get(key);
        return end == 0 ? 0 : Math.max(0, end - (int) level().getGameTime());
    }

    public int steamCooldownLeft() {
        return left(STEAM_END);
    }

    public int kickCooldownLeft() {
        return left(KICK_END);
    }

    public int blastCooldownLeft() {
        return left(BLAST_END);
    }

    public int foundingState() {
        return entityData.get(FOUNDING_STATE);
    }

    @Override
    protected RawAnimation abilityAnimation() {
        int state = foundingState();
        if ((state & 2) != 0) return GIANT_KICK;
        if ((state & 8) != 0) return VENT_ROAR;
        return null;
    }

    @Override
    protected double abilityAnimationSpeed() {
        return (foundingState() & 2) != 0 ? KICK_SPEED : 1.0;
    }
}
