package com.kesifbirligi;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class IdentityEvents {
    private static IdentityData.Identity of(Player p) {
        // Oyuncu daha oluşturulurken profil boş olabilir
        if (p.getGameProfile() == null || p.level() == null) return IdentityData.Identity.NONE;
        if (p.level().isClientSide()) return Net.own(p.getUUID());
        return p.getServer() == null ? IdentityData.Identity.NONE : IdentityData.get(p.getServer()).of(p.getUUID());
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            Net.syncAll(p.server);
            prompt(p);
        }
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof Player p) p.refreshDimensions();
    }

    @SubscribeEvent
    public static void size(EntityEvent.Size event) {
        if (event.getEntity() instanceof Player p) {
            float s = AoTSurnames.cmToScale(of(p).height());
            var size = event.getNewSize().scale(s);
            if (of(p).height() > TallPlayers.LIMIT_CM && event.getPose() == Pose.STANDING) {
                size = EntityDimensions.scalable(size.width, 2.05F);
            }
            event.setNewSize(size);
            event.setNewEyeHeight(event.getNewEyeHeight() * s);
        }
    }

    @SubscribeEvent
    public static void name(PlayerEvent.NameFormat event) {
        IdentityData.Identity i = of(event.getEntity());
        if (i.registered()) event.setDisplayname(NameStyle.of(i));
    }

    @SubscribeEvent
    public static void tabName(PlayerEvent.TabListNameFormat event) {
        IdentityData.Identity i = of(event.getEntity());
        if (i.registered()) event.setDisplayName(NameStyle.of(i));
    }

    /** Sohbette hesap adı yerine renkli RP ismi gösterilir. */
    @SubscribeEvent
    public static void chat(ServerChatEvent event) {
        ServerPlayer p = event.getPlayer();
        IdentityData.Identity i = IdentityData.get(p.server).of(p.getUUID());
        if (!i.registered()) return;
        event.setCanceled(true);
        p.server.getPlayerList().broadcastSystemMessage(
                Component.translatable("chat.type.text", NameStyle.of(i), event.getMessage()), false);
    }

    /** /kb kan ver|sıfırla|ayar <oyuncu> ... */
    public static LiteralArgumentBuilder<CommandSourceStack> kan() {
        var root = Commands.literal("kan").requires(s -> s.hasPermission(2)).executes(ctx -> KbCommands.help(ctx, "kan"));
        var ver = Commands.literal("ver");
        PlayerArg.player(ver, "oyuncu", target -> {
            for (Bloodline blood : Bloodline.values()) {
                String word = blood == Bloodline.ROYAL ? "Kraliyet" : blood == Bloodline.ACKERMAN ? "Ackerman" : "Eldian";
                target.then(Commands.literal(word).executes(ctx -> setBlood(ctx, blood)));
                target.then(Commands.literal(word.toLowerCase(java.util.Locale.ROOT)).executes(ctx -> setBlood(ctx, blood)));
            }
            return target;
        });
        root.then(ver);
        PlayerArg.literal(root, lit -> {
            PlayerArg.player(lit, "oyuncu", target -> target.executes(IdentityEvents::resetCooldowns));
            return lit;
        }, "sıfırla", "sifirla");
        var ayar = Commands.literal("ayar");
        PlayerArg.player(ayar, "oyuncu", SettingsCommand::fill);
        root.then(ayar);
        return root;
    }

    /** /kb kimlik [kart <oyuncu>] */
    public static LiteralArgumentBuilder<CommandSourceStack> kimlik() {
        var kart = Commands.literal("kart").requires(s -> s.hasPermission(2));
        PlayerArg.player(kart, "oyuncu", target -> target.executes(IdentityEvents::giveCard));
        return Commands.literal("kimlik")
                .then(kart)
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    IdentityData.Identity i = IdentityData.get(p.server).of(p.getUUID());
                    if (i.registered() && !i.surname().isEmpty()) open(p, true);
                    else prompt(p);
                    return 1;
                });
    }

    private static int giveCard(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = PlayerArg.resolve(ctx, "oyuncu");
        IdentityCardItem.give(p);
        ctx.getSource().sendSuccess(() -> Component.literal("§a✔ Kimlik kartı verildi: ").append(p.getDisplayName()), true);
        return 1;
    }

    private static int resetCooldowns(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = PlayerArg.resolve(ctx, "oyuncu");
        Orders.resetCooldowns(p);
        p.sendSystemMessage(Component.literal("§a✔ Yetenek bekleme sürelerin sıfırlandı."));
        ctx.getSource().sendSuccess(() -> p.getDisplayName().copy()
                .append(Component.literal(" §7için tüm bekleme süreleri sıfırlandı.")), true);
        return 1;
    }

    private static int setBlood(CommandContext<CommandSourceStack> ctx, Bloodline blood) throws CommandSyntaxException {
        ServerPlayer p = PlayerArg.resolve(ctx, "oyuncu");
        changeBlood(p, blood);
        ctx.getSource().sendSuccess(() -> p.getDisplayName().copy().append(Component.literal("§7 kanı artık: " + blood.label)), true);
        return 1;
    }

    public static void changeBlood(ServerPlayer p, Bloodline blood) {
        IdentityData data = IdentityData.get(p.server);
        IdentityData.Identity old = data.of(p.getUUID());
        // Kraliyet/Ackerman olan kayıtlı oyuncu ismini korur, soyadını zorunlu seçer
        boolean forced = old.registered() && blood != Bloodline.ELDIAN;
        boolean keep = forced || old.registered()
                && AoTSurnames.canSelect(old.surname(), p.getGameProfile().getName(), blood);
        data.put(p.getUUID(), new IdentityData.Identity(keep ? old.first() : "", forced ? "" : old.surname(), old.height(), blood));
        Net.syncAll(p.server);
        p.sendSystemMessage(Component.literal("§6✦ §l§aKanın başarıyla değişti!§r §7Yeni soyun: §l" + blood.label + " §6✦"));
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (forced || !keep) {
            p.sendSystemMessage(Component.literal("§eYeni kanına uygun soyadını seç."));
            prompt(p);
        }
    }

    /** Eksik olan kimlik adımının ekranını açar. */
    private static void prompt(ServerPlayer p) {
        IdentityData.Identity i = IdentityData.get(p.server).of(p.getUUID());
        if (!i.registered()) open(p, false);
        else if (i.surname().isEmpty()) Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.OpenSurname());
    }

    public static void open(ServerPlayer p, boolean readOnly) {
        Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Net.Open(readOnly));
    }
}
