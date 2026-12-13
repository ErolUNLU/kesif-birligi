package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/** Kabzanın 3D modeli. Envanterde DAoT'taki gibi düz resim gösterilir. */
public class BladeRenderer extends GeoItemRenderer<BladeItem> {
    private static ResourceLocation tex(String name) {
        return new ResourceLocation(KesifBirligi.MODID, "textures/item/blade/" + name + ".png");
    }

    private static final ResourceLocation[] MODEL_TEX = {tex("emptyblade"), tex("blade"), tex("bladechipped1"), tex("bladechipped2"), tex("bladechipped3")};
    private static final ResourceLocation[] ICONS = {tex("odm_grip"), tex("odm_blade_and_handle"), tex("odm_blade_and_handle_damaged"),
            tex("odm_blade_and_handle_damaged"), tex("odm_blade_and_handle_broken")};

    public BladeRenderer() {
        super(new GeoModel<BladeItem>() {
            @Override
            public ResourceLocation getModelResource(BladeItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "geo/item/blade.geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(BladeItem item) {
                return MODEL_TEX[1];
            }

            @Override
            public ResourceLocation getAnimationResource(BladeItem item) {
                return new ResourceLocation(KesifBirligi.MODID, "animations/item/blade.animation.json");
            }
        });
    }

    private static BladeItem.State visual(ItemStack stack) {
        long time = Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() : 0L;
        return BladeItem.visualState(stack, time);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        if (context == ItemDisplayContext.GUI) {
            pose.popPose();
            pose.pushPose();
            sprite(ICONS[visual(stack).ordinal()], pose, buffer);
            return;
        }
        super.renderByItem(stack, context, pose, buffer, light, overlay);
    }

    @Override
    public ResourceLocation getTextureLocation(BladeItem item) {
        ItemStack stack = currentItemStack;
        return stack != null ? MODEL_TEX[visual(stack).ordinal()] : MODEL_TEX[1];
    }

    /** Envanter yuvasını dolduran düz resim. */
    static void sprite(ResourceLocation texture, PoseStack pose, MultiBufferSource buffer) {
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        Matrix3f n = last.normal();
        float h = 0.5F;
        int light = 0xF000F0;
        vc.vertex(m, -h, h, 0).color(255, 255, 255, 255).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, 1).endVertex();
        vc.vertex(m, -h, -h, 0).color(255, 255, 255, 255).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, 1).endVertex();
        vc.vertex(m, h, -h, 0).color(255, 255, 255, 255).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, 1).endVertex();
        vc.vertex(m, h, h, 0).color(255, 255, 255, 255).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, 1).endVertex();
    }
}
