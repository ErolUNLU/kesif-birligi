package com.kesifbirligi;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {
    public static final KeyMapping WHEEL = new KeyMapping("key.kesif_birligi.wheel", GLFW.GLFW_KEY_B, "key.categories.kesif_birligi");
    public static final KeyMapping RELOAD = new KeyMapping("key.kesif_birligi.reload", GLFW.GLFW_KEY_R, "key.categories.kesif_birligi");
    public static final KeyMapping LEFT_HOOK = new KeyMapping("key.kesif_birligi.left_hook", GLFW.GLFW_KEY_G, "key.categories.kesif_birligi");
    public static final KeyMapping RIGHT_HOOK = new KeyMapping("key.kesif_birligi.right_hook", GLFW.GLFW_KEY_H, "key.categories.kesif_birligi");
    public static final KeyMapping SHIFT = new KeyMapping("key.kesif_birligi.shift", GLFW.GLFW_KEY_X, "key.categories.kesif_birligi");
    public static final KeyMapping DODGE = new KeyMapping("key.kesif_birligi.dodge", GLFW.GLFW_KEY_LEFT_ALT, "key.categories.kesif_birligi");
    /** Kurucu'nun Yollar görüşü (titanlar duvar arkasından parlar). */
    public static final KeyMapping PATHS = new KeyMapping("key.kesif_birligi.paths", GLFW.GLFW_KEY_N, "key.categories.kesif_birligi");
    /** Yetenek sayfası (1/2) ve yetenek ekranı. */
    public static final KeyMapping ABILITY_PAGE = new KeyMapping("key.kesif_birligi.ability_page", GLFW.GLFW_KEY_0, "key.categories.kesif_birligi");
    public static final KeyMapping ABILITY_SCREEN = new KeyMapping("key.kesif_birligi.ability_screen", GLFW.GLFW_KEY_K, "key.categories.kesif_birligi");
    /** Emir çarkındaki emirlerin kısayolları (atanmamış gelir, Kontroller'den verilir). Değer: çarktaki emir numarası. */
    public static final int[] ORDER_KEY_IDS = {3, 5, 6, 7, 8, 9, 10, 11, 12, 13};
    public static final KeyMapping[] ORDER_KEYS = {
            orderKey("key.kesif_birligi.order.royal_cry"), orderKey("key.kesif_birligi.order.instinct"), orderKey("key.kesif_birligi.order.adrenaline"),
            orderKey("key.kesif_birligi.order.hood"), orderKey("key.kesif_birligi.order.stop"), orderKey("key.kesif_birligi.order.follow"), orderKey("key.kesif_birligi.order.attack"),
            orderKey("key.kesif_birligi.order.free"), orderKey("key.kesif_birligi.order.titans"), orderKey("key.kesif_birligi.order.stealth")};

    /** DAoT şifter yetenek tuşları: varsayılan 1-9 (hotbar tuşlarıyla aynı; titanın içindeyken hotbar gizli). */
    public static final KeyMapping[] ABILITY_KEYS = new KeyMapping[9];

    static {
        for (int i = 0; i < 9; i++) ABILITY_KEYS[i] = new KeyMapping("key.kesif_birligi.ability_" + (i + 1), GLFW.GLFW_KEY_1 + i, "key.categories.kesif_birligi");
    }

    private static KeyMapping orderKey(String name) {
        return new KeyMapping(name, GLFW.GLFW_KEY_UNKNOWN, "key.categories.kesif_birligi");
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(WHEEL);
        event.register(RELOAD);
        event.register(LEFT_HOOK);
        event.register(RIGHT_HOOK);
        event.register(SHIFT);
        event.register(DODGE);
        event.register(PATHS);
        event.register(ABILITY_PAGE);
        event.register(ABILITY_SCREEN);
        for (KeyMapping key : ORDER_KEYS) event.register(key);
        for (KeyMapping key : ABILITY_KEYS) event.register(key);
    }

    /** DAoT titan ekranı: hotbar'ın hemen üstünde (hotbar gizlense de çizilir). */
    @SubscribeEvent
    public static void overlays(net.minecraftforge.client.event.RegisterGuiOverlaysEvent event) {
        event.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.HOTBAR.id(), "shifter_hud", ShifterHud::render);
        // Enerji barı en son: açlık, hava ve başka modların sağ barları (Tough As Nails susuzluk) dizildikten sonra üstlerine
        event.registerAboveAll("shifter_stamina", StaminaHud::render);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ShiftClient.init();
            // Curios: Gözlük slotundaki Zeke'nin Gözlüğü yüzde çizilir
            top.theillusivec4.curios.api.client.CuriosRendererRegistry.register(KesifBirligi.ZEKES_GLASSES.get(), ZekesGlassesCurioRenderer::new);
            // Kol Bandı slotundaki bütün kol bantları kolda çizilir
            for (String band : new String[]{"eldian", "soldier", "cadet", "warrior"}) {
                net.minecraft.world.item.Item item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                        new net.minecraft.resources.ResourceLocation(KesifBirligi.MODID, "marley_armband_" + band));
                if (item != null) top.theillusivec4.curios.api.client.CuriosRendererRegistry.register(item, ArmbandCurioRenderer::new);
            }
            ItemProperties.register(KesifBirligi.FLARE_GUN.get(),
                    new ResourceLocation(KesifBirligi.MODID, "flare_color"),
                    (stack, level, entity, seed) -> FlareGunItem.getColor(stack).ordinal() / 5.0F);
            ItemProperties.register(KesifBirligi.SYRINGE.get(),
                    new ResourceLocation(KesifBirligi.MODID, "royal"),
                    (stack, level, entity, seed) -> SyringeItem.fluid(stack).special() ? 1.0F : 0.0F);
            // DAoT: kullanırken eğiliyorsan (kendinden çekme / kendine basma) şırınga ucu sana döner, yoksa ileri bakar
            net.minecraft.client.renderer.item.ClampedItemPropertyFunction pulling = (stack, level, entity, seed) ->
                    entity == null || !entity.isUsingItem() || entity.getUseItem() != stack ? 0.0F : entity.isShiftKeyDown() ? 1.0F : 0.5F;
            ItemProperties.register(KesifBirligi.SYRINGE.get(), new ResourceLocation("pulling"), pulling);
            ItemProperties.register(KesifBirligi.EMPTY_SYRINGE.get(), new ResourceLocation("pulling"), pulling);
        });
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(KesifBirligi.FLARE.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(KesifBirligi.PURE_TITAN.get(), PureTitanRenderer::new);
        event.registerEntityRenderer(KesifBirligi.TITAN_DUMMY.get(), TitanDummyRenderer::new);
        event.registerEntityRenderer(KesifBirligi.JAW_TITAN.get(), ShifterTitanRenderer::new);
        event.registerEntityRenderer(KesifBirligi.CART_TITAN.get(), YukTitanRenderer::new);
        event.registerEntityRenderer(KesifBirligi.CART_BOULDER.get(), YukKayaRenderer::new);
        event.registerEntityRenderer(KesifBirligi.ATTACK_TITAN.get(), SaldiriTitanRenderer::new);
        event.registerEntityRenderer(KesifBirligi.ARMORED_TITAN.get(), ZirhliTitanRenderer::new);
        event.registerEntityRenderer(KesifBirligi.FEMALE_TITAN.get(), DisiTitanRenderer::new);
        event.registerEntityRenderer(KesifBirligi.WARHAMMER_TITAN.get(), SavasCekiciRenderer::new);
        event.registerEntityRenderer(KesifBirligi.FOUNDING_TITAN.get(), KurucuTitanRenderer::new);
        event.registerEntityRenderer(KesifBirligi.FOUNDING2_TITAN.get(), KurucuDevRenderer::new);
        event.registerEntityRenderer(KesifBirligi.YMIR_TITAN.get(), YmirTitanRenderer::new);
        event.registerEntityRenderer(KesifBirligi.CRYSTAL_SHELL.get(), KristalKabukRenderer::new);
        event.registerEntityRenderer(KesifBirligi.CRYSTAL_SLEEP.get(), KristalUykuRenderer::new);
        event.registerEntityRenderer(KesifBirligi.WARHAMMER_SPIKE.get(), SavasDikenRenderer::new);
        event.registerBlockEntityRenderer(KesifBirligi.REGIMENT_BANNER_BE.get(), BannerRenderers.Block::new);
        event.registerBlockEntityRenderer(KesifBirligi.ARMOR_POTION_BE.get(), ArmorPotionRenderers.Block::new);
    }

    @SubscribeEvent
    public static void particles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(KesifBirligi.SIGNAL_SMOKE.get(),
                sprites -> (SimpleParticleType type, ClientLevel level, double x, double y, double z,
                            double r, double g, double b) -> new Smoke(level, x, y, z, sprites, (float) r, (float) g, (float) b));
        // DAoT NapeSteamParticle sağlayıcıları (boyut, saydamlık çarpanı)
        event.registerSpriteSet(KesifBirligi.NAPE_STEAM.get(), sprites -> new NapeSteamParticle.Provider(sprites, 1.0F, 1.0F));
        event.registerSpriteSet(KesifBirligi.SHIFTER_TRAIL.get(), sprites -> new NapeSteamParticle.Provider(sprites, 1.0F, 0.5F));
        event.registerSpriteSet(KesifBirligi.PLAYER_DISMOUNT.get(), sprites -> new NapeSteamParticle.Provider(sprites, 0.5F, 0.5F));
        event.registerSpriteSet(KesifBirligi.COLOSSAL_NAPE_TRAIL.get(), sprites -> new NapeSteamParticle.Provider(sprites, 3.0F, 0.5F));
        event.registerSpriteSet(KesifBirligi.COLOSSAL_BODY_STEAM.get(), ColossalBodySteamParticle.Provider::new);
    }

    private static class Smoke extends TextureSheetParticle {
        private final SpriteSet sprites;

        Smoke(ClientLevel level, double x, double y, double z, SpriteSet sprites, float r, float g, float b) {
            super(level, x, y, z);
            this.sprites = sprites;
            setSpriteFromAge(sprites);
            lifetime = 160 + random.nextInt(40);
            quadSize = 0.65F * (0.8F + random.nextFloat() * 0.25F);
            setColor(r, g, b);
            alpha = 0.85F;
            xd = (random.nextDouble() - 0.5) * 0.003;
            yd = 0.002;
            zd = (random.nextDouble() - 0.5) * 0.003;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            if (age++ >= lifetime) {
                remove();
                return;
            }
            setSpriteFromAge(sprites);
            if (quadSize < 1.15F) quadSize += 0.0015F;
            if (age > lifetime - 40) alpha = Math.max(0.0F, (lifetime - age) / 40.0F);
            move(xd, yd, zd);
        }
    }
}
