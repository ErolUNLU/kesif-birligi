package com.kesifbirligi;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Şırınga. Boşsa titanlardan veya titan kullanıcısından omurilik sıvısı çeker,
 * doluysa bir oyuncuya ya da köylüye enjekte edilir. Asıl işlemler Titans sınıfında.
 */
public class SyringeItem extends Item {
    public static final int USE_TICKS = 30;
    public final boolean filled;

    public SyringeItem(Properties properties, boolean filled) {
        super(properties);
        this.filled = filled;
    }

    // ---------- Sıvı bilgisi ----------

    /** Sıvının kaynağı: kaynak yoksa genel titan sıvısıdır. */
    public record Fluid(String name, @Nullable UUID source, boolean royal, boolean power) {
        public static final Fluid GENERIC = new Fluid("", null, false, false);

        /** Hem kraliyet kanı hem titan gücü olan birinin sıvısı: dönüşen titan onu dinler. */
        public boolean special() {
            return source != null && royal && power;
        }
    }

    public static Fluid fluid(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains("Fluid")) return Fluid.GENERIC;
        CompoundTag f = tag.getCompound("Fluid");
        return new Fluid(f.getString("Name"), f.hasUUID("Source") ? f.getUUID("Source") : null,
                f.getBoolean("Royal"), f.getBoolean("Power"));
    }

    public static ItemStack withFluid(Fluid fluid) {
        ItemStack stack = new ItemStack(KesifBirligi.SYRINGE.get());
        if (fluid.source() != null) {
            CompoundTag f = new CompoundTag();
            f.putString("Name", fluid.name());
            f.putUUID("Source", fluid.source());
            f.putBoolean("Royal", fluid.royal());
            f.putBoolean("Power", fluid.power());
            stack.getOrCreateTag().put("Fluid", f);
        }
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (!filled) return Component.literal("Boş Şırınga");
        Fluid f = fluid(stack);
        if (f.source() == null) return Component.literal("Titan Omurilik Sıvısı").withStyle(ChatFormatting.YELLOW);
        return Component.literal(f.name() + " Omurilik Sıvısı").withStyle(f.special() ? ChatFormatting.GOLD : ChatFormatting.YELLOW);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        if (!filled) {
            tip.add(Component.literal("§7Canlı bir titana sağ tık basılı tut: sıvı çeker."));
            tip.add(Component.literal("§7Titan kullanıcısıysan eğilip sağ tık basılı tut: kendi sıvını çekersin."));
            return;
        }
        Fluid f = fluid(stack);
        if (f.special()) tip.add(Component.literal("§6👑 Kraliyet kanı ve titan gücü taşıyor."));
        tip.add(Component.literal("§7Bir oyuncuya veya köylüye sağ tık basılı tut: Enjekte eder."));
        tip.add(Component.literal("§7Eğilip havaya sağ tık basılı tut: Kendine enjekte eder."));
        tip.add(Component.literal("§8Enjekte edilen, ölümcül hasar alınca saf titana dönüşür."));
    }

    // ---------- Kullanım ----------

    @Override
    public int getUseDuration(ItemStack stack) {
        return USE_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Havaya eğilerek sağ tık: boşsa kendi sıvını çeker, doluysa kendine enjekte eder
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer sp && !(filled ? Titans.beginSelfInject(sp) : Titans.beginSelfDraw(sp))) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (!level.isClientSide() && user instanceof ServerPlayer p) Titans.tickSyringe(p);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!level.isClientSide() && user instanceof ServerPlayer p) return Titans.finishSyringe(p, stack);
        return stack;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
        if (!level.isClientSide() && user instanceof ServerPlayer p) Titans.cancelSyringe(p);
    }
}
