package com.kesifbirligi;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Consumer;

/**
 * Manevra Kabzası (DAoT'taki ODM Grip). R ile Ultra Sert Çelik Bıçak takılır.
 * Bıçak her vuruşta körelir, 40 vuruşta kırılıp düşer. Titanların ensesini ve gözünü sadece bu keser.
 */
public class BladeItem extends Item implements GeoItem {
    public enum State {EMPTY, FRESH, CHIPPED_1, CHIPPED_2, CHIPPED_3}

    public static int maxWear() {
        return Math.max(1, KbConfig.i(KbConfig.BLADE_WEAR));
    }

    private static final String STATE = "BladeState", WEAR = "BladeWear", EJECT = "Eject", EJECT_START = "EjectStart", VISUAL = "VisualState";

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private Multimap<Attribute, AttributeModifier> loadedModifiers;
    private double loadedDamage = Double.NaN;

    public BladeItem(Properties properties) {
        super(properties);
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    /** Kılıç hasarı ayardan gelir; değişirse yeniden kurulur. */
    private Multimap<Attribute, AttributeModifier> loadedModifiers() {
        double damage = KbConfig.d(KbConfig.BLADE_DAMAGE);
        if (loadedModifiers == null || damage != loadedDamage) {
            loadedDamage = damage;
            loadedModifiers = ImmutableMultimap.<Attribute, AttributeModifier>builder()
                    .put(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Bıçak", damage, AttributeModifier.Operation.ADDITION))
                    .put(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Bıçak", -2.0, AttributeModifier.Operation.ADDITION))
                    .build();
        }
        return loadedModifiers;
    }

    // ---------- Durum ----------

    public static State state(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        int i = tag == null ? 0 : tag.getInt(STATE);
        return State.values()[Math.max(0, Math.min(i, State.values().length - 1))];
    }

    public static boolean isLoaded(ItemStack stack) {
        return stack.getItem() instanceof BladeItem && state(stack) != State.EMPTY;
    }

    /** Bıçak düşerken bir süre eski bıçak görünür. */
    public static State visualState(ItemStack stack, long gameTime) {
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.getBoolean(EJECT) && gameTime - tag.getLong(EJECT_START) < 18) {
            return State.values()[Math.max(0, Math.min(tag.getInt(VISUAL), State.values().length - 1))];
        }
        return state(stack);
    }

    public static int wear(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : tag.getInt(WEAR);
    }

    public static void reload(ItemStack stack) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt(STATE, State.FRESH.ordinal());
        tag.putInt(WEAR, 0);
        tag.putBoolean(EJECT, false);
    }

    /** Bıçağı düşürür, kabza boşalır. */
    public static void eject(ItemStack stack, LivingEntity holder, InteractionHand hand) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt(VISUAL, state(stack).ordinal());
        tag.putBoolean(EJECT, true);
        tag.putLong(EJECT_START, holder.level().getGameTime());
        tag.putInt(STATE, State.EMPTY.ordinal());
        tag.putInt(WEAR, 0);
        if (holder.level() instanceof ServerLevel sl && stack.getItem() instanceof BladeItem item) {
            item.triggerAnim(holder, GeoItem.getOrAssignId(stack, sl), "controller",
                    hand == InteractionHand.MAIN_HAND ? "ejectright" : "ejectleft");
        }
    }

    /** Bıçağı köreltir. Kırılınca düşer. Elde iki kabza varsa ikisi birlikte körelir. */
    public static void addWear(ItemStack stack, int amount, LivingEntity holder) {
        if (!isLoaded(stack) || amount <= 0) return;
        int max = maxWear();
        int wear = Math.min(wear(stack) + amount, max);
        State before = state(stack);
        if (wear >= max) {
            InteractionHand hand = holder.getMainHandItem() == stack ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            eject(stack, holder, hand);
            if (holder instanceof ServerPlayer p) p.displayClientMessage(Keys.line("§c✖ Bıçağın kırıldı! §7Yenisini tak: ", Keys.RELOAD, ""), true);
        } else {
            State next = wear * 4 >= max * 3 ? State.CHIPPED_3 : wear * 2 >= max ? State.CHIPPED_2 : wear * 4 >= max ? State.CHIPPED_1 : State.FRESH;
            CompoundTag tag = stack.getOrCreateTag();
            tag.putInt(WEAR, wear);
            tag.putInt(STATE, next.ordinal());
        }
        if (state(stack) != before) {
            holder.level().playSound(null, holder.getX(), holder.getY(), holder.getZ(), SoundEvents.ITEM_BREAK,
                    SoundSource.PLAYERS, 1.0F, 1.5F + holder.getRandom().nextFloat() * 0.1F);
        }
        syncOtherHand(stack, holder);
    }

