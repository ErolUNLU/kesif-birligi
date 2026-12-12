package com.strongerscouts;

import net.minecraft.world.entity.EquipmentSlot;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

public class CloakRenderer extends GeoArmorRenderer<CloakItem> {
    public CloakRenderer() {
        super(new CloakModel());
    }

    /** Pelerin kafa slotunda olsa da kafa, gövde ve kolların hepsi çizilir. */
    @Override
    protected void applyBoneVisibilityBySlot(EquipmentSlot currentSlot) {
        setAllVisible(true);
    }
}
