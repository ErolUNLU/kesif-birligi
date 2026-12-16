package com.kesifbirligi;

import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

import java.util.EnumMap;
import java.util.Map;

/** Titanın modeli, dokusu ve animasyonu türüne göre seçilir. */
public class PureTitanModel extends GeoModel<PureTitan> {
    private static final Map<TitanKind, ResourceLocation> GEO = new EnumMap<>(TitanKind.class);
    private static final Map<TitanKind, ResourceLocation> ANIM = new EnumMap<>(TitanKind.class);
    private static final Map<TitanKind, ResourceLocation[]> TEX = new EnumMap<>(TitanKind.class);

    static {
        for (TitanKind k : TitanKind.values()) {
            GEO.put(k, new ResourceLocation(KesifBirligi.MODID, "geo/titan/" + k.geo + ".geo.json"));
            ANIM.put(k, new ResourceLocation(KesifBirligi.MODID, "animations/titan/" + k.animation + ".animation.json"));
            ResourceLocation[] tex = new ResourceLocation[k.textures.length];
            for (int i = 0; i < tex.length; i++) {
                tex[i] = new ResourceLocation(KesifBirligi.MODID, "textures/entity/titan/" + k.textures[i] + ".png");
            }
            TEX.put(k, tex);
        }
    }

    @Override
    public ResourceLocation getModelResource(PureTitan titan) {
        return GEO.get(titan.kind());
    }

    @Override
    public ResourceLocation getTextureResource(PureTitan titan) {
        ResourceLocation[] tex = TEX.get(titan.kind());
        return tex[Math.floorMod(titan.variant(), tex.length)];
    }

    @Override
    public ResourceLocation getAnimationResource(PureTitan titan) {
        return ANIM.get(titan.kind());
    }

    /** Kollar avına uzanır (DAoT kol sistemi). */
    @Override
    public void setCustomAnimations(PureTitan titan, long instanceId,
                                    software.bernie.geckolib.core.animation.AnimationState<PureTitan> state) {
        super.setCustomAnimations(titan, instanceId, state);
        TitanArms.apply(getAnimationProcessor(), titan, state.getPartialTick());
    }
}
