package com.kesifbirligi;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** Eklenti Founding2TitanRenderer: gölge 8 blok. */
public class KurucuDevRenderer extends ShifterTitanRenderer<KurucuDevTitan> {
    public KurucuDevRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 8.0F;
    }
}
