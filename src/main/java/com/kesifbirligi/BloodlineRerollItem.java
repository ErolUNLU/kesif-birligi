package com.kesifbirligi;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Kullanılınca slot makinesi gibi dönen ve rastgele yeni bir kan veren eşya. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class BloodlineRerollItem extends Item {
    // Kraliyet %20, Ackerman %20, Eldian %60

    private static class RollState {
        final Bloodline result;
        final Bloodline[] display;
        final int[] steps;
        int tick = 0;
        int stepIndex = 0;

        RollState(Bloodline result, RandomSource random) {
            List<Integer> schedule = new ArrayList<>();
            int t = 0;
            for (int i = 0; i < 10; i++) schedule.add(t += 2);
            for (int i = 0; i < 6; i++) schedule.add(t += 4);
            for (int i = 0; i < 3; i++) schedule.add(t += 7);
            schedule.add(t += 12);
            steps = schedule.stream().mapToInt(Integer::intValue).toArray();
            display = new Bloodline[steps.length];
            for (int i = 0; i < display.length - 1; i++) {
                display[i] = Bloodline.values()[random.nextInt(Bloodline.values().length)];
            }
            display[display.length - 1] = result;
            this.result = result;
        }
    }

    private static final Map<UUID, RollState> ROLLS = new ConcurrentHashMap<>();

    public BloodlineRerollItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer p)) return InteractionResultHolder.success(stack);
        if (ROLLS.containsKey(p.getUUID())) {
            p.sendSystemMessage(Component.literal("§c✖ Kanın zaten yenileniyor, biraz bekle."));
            return InteractionResultHolder.fail(stack);
        }
        int roll = p.getRandom().nextInt(100);
        int royalPct = KbConfig.i(KbConfig.REROLL_ROYAL), ackermanPct = KbConfig.i(KbConfig.REROLL_ACKERMAN);
        Bloodline result = roll < royalPct ? Bloodline.ROYAL
                : roll < royalPct + ackermanPct ? Bloodline.ACKERMAN : Bloodline.ELDIAN;
        RollState state = new RollState(result, p.getRandom());
        ROLLS.put(p.getUUID(), state);
        if (!p.getAbilities().instabuild) stack.shrink(1);
        p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 5, 0));
        showTick(p, state);
        return InteractionResultHolder.success(stack);
    }

    private static void showTick(ServerPlayer p, RollState state) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 5, 2));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("§7Kan yenileniyor...")));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("§l" + state.display[state.stepIndex].label)));
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                SoundSource.PLAYERS, 0.6F, 0.8F + p.getRandom().nextFloat() * 0.4F);
    }

    private static void showFinal(ServerPlayer p, RollState state) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 10));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("§aKanın değişti!")));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("§l" + state.result.label)));
        IdentityData.Identity old = IdentityData.get(p.server).of(p.getUUID());
        if (old.blood() == state.result) {
            p.sendSystemMessage(Component.literal("§7✦ Kanın değişmedi. Soyun hâlâ " + state.result.label + "§7."));
        } else {
            IdentityEvents.changeBlood(p, state.result);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Iterator<Map.Entry<UUID, RollState>> it = ROLLS.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(entry.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            RollState state = entry.getValue();
            if (++state.tick >= state.steps[state.stepIndex]) {
                state.stepIndex++;
                if (state.stepIndex >= state.steps.length) {
                    showFinal(p, state);
                    it.remove();
                } else {
                    showTick(p, state);
                }
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal("§7Sağ tık: Kanın rastgele yeniden belirlenir."));
        int royalPct = KbConfig.i(KbConfig.REROLL_ROYAL), ackermanPct = Math.min(100 - Math.min(100, royalPct), KbConfig.i(KbConfig.REROLL_ACKERMAN));
        tip.add(Component.literal("§8Kraliyet %" + Math.min(100, royalPct) + " · Ackerman %" + ackermanPct + " · Eldian %" + Math.max(0, 100 - Math.min(100, royalPct) - ackermanPct)));
    }
}
