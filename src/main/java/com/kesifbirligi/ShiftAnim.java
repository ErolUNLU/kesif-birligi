package com.kesifbirligi;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/**
 * playerAnimator'a dokunan tek sınıf. Sadece mod kuruluysa yüklenir (ShiftClient.ANIMATOR),
 * böylece playerAnimator olmadan oyun çökmeden açılır.
 */
final class ShiftAnim {
    private static final ResourceLocation LAYER = new ResourceLocation(KesifBirligi.MODID, "shift");
    private static final ResourceLocation BITE = new ResourceLocation(KesifBirligi.MODID, "bite");
    /** DAoT ShifterPlayerAnimationHandler: enseden çıkma / girme / çıkışta bekleme. */
    private static final ResourceLocation NAPE_LAYER = new ResourceLocation(KesifBirligi.MODID, "nape");

    private ShiftAnim() {
    }

    static void init() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 42, player -> new ModifierLayer<>());
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(NAPE_LAYER, 110, player -> new ModifierLayer<>());
    }

    /** Ense animasyonu: exit_nape, enter_nape, exit_idle; null: durdur. */
    @SuppressWarnings("unchecked")
    static void nape(AbstractClientPlayer player, @Nullable String name) {
        var data = PlayerAnimationAccess.getPlayerAssociatedData(player);
        if (data == null) return;
        IAnimation layer = data.get(NAPE_LAYER);
        if (!(layer instanceof ModifierLayer<?>)) return;
        ModifierLayer<IAnimation> modifier = (ModifierLayer<IAnimation>) layer;
        if (name == null) {
            modifier.setAnimation(null);
            return;
        }
        KeyframeAnimation anim = PlayerAnimationRegistry.getAnimation(new ResourceLocation(KesifBirligi.MODID, name));
        if (anim == null) return;
        modifier.setAnimation(new KeyframeAnimationPlayer(anim).setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL));
    }

    /** Bıçakla el kesme animasyonu (bir kez oynar). */
    @SuppressWarnings("unchecked")
    static void knifeCut(AbstractClientPlayer player) {
        var data = PlayerAnimationAccess.getPlayerAssociatedData(player);
        if (data == null) return;
        IAnimation layer = data.get(LAYER);
        KeyframeAnimation anim = PlayerAnimationRegistry.getAnimation(new ResourceLocation(KesifBirligi.MODID, "knife_cut"));
        if (!(layer instanceof ModifierLayer<?>) || anim == null) return;
        ((ModifierLayer<IAnimation>) layer).setAnimation(new KeyframeAnimationPlayer(anim).setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL));
    }

    /** El ısırma animasyonunu başlatır; durdurmak için çalıştırılacak işi döner. */
    @Nullable
    @SuppressWarnings("unchecked")
    static Runnable bite(AbstractClientPlayer player) {
        var data = PlayerAnimationAccess.getPlayerAssociatedData(player);
        if (data == null) return null;
        IAnimation layer = data.get(LAYER);
        KeyframeAnimation anim = PlayerAnimationRegistry.getAnimation(BITE);
        if (!(layer instanceof ModifierLayer<?>) || anim == null) return null;
        ModifierLayer<IAnimation> modifier = (ModifierLayer<IAnimation>) layer;
        modifier.setAnimation(new KeyframeAnimationPlayer(anim).setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL));
        // Bitince son pozda donmaz: çeyrek saniyede yumuşakça normal duruşa döner
        return () -> modifier.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(5, Ease.INOUTSINE), null);
    }
}
