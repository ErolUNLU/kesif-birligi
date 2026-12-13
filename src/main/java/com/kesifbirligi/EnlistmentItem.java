package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class EnlistmentItem extends Item {
    private record Pending(Item item, long time) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private final Job job;

    public EnlistmentItem(Properties properties, Job job) {
        super(properties);
        this.job = job;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) {
            return InteractionResultHolder.success(stack);
        }
        JobData data = JobData.get(player.server);
        if (data.getJob(player.getUUID()).regiment == job.regiment) {
            player.sendSystemMessage(Component.literal("§c✖ Zaten bu birliktesin: " + job.regiment.label));
            return InteractionResultHolder.fail(stack);
        }

        // Yanlışlıkla katılmamak için 10 saniye içinde ikinci sağ tık gerekir
        long now = System.currentTimeMillis();
        Pending pending = PENDING.get(player.getUUID());
        if (pending == null || pending.item() != this || now - pending.time() > 10_000L) {
            PENDING.put(player.getUUID(), new Pending(this, now));
            player.sendSystemMessage(Component.literal("§e✦ " + job.regiment.label + "§e birliğine katılmak için 10 saniye içinde tekrar sağ tıkla."));
            player.getCooldowns().addCooldown(this, 10);
            return InteractionResultHolder.success(stack);
        }

        PENDING.remove(player.getUUID());
        data.setJob(player, job);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        player.server.getPlayerList().broadcastSystemMessage(Component.literal("§6⚔ ").append(player.getDisplayName())
                .append(Component.literal(" §7artık bir §r" + job.label + "§7!")), false);
        level.playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1.0F);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable(getDescriptionId() + ".desc"));
    }
}
