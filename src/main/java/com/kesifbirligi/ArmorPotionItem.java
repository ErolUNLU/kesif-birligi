package com.kesifbirligi;

import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Zırh İksiri (DAoT ArmorPotionItem): içen şiftere sertleşme yeteneği verir ("has_hardening" etiketi). Sadece Saldırı,
 * Dişi ve Çene gücü olanlar içebilir. Eğilip sağ tıkla yere konur. Tarifi yok.
 */
public class ArmorPotionItem extends Item implements GeoItem {
    private static final Map<UUID, Long> REJECTED = new ConcurrentHashMap<>();
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public ArmorPotionItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Zırh İksiri").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal("Bazı şifterlere sertleşme yeteneği verir").withStyle(ChatFormatting.LIGHT_PURPLE));
        tip.add(Component.literal("§8Eğilip sağ tık: yere koyar."));
    }

    /** Eğilip sağ tık: yere konur. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown()) return InteractionResult.PASS;
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        if (!level.getBlockState(pos).canBeReplaced()) return InteractionResult.PASS;
        BlockState state = KesifBirligi.ARMOR_POTION_BLOCK.get().defaultBlockState();
        if (!state.canSurvive(level, pos)) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            level.setBlock(pos, state, 3);
            SoundType sound = state.getSoundType();
            level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
            if (!player.getAbilities().instabuild) context.getItemInHand().shrink(1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 32;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        if (player.getTags().contains(JawTitan.HARDENING_TAG)) {
            player.displayClientMessage(Component.literal("§7Sertleşme yeteneğin zaten var."), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!canUse(player)) {
            long now = level.getGameTime();
            Long last = REJECTED.get(player.getUUID());
            if (last == null || now - last >= 20L) {
                REJECTED.put(player.getUUID(), now);
                String msg = anyPower(player) ? "Bu şifter sertleşme kullanamaz" : "Şifter gücü gerekli";
                player.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.RED));
            }
            player.stopUsingItem();
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    /** Sadece Saldırı, Dişi ve Çene gücü olanlar (DAoT canUseHardening). */
    private static boolean canUse(Player player) {
        List<TitanPowers.Power> powers = Titans.powersOf(player.getServer(), player.getUUID());
        return powers.contains(TitanPowers.Power.SALDIRI) || powers.contains(TitanPowers.Power.DISI)
                || powers.contains(TitanPowers.Power.CENE);
    }

    private static boolean anyPower(Player player) {
        return !Titans.powersOf(player.getServer(), player.getUUID()).isEmpty();
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!(entity instanceof Player player)) return stack;
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 1.0F, 0.5F);
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            if (canUse(sp) && !sp.getTags().contains(JawTitan.HARDENING_TAG)) {
                sp.addTag(JawTitan.HARDENING_TAG);
                sp.sendSystemMessage(Component.literal("Şifter Sertleşmesi Kazanıldı").withStyle(ChatFormatting.AQUA));
            }
            if (!sp.getAbilities().instabuild) stack.shrink(1);
        }
        return stack;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new ArmorPotionRenderers.Item();
                return renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
