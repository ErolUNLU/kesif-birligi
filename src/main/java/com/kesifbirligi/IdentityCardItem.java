package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** Kimlik kartı: sağ tık kendi dosyanı açar, bir oyuncuya sağ tık kartı ona gösterir. */
public class IdentityCardItem extends Item {
    public IdentityCardItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static UUID owner(ItemStack stack) {
        return stack.hasTag() && stack.getTag().hasUUID("Owner") ? stack.getTag().getUUID("Owner") : null;
    }

    public static ItemStack create(ServerPlayer owner) {
        ItemStack card = new ItemStack(KesifBirligi.IDENTITY_CARD.get());
        card.getOrCreateTag().putUUID("Owner", owner.getUUID());
        return card;
    }

    /** Aynı sahibin kartı zaten envanterde yoksa yeni kart verir. */
    public static void give(ServerPlayer p) {
        for (ItemStack s : p.getInventory().items) {
            if (s.getItem() instanceof IdentityCardItem && p.getUUID().equals(owner(s))) return;
        }
        ItemStack card = create(p);
        if (!p.getInventory().add(card)) p.drop(card, false);
    }

    private static void show(ServerPlayer viewer, UUID owner) {
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new Net.OpenCard(owner));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (user instanceof ServerPlayer p) {
            UUID owner = owner(stack);
            show(p, owner != null ? owner : p.getUUID());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof Player)) return InteractionResult.PASS;
        if (user instanceof ServerPlayer holder && target instanceof ServerPlayer viewer) {
            UUID owner = owner(stack);
            show(viewer, owner != null ? owner : holder.getUUID());
            holder.sendSystemMessage(Component.literal("§7🪪 Kimliğini ").append(viewer.getDisplayName())
                    .append(Component.literal(" §7adlı kişiye gösterdin.")));
            viewer.sendSystemMessage(holder.getDisplayName().copy()
                    .append(Component.literal(" §7sana kimliğini gösterdi.")));
        }
        return InteractionResult.sidedSuccess(user.level().isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        UUID owner = owner(stack);
        IdentityData.Identity id = owner == null ? IdentityData.Identity.NONE : Net.own(owner);
        tip.add(Component.literal("§7Sahibi: ").append(id.registered() ? NameStyle.of(id) : Component.literal("§8Bilinmiyor")));
        tip.add(Component.literal("§8Sağ tık: Kendi dosyanı açar. Bir oyuncuya sağ tık: Kartı ona gösterir."));
    }
}
