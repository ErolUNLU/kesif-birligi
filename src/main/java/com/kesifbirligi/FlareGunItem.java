package com.kesifbirligi;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

public class FlareGunItem extends Item {
    public FlareGunItem(Properties properties) {
        super(properties);
    }

    public static FlareColor getColor(ItemStack stack) {
        return FlareColor.byId(stack.hasTag() ? stack.getTag().getInt("FlareColor") : 0);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        // Eğilerek sağ tık: rengi değiştir
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                FlareColor next = FlareColor.byId(getColor(stack).ordinal() + 1);
                stack.getOrCreateTag().putInt("FlareColor", next.ordinal());
                player.displayClientMessage(Component.literal("§7🎆 Fişek: " + next.label + " §8» §f" + next.meaning), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                KesifBirligi.FLARE_SHOOT.get(), SoundSource.PLAYERS, 2.5F, 1.0F);
        if (!level.isClientSide()) {
            FlareEntity flare = new FlareEntity(level, player, getColor(stack));
            flare.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.8F, 0.5F);
            level.addFreshEntity(flare);
        } else {
            Vec3 look = player.getLookAngle();
            Vec3 muzzle = player.getEyePosition().add(look.scale(0.75));
            for (int i = 0; i < 4; i++) {
                level.addParticle(ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z,
                        look.x * 0.08, look.y * 0.08 + 0.02, look.z * 0.08);
                level.addParticle(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z,
                        look.x * 0.04, look.y * 0.04, look.z * 0.04);
            }
        }
        player.getCooldowns().addCooldown(this, KbConfig.ticks(KbConfig.FLARE_CD));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal("§7Yüklü fişek: " + getColor(stack).label + " §8(" + getColor(stack).meaning + ")"));
        tip.add(Component.translatable("item.kesif_birligi.flare_gun.desc"));
        tip.add(Component.literal("§8Eğil + sağ tık: Fişek rengini değiştirir."));
    }
}
