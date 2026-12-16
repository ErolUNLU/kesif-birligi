package com.kesifbirligi;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.List;

@Mod(KesifBirligi.MODID)
public class KesifBirligi {
    public static final String MODID = "kesif_birligi";
    /** Titan ısırığı hasarı (ölüm mesajı için): sahipsiz ve birinin komutasındaki titan. */
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> TITAN_DAMAGE =
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                    new net.minecraft.resources.ResourceLocation(MODID, "titan"));
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> TITAN_OWNED_DAMAGE =
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                    new net.minecraft.resources.ResourceLocation(MODID, "titan_owned"));

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<Item> FLARE_GUN = ITEMS.register("flare_gun",
            () -> new FlareGunItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<SoundEvent> FLARE_SHOOT = sound("item.flare_gun.shoot");
    public static final RegistryObject<SoundEvent> HANDCUFF_LOCK = sound("handcuff_lock");
    public static final RegistryObject<SoundEvent> HANDCUFF_UNLOCK = sound("handcuff_unlock");

    public static final RegistryObject<Item> HANDCUFFS = ITEMS.register("handcuffs", () -> new HandcuffsItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> HANDCUFFS_KEY = ITEMS.register("handcuffs_key", () -> new HandcuffsKeyItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> IDENTITY_CARD = ITEMS.register("identity_card", () -> new IdentityCardItem(new Item.Properties().stacksTo(1)));

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);
    public static final RegistryObject<EntityType<FlareEntity>> FLARE = ENTITIES.register("flare_projectile",
            () -> EntityType.Builder.<FlareEntity>of(FlareEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(10).updateInterval(1).build("flare_projectile"));

    public static final RegistryObject<EntityType<PureTitan>> PURE_TITAN = ENTITIES.register("pure_titan",
            () -> EntityType.Builder.<PureTitan>of(PureTitan::new, MobCategory.CREATURE)
                    .sized(2.0F, 15.0F).clientTrackingRange(16).build("pure_titan"));

    public static final RegistryObject<Item> EMPTY_SYRINGE = ITEMS.register("empty_syringe",
            () -> new SyringeItem(new Item.Properties().stacksTo(16), false));
    public static final RegistryObject<Item> SYRINGE = ITEMS.register("syringe",
            () -> new SyringeItem(new Item.Properties().stacksTo(1), true));
    public static final RegistryObject<Item> ODM_GRIP = ITEMS.register("odm_grip",
            () -> new BladeItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ULTRAHARD_BLADE = ITEMS.register("ultrahard_blade",
            () -> new UltrahardBladeItem(new Item.Properties().stacksTo(4)));
    public static final RegistryObject<Item> ODM_HARNESS = ITEMS.register("odm_harness",
            () -> new OdmHarnessItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ODM_BOOTS = ITEMS.register("odm_boots",
            () -> new OdmBootsItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ZEKES_GLASSES = ITEMS.register("zekes_glasses",
            () -> new ZekesGlassesItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ODM_GEAR = ITEMS.register("odm_gear",
            () -> new OdmGearItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> GAS_CANISTER = ITEMS.register("gas_canister",
            () -> new GasCanisterItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ICE_BURST = ITEMS.register("ice_burst_cluster",
            () -> new Item(new Item.Properties().stacksTo(64)) {
                @Override
                public net.minecraft.network.chat.Component getName(ItemStack stack) {
                    return net.minecraft.network.chat.Component.literal("Buz Patlaması Kristali");
                }
            });
    public static final RegistryObject<Item> PURE_TITAN_EGG = ITEMS.register("pure_titan_spawn_egg",
            () -> new ForgeSpawnEggItem(PURE_TITAN, 0xFFFFFF, 0xFFFFFF, new Item.Properties()) /* beyaz = DAoT resmi boyanmaz */);

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, MODID);
    public static final RegistryObject<SimpleParticleType> SIGNAL_SMOKE = PARTICLES.register("signal_smoke",
            () -> new SimpleParticleType(true));
    static {
        ITEMS.register("identity_reset_scroll", () -> new ResetScrollItem(new Item.Properties().stacksTo(1)));
        ledger("survey_corps_archives", Job.Regiment.SCOUT);
        ledger("garrison_ledger", Job.Regiment.GARRISON);
        ledger("military_police_ledger", Job.Regiment.MILITARY_POLICE);
        enlistment("survey_corps_enlistment", Job.SCOUT);
        enlistment("garrison_enlistment", Job.GARRISON);
        enlistment("military_police_enlistment", Job.MILITARY_POLICE);
        ITEMS.register("green_cloak", () -> new CloakItem(CloakMaterial.GREEN, ArmorItem.Type.HELMET,
                new Item.Properties().stacksTo(1), false));
        ITEMS.register("gold_cloak", () -> new CloakItem(CloakMaterial.GOLD, ArmorItem.Type.HELMET,
                new Item.Properties().stacksTo(1).rarity(Rarity.RARE), true));
        ITEMS.register("bloodline_reroll", () -> new BloodlineRerollItem(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC)));
        ITEMS.register("height_measuring_tape",
                () -> new TapeItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

        for (String name : new String[]{"commander.sasageyo", "commander.susume", "commander.erwin_speech",
                "commander.erwin_speech_ost", "commander.kenny_scream", "commander.royal_scream",
                "horse.whistle.1", "horse.whistle.2", "horse.whistle.3",
                "titan.shift", "titan.bite", "titan.steam", "titan.slash", "titan.stomp", "titan.punch", "blade.unsheathe", "command.stop", "command.continue", "titan.sad",
                "odm.trigger", "odm.hook_shoot_1", "odm.hook_shoot_2", "odm.hook_impact", "odm.retract",
                "odm.gas_boost", "odm.flight", "odm.reeling"}) {
            sound(name);
        }

        TABS.register(MODID, () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.kesif_birligi"))
                .icon(() -> new ItemStack(FLARE_GUN.get()))
                .displayItems((params, out) -> ITEMS.getEntries().forEach(i -> out.accept(i.get())))
                .build());
    }

    public KesifBirligi() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        Net.register();
        ITEMS.register(bus);
        SOUNDS.register(bus);
        TABS.register(bus);
        ENTITIES.register(bus);
        PARTICLES.register(bus);
        bus.addListener(KesifBirligi::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(PURE_TITAN.get(), PureTitan.createAttributes().build());
    }

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MODID, name)));
    }

    private static RegistryObject<Item> item(String name, int stack) {
        return ITEMS.register(name, () -> new Item(new Item.Properties().stacksTo(stack)));
    }

    private static void ledger(String name, Job.Regiment regiment) {
        ITEMS.register(name, () -> new LedgerItem(new Item.Properties().stacksTo(1), regiment));
    }

    private static void enlistment(String name, Job job) {
        ITEMS.register(name, () -> new EnlistmentItem(new Item.Properties().stacksTo(16), job));
    }
}
