package com.kesifbirligi;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.phys.Vec3;

/** Eklenti YmirFoundingTitanRenderer: ense kemik yerine binicinin yerinde (80 blok önde, 25,5 blok yukarıda). */
public class YmirTitanRenderer extends ShifterTitanRenderer<YmirTitan> {
    public YmirTitanRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 7.0F;
    }

    @Override
    protected Vec3 customNapePos(YmirTitan titan) {
        return titan.napeWorld();
    }
}
