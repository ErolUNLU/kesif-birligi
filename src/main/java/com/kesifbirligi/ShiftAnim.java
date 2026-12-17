package com.kesifbirligi;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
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

    private ShiftAnim() {
    }

    static void init() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 42, player -> new ModifierLayer<>());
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
        return () -> modifier.setAnimation(null);
    }
}
