package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

/** Koşum takımı ve içindeki ODM teçhizatı (DAoT modelleri). Teçhizat ayrı bir armor renderer ile üstüne çizilir. */
public class OdmHarnessRenderer extends GeoArmorRenderer<OdmHarnessItem> {
    private static ResourceLocation rl(String path) {
        return new ResourceLocation(KesifBirligi.MODID, path);
    }

    private final GearRenderer gear = new GearRenderer();

    public OdmHarnessRenderer() {
        super(new GeoModel<OdmHarnessItem>() {
            @Override
            public ResourceLocation getModelResource(OdmHarnessItem item) {
                return rl("geo/odm/odm_harness.geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(OdmHarnessItem item) {
                return rl("textures/armor/odm_harness.png");
            }

            @Override
            public ResourceLocation getAnimationResource(OdmHarnessItem item) {
                return rl("animations/odm/odmgear.animation.json");
            }
        });
    }

    @Override
    protected void applyBoneVisibilityBySlot(EquipmentSlot currentSlot) {
        setAllVisible(true);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float red, float green, float blue, float alpha) {
        super.renderToBuffer(poseStack, buffer, light, overlay, red, green, blue, alpha);
        if (!(currentEntity instanceof LivingEntity living)) return;
        ItemStack gearStack = Odm.gearOf(currentStack);
        if (!(gearStack.getItem() instanceof OdmGearItem)) return;
        gear.prepForRender(living, gearStack, currentSlot, baseModel);
        gear.renderToBuffer(poseStack, buffer, light, overlay, red, green, blue, alpha);
    }

    private static class GearRenderer extends GeoArmorRenderer<OdmGearItem> {
        GearRenderer() {
            super(new GeoModel<OdmGearItem>() {
                @Override
                public ResourceLocation getModelResource(OdmGearItem item) {
                    return rl("geo/odm/odmgear.geo.json");
                }

                @Override
                public ResourceLocation getTextureResource(OdmGearItem item) {
                    return rl("textures/armor/odmgear.png");
                }

                @Override
                public ResourceLocation getAnimationResource(OdmGearItem item) {
                    return rl("animations/odm/odmgear.animation.json");
                }
            });
        }

        @Override
        protected void applyBoneVisibilityBySlot(EquipmentSlot currentSlot) {
            setAllVisible(true);
        }
    }
}
