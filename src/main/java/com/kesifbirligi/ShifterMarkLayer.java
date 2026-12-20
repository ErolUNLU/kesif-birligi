package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/** DAoT ShifterMarkLayer: şifterin yüzündeki titan izleri, silinirken saydamlaşır. */
public class ShifterMarkLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final Map<String, ResourceLocation> TEXTURES = Map.of(
            "attack", tex("titanmarkattack"),
            "armored", tex("titanmarkarmored"),
            "beast", tex("titanmarkbeast"),
            "colossal", tex("titanmarkcolossal"),
            "female", tex("titanmarkfemale"),
            "warhammer", tex("titanmarkwarhammer"),
            "jaw", tex("titanmarkjaw"),
            "founding", tex("titanmarkfounding"));

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(KesifBirligi.MODID, "textures/skin/shifter_marks/" + name + ".png");
    }

    public ShifterMarkLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInvisible()) return;
        ShifterMarks.MarkState state = ShifterMarks.client(player.getUUID());
        if (state == null) return;
        ResourceLocation tex = TEXTURES.get(state.type());
        if (tex == null) return;
        float alpha = alpha(state);
        if (alpha <= 0.001F) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(tex));
        getParentModel().renderToBuffer(pose, vc, light, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
    }

    private static float alpha(ShifterMarks.MarkState state) {
        long fadeStart = state.fadeStart();
        if (fadeStart < 0L) return 1.0F;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return 0.0F;
        long elapsed = mc.level.getGameTime() - fadeStart;
        if (elapsed <= 0L) return 1.0F;
        if (elapsed >= ShifterMarks.FADE_DURATION_TICKS) return 0.0F;
        return Mth.clamp(1.0F - (float) elapsed / ShifterMarks.FADE_DURATION_TICKS, 0.0F, 1.0F);
    }

    @Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getSkin(skin) instanceof PlayerRenderer player) player.addLayer(new ShifterMarkLayer(player));
            }
        }
    }

    @Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
            ShifterMarks.clearClient();
        }
    }
}
