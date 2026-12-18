package com.kesifbirligi;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/**
 * Çene Titanı (DAoT TestShifterTitanEntity, Porco): küçük ve çok hızlı, 3'lü kombo, saldırırken her tick vurur, eğilemez.
 * Can 400, ense 3 vuruş. Yetenekler (atılma, geri tekme, kazma, ense sertleştirme, ısırma) adım28'de.
 */
public class JawTitan extends ShifterTitan {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation IDLE_UPPER = RawAnimation.begin().thenLoop("idle_upper");
    private static final RawAnimation WALK_UPPER = RawAnimation.begin().thenLoop("walk_upper");
    private static final RawAnimation RUN_UPPER = RawAnimation.begin().thenLoop("run_upper");
    private static final RawAnimation JUMP = RawAnimation.begin().thenPlayAndHold("jump");
    private static final RawAnimation FALL = RawAnimation.begin().thenLoop("fall");
    private static final RawAnimation DISMOUNT = RawAnimation.begin().thenLoop("dismount");
    private static final RawAnimation ATTACK1 = RawAnimation.begin().thenPlayAndHold("attack1");
    private static final RawAnimation ATTACK2 = RawAnimation.begin().thenPlayAndHold("attack2");
    private static final RawAnimation ATTACK3 = RawAnimation.begin().thenPlayAndHold("attack3");
    private static final RawAnimation SHIFT = RawAnimation.begin().thenPlayAndHold("Transform");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("Death");

    public JawTitan(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Override
    public String titanName() {
        return "Çene Titanı";
    }

    @Override
    public String modelName() {
        return "jaw_porco";
    }

    @Override
    public float visualHeight() {
        return 12.0F;
    }

    @Override
    protected double configHealth() {
        return 400.0;
    }

    @Override
    protected int napeHits() {
        return 3;
    }

    @Override
    protected double walkSpeed() {
        return 0.25875;
    }

    @Override
    protected double runSpeed() {
        return 1.46625;
    }

    @Override
    protected double speedLerp() {
        return 0.20125;
    }

    @Override
    protected int comboCount() {
        return 3;
    }

    @Override
    protected int attackTicks(int attack) {
        return switch (attack) {
            case 1 -> 20;
            case 2 -> 18;
            default -> 20;
        };
    }

    @Override
    protected int attackEffectTick(int attack) {
        return attack == 1 ? 7 : attack == 3 ? 14 : 6;
    }

    @Override
    protected float damageMultiplier() {
        return 2.0F;
    }

    @Override
    protected double reachScale() {
        return 0.36666666666666664;
    }

    @Override
    protected boolean canCrouch() {
        return false;
    }

    @Override
    protected double riderHeight(boolean dismounting) {
        // DAoT: çıkışta 2,15 (belden yukarısı enseden dışarıda); içerideyken kamera başın hizasında olsun diye baş yüksekliği
        return dismounting ? 2.15 : 7.9;
    }

    @Override
    protected double riderForward(boolean dismounting) {
        return dismounting ? -0.1 : 0.4;
    }

    @Override
    protected Vec3 napeModel() {
        return new Vec3(-0.3249 / 16.0, 145.62934 / 16.0, 13.18201 / 16.0);
    }

    @Override
    protected Vec3 eyeModel() {
        return new Vec3(-0.3249 / 16.0, 159.62934 / 16.0, -11.81799 / 16.0);
    }

    @Override
    protected int stompInterval(boolean running) {
        return running ? 12 : 15;
    }

    @Override
    protected boolean continuousDamage() {
        return true;
    }

    // ---------- Animasyon (DAoT: hareket ve üst gövde iki ayrı denetleyici) ----------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 6, this::movement));
        controllers.add(new AnimationController<>(this, "action", 6, this::action));
    }

    private PlayState common(AnimationState<JawTitan> state) {
        if (isDefeated()) return state.setAndContinue(DEATH);
        if (isTransforming()) return state.setAndContinue(SHIFT);
        if (isDismounting()) return state.setAndContinue(DISMOUNT);
        return null;
    }

    private PlayState movement(AnimationState<JawTitan> state) {
        state.getController().setAnimationSpeed(1.0);
        PlayState c = common(state);
        if (c != null) return c;
        if (isTitanJumping()) return state.setAndContinue(JUMP);
        if (isTitanFalling()) return state.setAndContinue(FALL);
        if (isMoving()) {
            state.getController().setAnimationSpeed(1.15);
            return state.setAndContinue(isRunning() ? RUN : WALK);
        }
        return state.setAndContinue(IDLE);
    }

    private PlayState action(AnimationState<JawTitan> state) {
        state.getController().setAnimationSpeed(1.0);
        PlayState c = common(state);
        if (c != null) return c;
        if (isTitanAttacking()) {
            switch (attackNumber()) {
                case 1 -> {
                    return state.setAndContinue(ATTACK1);
                }
                case 2 -> {
                    return state.setAndContinue(ATTACK2);
                }
                case 3 -> {
                    return state.setAndContinue(ATTACK3);
                }
                default -> {
                }
            }
        }
        if (isTitanJumping()) return state.setAndContinue(JUMP);
        if (isTitanFalling()) return state.setAndContinue(FALL);
        if (isMoving()) {
            state.getController().setAnimationSpeed(1.15);
            return state.setAndContinue(isRunning() ? RUN_UPPER : WALK_UPPER);
        }
        return state.setAndContinue(IDLE_UPPER);
    }
}
