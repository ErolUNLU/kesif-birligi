package com.kesifbirligi;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Modun bütün komutları tek çatı altında: /keşifbirliği ... ya da kısaca /kb ... */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class KbCommands {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(build("keşifbirliği"));
        event.getDispatcher().register(build("kb"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> build(String name) {
        return Commands.literal(name)
                .executes(KbCommands::help)
                .then(IdentityEvents.kimlik())
                .then(JobCommands.meslek())
                .then(IdentityEvents.kan())
                .then(SettingsCommand.root())
                .then(Titans.titan());
    }

    private static int help(CommandContext<CommandSourceStack> ctx) {
        boolean op = ctx.getSource().hasPermission(2);
        StringBuilder sb = new StringBuilder("§2§l⚔ Keşif Birliği §8» §7Komutlar §8(kısaca §f/kb§8)");
        sb.append("\n§e/kb kimlik §8- §7Kimlik dosyanı açar.");
        sb.append("\n§e/kb meslek bilgi §8- §7Mesleğini gösterir.");
        if (op) {
            sb.append("\n§6/kb kimlik kart <isim> §8- §7Yeni kimlik kartı verir.");
            sb.append("\n§6/kb meslek ver <isim> <meslek> §8- §7Meslek verir.");
            sb.append("\n§6/kb meslek al <isim> §8- §7Mesleği alır.");
            sb.append("\n§6/kb kan <isim> düzenle <kan> §8- §7Kanı değiştirir.");
            sb.append("\n§6/kb kan <isim> cd §8- §7Bekleme sürelerini sıfırlar.");
            sb.append("\n§6/kb kanayar <isim> §8- §7Kan ayarlarını gösterir ve değiştirir.");
            sb.append("\n§6/kb titan ekle | çıkar | kontrol | insan §8- §7Titan güçleri.");
        }
        String text = sb.toString();
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
