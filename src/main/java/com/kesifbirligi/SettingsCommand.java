package com.kesifbirligi;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** /kb kan ayar <oyuncu> ... : Kraliyet nerfleri ve Ackerman buff seviyeleri. */
public class SettingsCommand {
    private static final String[] NAMES = {"Zayıflık", "Madenci Yorgunluğu", "Yavaşlık", "Hız", "Güç", "Dayanıklılık", "Kalp Artışı"};

    /** /kb kan ayar <oyuncu> [kraliyet|ackerman] [ayar] [değer] alt komutlarını oyuncu argümanına ekler. */
    public static com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?> fill(
            com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?> target) {
        var royal = Commands.literal("kraliyet").executes(ctx -> show(ctx, 0, 2));
        royal.then(Commands.literal("hepsi").executes(ctx -> show(ctx, 0, 2))
                .then(Commands.argument("deger", IntegerArgumentType.integer(0, 60)).executes(ctx ->
                        set(ctx, 0, 2, IntegerArgumentType.getInteger(ctx, "deger")))));
        royal.then(leaf("zayiflik", 0)).then(leaf("zayıflık", 0)).then(leaf("madenci", 1))
                .then(leaf("yavaslik", 2)).then(leaf("yavaşlık", 2));

        var ackerman = Commands.literal("ackerman").executes(ctx -> show(ctx, 3, 6));
        ackerman.then(Commands.literal("hepsi").executes(ctx -> show(ctx, 3, 6))
                .then(Commands.argument("deger", IntegerArgumentType.integer(0, 10)).executes(ctx ->
                        set(ctx, 3, 6, IntegerArgumentType.getInteger(ctx, "deger")))));
        ackerman.then(leaf("hiz", 3)).then(leaf("hız", 3)).then(leaf("guc", 4)).then(leaf("güç", 4))
                .then(leaf("dayaniklilik", 5)).then(leaf("dayanıklılık", 5)).then(leaf("kalp", 6));

        return target.executes(ctx -> show(ctx, 0, 6)).then(royal).then(ackerman);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> leaf(String name, int index) {
        int max = index <= 2 ? 60 : 10;
        return Commands.literal(name).executes(ctx -> show(ctx, index, index))
                .then(Commands.argument("deger", IntegerArgumentType.integer(0, max)).executes(ctx ->
                        set(ctx, index, index, IntegerArgumentType.getInteger(ctx, "deger"))));
    }

    private static String format(int index, int value) {
        if (index <= 2) return value == 0 ? "kapalı" : value + " sn";
        return value == 0 ? "kapalı" : "seviye " + value;
    }

    private static int show(CommandContext<CommandSourceStack> ctx, int from, int to) throws CommandSyntaxException {
        ServerPlayer p = PlayerArg.resolve(ctx, "oyuncu");
        Settings s = Settings.get(p.server);
        StringBuilder text = new StringBuilder("§6Güncel değerler:");
        for (int i = from; i <= to; i++) {
            text.append("\n§e").append(NAMES[i]).append("§7: §f").append(format(i, s.get(p.getUUID(), i)))
                    .append(" §8(orijinal: ").append(format(i, Settings.DEFAULTS[i])).append(")");
        }
        ctx.getSource().sendSuccess(() -> p.getDisplayName().copy().append(Component.literal("\n" + text)), false);
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> ctx, int from, int to, int value) throws CommandSyntaxException {
        ServerPlayer p = PlayerArg.resolve(ctx, "oyuncu");
        Settings s = Settings.get(p.server);
        StringBuilder text = new StringBuilder("§a✔ Güncellendi:");
        for (int i = from; i <= to; i++) {
            text.append("\n§e").append(NAMES[i]).append("§7: §f").append(format(i, s.get(p.getUUID(), i)))
                    .append(" §7→ §a").append(format(i, value)).append(" §8(orijinal: ").append(format(i, Settings.DEFAULTS[i])).append(")");
            s.set(p.getUUID(), i, value);
        }
        ctx.getSource().sendSuccess(() -> p.getDisplayName().copy().append(Component.literal("\n" + text)), true);
        return 1;
    }
}
