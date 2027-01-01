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
    /** Saf titan olarak ölen köylünün ölümü (ölüm mesajı: "X saf titan olarak öldü"). */
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> PURE_TITAN_DEATH =
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                    new net.minecraft.resources.ResourceLocation(MODID, "pure_titan_death"));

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

    // ---------- DAoT: titan mankeni, alay sancakları, üniformalar ----------
    public static final DeferredRegister<net.minecraft.world.level.block.Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    public static final DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MODID);
    public static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, MODID);

    /** Çene Titanı (şifter): DAoT boyutları 1,2 x 2,75 (model 12 blok). */
    public static final RegistryObject<EntityType<JawTitan>> JAW_TITAN = ENTITIES.register("jaw_titan",
            () -> EntityType.Builder.<JawTitan>of(JawTitan::new, MobCategory.MISC)
                    .sized(1.2F, 2.75F).fireImmune().clientTrackingRange(16).build("jaw_titan"));
    /** Yük Titanı (DAoT CartShifterTitanEntity): 2,4 x 4 (model dört ayak üstünde). */
    public static final RegistryObject<EntityType<YukTitan>> CART_TITAN = ENTITIES.register("cart_titan",
            () -> EntityType.Builder.<YukTitan>of(YukTitan::new, MobCategory.MISC)
                    .sized(2.4F, 4.0F).fireImmune().clientTrackingRange(16).build("cart_titan"));
    /** Yük Titanı'nın kayası (DAoT CartBoulderEntity). */
    public static final RegistryObject<EntityType<YukKaya>> CART_BOULDER = ENTITIES.register("cart_boulder",
            () -> EntityType.Builder.<YukKaya>of(YukKaya::new, MobCategory.MISC)
                    .sized(3.0F, 3.0F).clientTrackingRange(10).build("cart_boulder"));
    /** Saldırı Titanı (DAoT AttackTitanEntity): 2,3 x 15 (DAoT getDimensions 3 x 15, eğilince 10). */
    public static final RegistryObject<EntityType<SaldiriTitan>> ATTACK_TITAN = ENTITIES.register("attack_titan",
            () -> EntityType.Builder.<SaldiriTitan>of(SaldiriTitan::new, MobCategory.MISC)
                    .sized(2.3F, 15.0F).fireImmune().clientTrackingRange(16).build("attack_titan"));
    /** Zırhlı Titan (DAoT ArmoredTitanEntity): 3 x 15 (eğilince 10). */
    public static final RegistryObject<EntityType<ZirhliTitan>> ARMORED_TITAN = ENTITIES.register("armored_titan",
            () -> EntityType.Builder.<ZirhliTitan>of(ZirhliTitan::new, MobCategory.MISC)
                    .sized(3.0F, 15.0F).fireImmune().clientTrackingRange(16).build("armored_titan"));
    /** Dişi Titan (DAoT FemaleTitanEntity): 3 x 14 (eğilince 9,5). */
    public static final RegistryObject<EntityType<DisiTitan>> FEMALE_TITAN = ENTITIES.register("female_titan",
            () -> EntityType.Builder.<DisiTitan>of(DisiTitan::new, MobCategory.MISC)
                    .sized(3.0F, 14.0F).fireImmune().clientTrackingRange(16).build("female_titan"));
    /** Savaş Çekici Titanı (DAoT WarhammerTitanEntity): 3 x 13 (eğilince 7). */
    public static final RegistryObject<EntityType<SavasCekiciTitan>> WARHAMMER_TITAN = ENTITIES.register("warhammer_titan",
            () -> EntityType.Builder.<SavasCekiciTitan>of(SavasCekiciTitan::new, MobCategory.MISC)
                    .sized(3.0F, 13.0F).fireImmune().clientTrackingRange(16).build("warhammer_titan"));
    /** Kurucu Titan (Spring DAoT eklentisi FoundingTitanEntity): Saldırı Titanı gibi 3 x 15. */
    public static final RegistryObject<EntityType<KurucuTitan>> FOUNDING_TITAN = ENTITIES.register("founding_titan",
            () -> EntityType.Builder.<KurucuTitan>of(KurucuTitan::new, MobCategory.MISC)
                    .sized(3.0F, 15.0F).fireImmune().clientTrackingRange(16).build("founding_titan"));
    /** Kurucu Titan II (eklenti Founding2TitanEntity): model 4,67 kat büyük, kutusu Saldırı Titanı'nınki (3 x 15). */
    public static final RegistryObject<EntityType<KurucuDevTitan>> FOUNDING2_TITAN = ENTITIES.register("founding_2_titan",
            () -> EntityType.Builder.<KurucuDevTitan>of(KurucuDevTitan::new, MobCategory.MISC)
                    .sized(3.0F, 15.0F).fireImmune().clientTrackingRange(16).build("founding_2_titan"));
    /** Ymir Kurucu Titanı (eklenti YmirFoundingTitanEntity): 14 x 70. */
    public static final RegistryObject<EntityType<YmirTitan>> YMIR_TITAN = ENTITIES.register("ymirfounding",
            () -> EntityType.Builder.<YmirTitan>of(YmirTitan::new, MobCategory.MISC)
                    .sized(14.0F, 70.0F).fireImmune().clientTrackingRange(16).build("ymirfounding"));
    /** Savaş Çekici'nin kristali (DAoT CrystalShellWarhammerEntity). */
    public static final RegistryObject<EntityType<KristalKabuk>> CRYSTAL_SHELL = ENTITIES.register("crystal_shell_warhammer",
            () -> EntityType.Builder.<KristalKabuk>of(KristalKabuk::new, MobCategory.MISC)
                    .sized(1.5F, 3.0F).fireImmune().clientTrackingRange(16).updateInterval(20).build("crystal_shell_warhammer"));
    /** Kristal Uyku (DAoT FemaleCrystalShellEntity). */
    public static final RegistryObject<EntityType<KristalUyku>> CRYSTAL_SLEEP = ENTITIES.register("crystal_shell_female",
            () -> EntityType.Builder.<KristalUyku>of(KristalUyku::new, MobCategory.MISC)
                    .sized(2.5F, 3.5F).fireImmune().clientTrackingRange(16).build("crystal_shell_female"));
    /** Savaş Çekici'nin dikeni (DAoT WarhammerSpikeEntity). */
    public static final RegistryObject<EntityType<SavasDiken>> WARHAMMER_SPIKE = ENTITIES.register("warhammer_spike",
            () -> EntityType.Builder.<SavasDiken>of(SavasDiken::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F).fireImmune().clientTrackingRange(16).updateInterval(10).build("warhammer_spike"));
    public static final RegistryObject<EntityType<TitanDummy>> TITAN_DUMMY = ENTITIES.register("titan_dummy",
            () -> EntityType.Builder.<TitanDummy>of(TitanDummy::new, MobCategory.MISC)
                    .sized(2.0F, 11.5F).fireImmune().clientTrackingRange(10).build("titan_dummy"));
    public static final RegistryObject<net.minecraft.world.level.block.Block> TITAN_DUMMY_BLOCK = BLOCKS.register("titan_dummy", TitanDummyBlock::new);

    public static final java.util.Map<RegimentBanner.Kind, RegistryObject<net.minecraft.world.level.block.Block>> BANNERS = new java.util.EnumMap<>(RegimentBanner.Kind.class);
    public static final java.util.Map<RegimentBanner.Kind, RegistryObject<net.minecraft.world.level.block.Block>> WALL_BANNERS = new java.util.EnumMap<>(RegimentBanner.Kind.class);
    static {
        for (RegimentBanner.Kind kind : RegimentBanner.Kind.values()) {
            RegistryObject<net.minecraft.world.level.block.Block> standing = BLOCKS.register(kind.id + "_banner", () -> new RegimentBanner.Standing(kind));
            BANNERS.put(kind, standing);
            WALL_BANNERS.put(kind, BLOCKS.register(kind.id + "_wall_banner", () -> new RegimentBanner.Wall(kind, standing.get())));
        }
    }
    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<RegimentBanner.Entity>> REGIMENT_BANNER_BE =
            BLOCK_ENTITIES.register("regiment_banner", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(RegimentBanner.Entity::new,
                    java.util.stream.Stream.concat(BANNERS.values().stream(), WALL_BANNERS.values().stream())
                            .map(RegistryObject::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));
    /** Zırh İksiri (DAoT): eşya, yere konmuş hali ve blok varlığı. */
    // Yollar boyutu (DAoT): kum, koyu kum ve yarım blokları
    public static final DeferredRegister<com.mojang.serialization.Codec<? extends net.minecraft.world.level.chunk.ChunkGenerator>> CHUNK_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, MODID);
    public static final RegistryObject<com.mojang.serialization.Codec<PathsChunkGenerator>> PATHS_GENERATOR =
            CHUNK_GENERATORS.register("paths", () -> PathsChunkGenerator.CODEC);
    public static final RegistryObject<net.minecraft.world.level.block.Block> PATH_SAND = pathBlock("path_sand",
            () -> new net.minecraft.world.level.block.SandBlock(13952753, pathProps()));
    public static final RegistryObject<net.minecraft.world.level.block.Block> DARK_PATH_SAND = pathBlock("dark_path_sand",
            () -> new net.minecraft.world.level.block.SandBlock(13952753, pathProps()));
    public static final RegistryObject<net.minecraft.world.level.block.Block> PATH_SAND_SLAB = pathBlock("path_sand_slab",
            () -> new net.minecraft.world.level.block.SlabBlock(pathProps()));
    public static final RegistryObject<net.minecraft.world.level.block.Block> DARK_PATH_SAND_SLAB = pathBlock("dark_path_sand_slab",
            () -> new net.minecraft.world.level.block.SlabBlock(pathProps()));

    private static net.minecraft.world.level.block.state.BlockBehaviour.Properties pathProps() {
        return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().strength(0.5F)
                .sound(net.minecraft.world.level.block.SoundType.SAND).mapColor(net.minecraft.world.level.material.MapColor.SAND);
    }

    private static RegistryObject<net.minecraft.world.level.block.Block> pathBlock(String id,
                                                                                   java.util.function.Supplier<net.minecraft.world.level.block.Block> block) {
        RegistryObject<net.minecraft.world.level.block.Block> registered = BLOCKS.register(id, block);
        ITEMS.register(id, () -> new net.minecraft.world.item.BlockItem(registered.get(), new Item.Properties()));
        return registered;
    }

    public static final RegistryObject<net.minecraft.world.level.block.Block> ARMOR_POTION_BLOCK = BLOCKS.register("armor_potion", ArmorPotionBlock::new);
    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<ArmorPotionBlock.Entity>> ARMOR_POTION_BE =
            BLOCK_ENTITIES.register("armor_potion", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(ArmorPotionBlock.Entity::new,
                    ARMOR_POTION_BLOCK.get()).build(null));
    public static final RegistryObject<Item> ARMOR_POTION = ITEMS.register("armor_potion",
            () -> new ArmorPotionItem(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC)));

    /** DAoT sertleşmiş bloklar: obsidyen kadar sert ve patlamaya dayanıklı, yarı saydam, cam sesli (kristaller yarı sertlikte). */
    public static final RegistryObject<net.minecraft.world.level.block.Block> HARDENED_CRYSTAL_BLOCK =
            hardened("hardened_crystal_block", () -> new net.minecraft.world.level.block.HalfTransparentBlock(hardenedProps(25.0F)));
    public static final RegistryObject<net.minecraft.world.level.block.Block> DEEP_HARDENED_CRYSTAL_BLOCK =
            hardened("deep_hardened_crystal_block", () -> new net.minecraft.world.level.block.HalfTransparentBlock(hardenedProps(25.0F)));
    public static final RegistryObject<net.minecraft.world.level.block.Block> HARDENED_BLOCK =
            hardened("hardened_block", () -> new net.minecraft.world.level.block.HalfTransparentBlock(hardenedProps(50.0F)));
    public static final RegistryObject<net.minecraft.world.level.block.Block> HARDENED_SLAB =
            hardened("hardened_slab", () -> new net.minecraft.world.level.block.SlabBlock(hardenedProps(50.0F)));
    public static final RegistryObject<net.minecraft.world.level.block.Block> HARDENED_STAIRS =
            hardened("hardened_stairs", () -> new net.minecraft.world.level.block.StairBlock(() -> HARDENED_BLOCK.get().defaultBlockState(), hardenedProps(50.0F)));
    public static final RegistryObject<net.minecraft.world.level.block.Block> ULTRA_HARDENED_BLOCK =
            hardened("ultra_hardened_block", () -> new net.minecraft.world.level.block.HalfTransparentBlock(hardenedProps(50.0F)));
    public static final RegistryObject<net.minecraft.world.level.block.Block> ULTRA_HARDENED_SLAB =
            hardened("ultra_hardened_slab", () -> new net.minecraft.world.level.block.SlabBlock(hardenedProps(50.0F)));
    public static final RegistryObject<net.minecraft.world.level.block.Block> ULTRA_HARDENED_STAIRS =
            hardened("ultra_hardened_stairs", () -> new net.minecraft.world.level.block.StairBlock(() -> ULTRA_HARDENED_BLOCK.get().defaultBlockState(), hardenedProps(50.0F)));

    private static net.minecraft.world.level.block.state.BlockBehaviour.Properties hardenedProps(float hardness) {
        return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().strength(hardness, 1200.0F)
                .sound(net.minecraft.world.level.block.SoundType.GLASS).mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_BLUE)
                .requiresCorrectToolForDrops().noOcclusion();
    }

    private static RegistryObject<net.minecraft.world.level.block.Block> hardened(String id,
                                                                                  java.util.function.Supplier<net.minecraft.world.level.block.Block> block) {
        RegistryObject<net.minecraft.world.level.block.Block> registered = BLOCKS.register(id, block);
        ITEMS.register(id, () -> new net.minecraft.world.item.BlockItem(registered.get(), new Item.Properties()));
        return registered;
    }
    public static final RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<UniformClipRecipe>> UNIFORM_CLIP = RECIPE_SERIALIZERS.register("uniform_clip",
            () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>((id, category) -> new UniformClipRecipe(id, category, true)));
    public static final RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<UniformClipRecipe>> UNIFORM_UNCLIP = RECIPE_SERIALIZERS.register("uniform_unclip",
            () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>((id, category) -> new UniformClipRecipe(id, category, false)));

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
    // Günlük: herkesin yazabildiği defter ve moda gömülü üç hazır kitap
    public static final RegistryObject<Item> JOURNAL = ITEMS.register("journal", () -> new JournalItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BOOK_ADA = ITEMS.register("book_ada", () -> new PresetBookItem("ada", new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BOOK_DENEK = ITEMS.register("book_denek", () -> new PresetBookItem("denek", new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BOOK_VARIS = ITEMS.register("book_varis", () -> new PresetBookItem("varis", new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BOOK_RAPOR = ITEMS.register("book_rapor", () -> new PresetBookItem("rapor", new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> VILLAGER_SEAL = ITEMS.register("villager_seal",
            () -> new VillagerSealItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> VINTAGE_WINE = ITEMS.register("vintage_wine",
            () -> new WineItem(new Item.Properties().stacksTo(16), false));
    public static final RegistryObject<Item> MARLEYAN_WINE = ITEMS.register("marleyan_wine",
            () -> new WineItem(new Item.Properties().stacksTo(16), true));
    public static final RegistryObject<Item> ICE_BURST = ITEMS.register("ice_burst_cluster",
            () -> new Item(new Item.Properties().stacksTo(64)) {
                @Override
                public net.minecraft.network.chat.Component getName(ItemStack stack) {
                    return net.minecraft.network.chat.Component.literal("Buz Patlaması Kristali");
                }
            });
    public static final RegistryObject<Item> PURE_TITAN_EGG = ITEMS.register("pure_titan_spawn_egg",
            () -> new ForgeSpawnEggItem(PURE_TITAN, 0xFFFFFF, 0xFFFFFF, new Item.Properties()) /* beyaz = DAoT resmi boyanmaz */);

    public static final DeferredRegister<net.minecraft.world.effect.MobEffect> MOB_EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, MODID);
    /** Bıçakla kesilen el: 3 dakika kanar, kanarken dönüşmek için ısırmaya gerek kalmaz. */
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> KANAMA = MOB_EFFECTS.register("kanama", Kanama::new);
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, MODID);
    public static final RegistryObject<SimpleParticleType> SIGNAL_SMOKE = PARTICLES.register("signal_smoke",
            () -> new SimpleParticleType(true));
    /** DAoT ense buharı, titan izi buharı ve inen oyuncunun dumanı. */
    public static final RegistryObject<SimpleParticleType> NAPE_STEAM = PARTICLES.register("nape_steam",
            () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> SHIFTER_TRAIL = PARTICLES.register("shifter_trail",
            () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> PLAYER_DISMOUNT = PARTICLES.register("player_dismount",
            () -> new SimpleParticleType(false));
    /** DAoT ShiftSteam: dönüşümde titanın iskeleti boyunca çıkan buhar. */
    public static final RegistryObject<SimpleParticleType> COLOSSAL_NAPE_TRAIL = PARTICLES.register("colossal_nape_trail",
            () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> COLOSSAL_BODY_STEAM = PARTICLES.register("colossal_body_steam",
            () -> new SimpleParticleType(false));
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
        ITEMS.register("black_cloak", () -> new CloakItem(CloakMaterial.BLACK, ArmorItem.Type.HELMET,
                new Item.Properties().stacksTo(1), false, "cloak_black"));
        wear("uniform", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "uniform", "uniform", "uniform_clipped");
        wear("garrison_uniform", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "uniform", "garrisonuniform", "garrisonuniform_clipped");
        wear("scout_uniform", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "uniform", "scoutuniform", "scoutuniform_clipped");
        wear("military_police_uniform", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "uniform", "militarypoliceuniform", "militarypoliceuniform_clipped");
        wear("trench_coat", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "trench_coat", "trench_coat", null);
        wear("trench_coat_garrison", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "trench_coat_garrison", "trench_coat_garrison", null);
        wear("trench_coat_scout", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "trench_coat_scout", "trench_coat_scout", null);
        wear("trench_coat_military_police", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "trench_coat_military_police", "trench_coat_military_police", null);
        wear("trench_coat_royal", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "trench_coat_royal", "trench_coat_royal", null);
        wear("commander_trench_coat", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "commander_trench_coat", "commander_trench_coat", null);
        wear("commander_trench_coat_garrison", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "commander_trench_coat_garrison", "commander_trench_coat_garrison", null);
        wear("commander_trench_coat_scout", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "commander_trench_coat_scout", "commander_trench_coat_scout", null);
        wear("commander_trench_coat_military_police", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "commander_trench_coat_military_police", "commander_trench_coat_military_police", null);
        wear("marley_trench_coat", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "marley_trench_coat_noband", "marley_trench_coat", null);
        wear("marley_cadet_trench_coat", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "marley_trench_coat", "marley_trench_coat_warrior_candidate", null);
        wear("marley_trench_coat_warrior", ArmorItem.Type.CHESTPLATE, WearableItem.Material.LEATHER, "marley_trench_coat_warrior", "marley_trench_coat_warrior", null);
        wear("marley_uniform_helmet", ArmorItem.Type.HELMET, WearableItem.Material.MARLEY, "marley_uniform_helmet", "marley_uniform", null);
        wear("marley_uniform_chestplate", ArmorItem.Type.CHESTPLATE, WearableItem.Material.MARLEY, "marley_uniform_chestplate", "marley_uniform", null);
        wear("marley_uniform_leggings", ArmorItem.Type.LEGGINGS, WearableItem.Material.MARLEY, "marley_uniform_leggings", "marley_uniform", null);
        wear("marley_uniform_boots", ArmorItem.Type.BOOTS, WearableItem.Material.MARLEY, "marley_uniform_boots", "marley_uniform", null);
        wear("marley_eldian_uniform_helmet", ArmorItem.Type.HELMET, WearableItem.Material.MARLEY, "marley_eldian_uniform_helmet", "marley_eldian_uniform", null);
        wear("marley_eldian_uniform_chestplate", ArmorItem.Type.CHESTPLATE, WearableItem.Material.MARLEY, "marley_eldian_uniform_chestplate", "marley_eldian_uniform", null);
        // Kol bantları: Curios'taki Kol Bandı slotuna takılır
        for (String band : new String[]{"eldian", "soldier", "cadet", "warrior"}) {
            ITEMS.register("marley_armband_" + band, () -> new ArmbandItem(WearableItem.Material.LEATHER, ArmorItem.Type.CHESTPLATE,
                    new Item.Properties().stacksTo(1), "marley_armband_" + band, "marley_armband_" + band));
        }
        wear("red_scarf", ArmorItem.Type.HELMET, WearableItem.Material.RED_SCARF, "red_scarf", "red_scarf", null);
        ITEMS.register("kennyhat", () -> new WearableItem(WearableItem.Material.KENNY, ArmorItem.Type.HELMET,
                new Item.Properties().stacksTo(1).rarity(Rarity.EPIC), "kennyhat", "kennyhat", null) {
            @Override
            public Component getName(ItemStack stack) {
                return Component.literal("§l§8Kenny'nin Şapkası");
            }
        });
        wear("cultist_robe", ArmorItem.Type.CHESTPLATE, WearableItem.Material.CULTIST, "cultist_robes", "cultist_robes", null);
        for (RegimentBanner.Kind kind : RegimentBanner.Kind.values()) {
            ITEMS.register(kind.id + "_banner", () -> new RegimentBannerItem(BANNERS.get(kind).get(), WALL_BANNERS.get(kind).get(), kind,
                    new Item.Properties().stacksTo(16)));
        }
        ITEMS.register("titan_dummy", () -> new TitanDummyBlock.Item(TITAN_DUMMY_BLOCK.get(), new Item.Properties()));
        ITEMS.register("bloodline_reroll", () -> new BloodlineRerollItem(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC)));
        ITEMS.register("height_measuring_tape",
                () -> new TapeItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

        for (String name : new String[]{"commander.sasageyo", "commander.susume", "commander.erwin_speech",
                "commander.erwin_speech_ost", "commander.kenny_scream", "commander.royal_scream",
                "horse.whistle.1", "horse.whistle.2", "horse.whistle.3",
                "titan.shift", "titan.bite", "titan.steam", "titan.slash", "titan.stomp", "titan.punch", "blade.unsheathe", "command.stop", "command.continue", "titan.sad",
                "odm.trigger", "odm.hook_shoot_1", "odm.hook_shoot_2", "odm.hook_impact", "odm.retract",
                "odm.gas_boost", "odm.flight", "odm.reeling",
                "shift.handbite", "shift.chargeup", "shift.titanshift", "shift.attackroar", "shift.armoredroar",
                "shifter.flesh_impact", "shifter.steam_poof", "shifter.impact", "shifter.flesh_hit", "shifter.slash", "shifter.attack_roar",
                "shifter.armored_stomp_1", "shifter.armored_stomp_2", "shifter.armored_stomp_3", "shifter.armored_shatter", "shifter.flesh_impact_light",
                "shifter.flesh_impact_4", "shifter.ymir_scream", "shifter.female_roar"}) {
            sound(name);
        }

        TABS.register(MODID, () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.kesif_birligi"))
                .icon(() -> new ItemStack(SYRINGE.get()))
                .displayItems((params, out) -> ITEMS.getEntries().forEach(i -> out.accept(i.get())))
                .build());
    }

    public KesifBirligi() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        Net.register();
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(net.minecraftforge.fml.config.ModConfig.Type.COMMON,
                KbConfig.SPEC, "kesif_birligi-common.toml");
        ITEMS.register(bus);
        SOUNDS.register(bus);
        TABS.register(bus);
        ENTITIES.register(bus);
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
        RECIPE_SERIALIZERS.register(bus);
        PARTICLES.register(bus);
        MOB_EFFECTS.register(bus);
        CHUNK_GENERATORS.register(bus);
        bus.addListener(KesifBirligi::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(PURE_TITAN.get(), PureTitan.createAttributes().build());
        event.put(TITAN_DUMMY.get(), TitanDummy.createAttributes().build());
        event.put(JAW_TITAN.get(), ShifterTitan.createAttributes().build());
        event.put(CART_TITAN.get(), ShifterTitan.createAttributes().build());
        event.put(ATTACK_TITAN.get(), SaldiriTitan.createAttackAttributes().build());
        event.put(ARMORED_TITAN.get(), ZirhliTitan.createArmoredAttributes().build());
        event.put(FEMALE_TITAN.get(), DisiTitan.createFemaleAttributes().build());
        event.put(WARHAMMER_TITAN.get(), SavasCekiciTitan.createWarhammerAttributes().build());
        event.put(FOUNDING_TITAN.get(), KurucuTitan.createFoundingAttributes().build());
        event.put(FOUNDING2_TITAN.get(), KurucuTitan.createFoundingAttributes().build());
        event.put(YMIR_TITAN.get(), YmirTitan.createYmirAttributes().build());
    }

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MODID, name)));
    }

    private static RegistryObject<Item> item(String name, int stack) {
        return ITEMS.register(name, () -> new Item(new Item.Properties().stacksTo(stack)));
    }

    private static void wear(String name, ArmorItem.Type type, WearableItem.Material material, String geo, String texture, @Nullable String clipped) {
        ITEMS.register(name, () -> new WearableItem(material, type, new Item.Properties().stacksTo(1), geo, texture, clipped));
    }

    private static void ledger(String name, Job.Regiment regiment) {
        ITEMS.register(name, () -> new LedgerItem(new Item.Properties().stacksTo(1), regiment));
    }

    private static void enlistment(String name, Job job) {
        ITEMS.register(name, () -> new EnlistmentItem(new Item.Properties().stacksTo(16), job));
    }
}
