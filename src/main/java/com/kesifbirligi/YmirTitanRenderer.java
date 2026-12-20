package com.kesifbirligi;

import net.minecraft.client.renderer.entity.EntityRendererProvider;

/** Eklenti YmirFoundingTitanRenderer: ense ve göz kemiklerden (ayakta Ymir), büyük gölge. */
public class YmirTitanRenderer extends ShifterTitanRenderer<YmirTitan> {
    public YmirTitanRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 7.0F;
    }
}
