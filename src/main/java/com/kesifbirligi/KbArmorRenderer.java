package com.kesifbirligi;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

/** DAoT GeckoLib zırh modelleri için basit renderer (ODM botları, Zeke'nin gözlüğü). */
public class KbArmorRenderer<T extends Item & GeoItem> extends GeoArmorRenderer<T> {
    public KbArmorRenderer(String geo, String texture) {
        super(new GeoModel<T>() {
            @Override
            public ResourceLocation getModelResource(T item) {
                return new ResourceLocation(KesifBirligi.MODID, geo);
            }

            @Override
            public ResourceLocation getTextureResource(T item) {
                return new ResourceLocation(KesifBirligi.MODID, texture);
            }

            @Override
            public ResourceLocation getAnimationResource(T item) {
                return new ResourceLocation(KesifBirligi.MODID, "animations/odm/odmgear.animation.json");
            }
        });
    }
}
