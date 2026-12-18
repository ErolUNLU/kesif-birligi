package com.kesifbirligi;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** DAoT ArmoredTitanRenderer: gözler parlar (glowmask); zırh kırılınca doku değişir (textureName). */
public class ZirhliTitanRenderer extends ShifterTitanRenderer<ZirhliTitan> {
    private static final ResourceLocation BASE = new ResourceLocation(KesifBirligi.MODID, "textures/entity/shifter/armoredtitan.png");

    public ZirhliTitanRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 2.0F;
        addRenderLayer(new AutoGlowingGeoLayer<ZirhliTitan>(this) {
            @Override
            protected ResourceLocation getTextureResource(ZirhliTitan animatable) {
                return BASE;
            }
        });
    }
}