    private static void syncOtherHand(ItemStack used, LivingEntity holder) {
        ItemStack other = holder.getMainHandItem() == used ? holder.getOffhandItem() : holder.getMainHandItem();
        if (other == used || !(other.getItem() instanceof BladeItem)) return;
        CompoundTag from = used.getOrCreateTag();
        boolean wasLoaded = isLoaded(other);
        CompoundTag to = other.getOrCreateTag();
        to.putInt(WEAR, from.getInt(WEAR));
        if (from.getInt(STATE) == State.EMPTY.ordinal() && wasLoaded) {
            InteractionHand hand = holder.getMainHandItem() == other ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            eject(other, holder, hand);
        } else if (wasLoaded) {
            to.putInt(STATE, from.getInt(STATE));
        }
    }

    /** R tuşu: bıçak takılıysa çıkarır, değilse envanterden takar (iki elde kabza varsa ikisine). */
    public static void handleReload(ServerPlayer p) {
        if (p == null || Titans.inTitanForm(p) || p.getVehicle() instanceof PureTitan) return;
        ItemStack main = p.getMainHandItem(), off = p.getOffhandItem();
        boolean hasMain = main.getItem() instanceof BladeItem, hasOff = off.getItem() instanceof BladeItem;
        if (!hasMain && !hasOff) return;
        boolean mainLoaded = hasMain && isLoaded(main), offLoaded = hasOff && isLoaded(off);
        if (mainLoaded || offLoaded) {
            if (mainLoaded) ejectByHand(p, main, InteractionHand.MAIN_HAND);
            if (offLoaded) ejectByHand(p, off, InteractionHand.OFF_HAND);
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.0F, 1.5F);
            return;
        }
        int needed = (hasMain ? 1 : 0) + (hasOff ? 1 : 0);
        if (!p.isCreative()) {
            int count = 0;
            for (ItemStack s : p.getInventory().items) if (s.getItem() instanceof UltrahardBladeItem) count += s.getCount();
            if (count < needed) {
                p.displayClientMessage(Component.literal("§c✖ Envanterinde yeterli Ultra Sert Çelik Bıçak yok."), true);
                return;
            }
            int left = needed;
            for (ItemStack s : p.getInventory().items) {
                if (left <= 0) break;
                if (!(s.getItem() instanceof UltrahardBladeItem)) continue;
                int take = Math.min(left, s.getCount());
                s.shrink(take);
                left -= take;
            }
        }
        if (hasMain) reload(main);
        if (hasOff) reload(off);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), Titans.sound("blade.unsheathe"), SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    /** Hiç kullanılmamış bıçak çıkarılırsa envantere geri döner, kullanılmışsa düşüp kaybolur. */
    private static void ejectByHand(ServerPlayer p, ItemStack stack, InteractionHand hand) {
        boolean fresh = wear(stack) == 0;
        eject(stack, p, hand);
        if (fresh) {
            ItemStack blade = new ItemStack(KesifBirligi.ULTRAHARD_BLADE.get());
            if (!p.getInventory().add(blade)) p.drop(blade, false);
        }
    }

    // ---------- Eşya davranışı ----------

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(state(stack) == State.EMPTY ? "Manevra Kabzası" : "Manevra Kabzası (Bıçaklı)");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal("§8Bir titanın etini kesecek kadar sağlam."));
        if (isLoaded(stack)) {
            tip.add(Component.literal("§7Keskinlik: §f" + (maxWear() - wear(stack)) + "§7/" + maxWear()));
            tip.add(Keys.line("§7Bıçağı çıkar: ", Keys.RELOAD, ""));
        } else {
            tip.add(Keys.line("§7Bıçak tak: ", Keys.RELOAD, ""));
        }
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot == EquipmentSlot.MAINHAND && isLoaded(stack)) return loadedModifiers();
        return ImmutableMultimap.of();
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        addWear(stack, 1, attacker);
        return true;
    }

    /** Elinde bıçaksız kabza varsa ara ara hatırlatır. */
    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return !player.isCreative();
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new BladeRenderer();
                return renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "controller", 0, state -> PlayState.STOP)
                .triggerableAnim("ejectright", RawAnimation.begin().thenPlay("animation.blade.ejectright"))
                .triggerableAnim("ejectleft", RawAnimation.begin().thenPlay("animation.blade.ejectleft")));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
