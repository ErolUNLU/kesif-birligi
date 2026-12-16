package com.kesifbirligi;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Komutlarda oyuncuyu hesap adı yerine RP ismiyle seçme. */
public class PlayerArg {
    public static CompletableFuture<Suggestions> suggest(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder b) {
        IdentityData data = IdentityData.get(ctx.getSource().getServer());
        List<String> names = new ArrayList<>();
        for (ServerPlayer p : ctx.getSource().getServer().getPlayerList().getPlayers()) {
            IdentityData.Identity i = data.of(p.getUUID());
            String n = i.registered() ? i.first() : p.getGameProfile().getName();
            names.add(n.matches("[A-Za-z0-9_.+-]+") ? n : "\"" + n + "\"");
        }
        return SharedSuggestionProvider.suggest(names, b);
    }

    /** Seçici (@s, @p ...) için ikinci dalın adı. */
    public static final String SELECTOR = "_secici";

    /**
     * Oyuncu argümanı iki dal olarak eklenir: RP ismi ya da Minecraft ismi (yazı) ve @s/@p gibi seçiciler.
     * body her dala aynı alt komutları ekler.
     */
    public static void player(com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?> parent, String name,
                              java.util.function.Function<com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, ?>,
                                      com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?>> body) {
        parent.then(body.apply(net.minecraft.commands.Commands.argument(name, StringArgumentType.string()).suggests(PlayerArg::suggest)));
        parent.then(body.apply(net.minecraft.commands.Commands.argument(name + SELECTOR, net.minecraft.commands.arguments.EntityArgument.player())));
    }

    /** Aynı alt komutları birden çok yazımla ekler (örn. "çıkar" ve "cikar"). */
    public static void literal(com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?> parent,
                               java.util.function.UnaryOperator<com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack>> body,
                               String... names) {
        for (String n : names) parent.then(body.apply(net.minecraft.commands.Commands.literal(n)));
    }

    /** Bu argüman yazıldı mı (yazı ya da seçici olarak). */
    public static boolean present(CommandContext<CommandSourceStack> ctx, String arg) {
        try {
            ctx.getArgument(arg, Object.class);
            return true;
        } catch (IllegalArgumentException e) {
            try {
                ctx.getArgument(arg + SELECTOR, Object.class);
                return true;
            } catch (IllegalArgumentException e2) {
                return false;
            }
        }
    }

    public static ServerPlayer resolve(CommandContext<CommandSourceStack> ctx, String arg) throws CommandSyntaxException {
        String name;
        try {
            name = StringArgumentType.getString(ctx, arg);
        } catch (IllegalArgumentException e) {
            return net.minecraft.commands.arguments.EntityArgument.getPlayer(ctx, arg + SELECTOR);
        }
        IdentityData data = IdentityData.get(ctx.getSource().getServer());
        for (ServerPlayer p : ctx.getSource().getServer().getPlayerList().getPlayers()) {
            IdentityData.Identity i = data.of(p.getUUID());
            if ((i.registered() && i.first().equalsIgnoreCase(name)) || p.getGameProfile().getName().equalsIgnoreCase(name)) {
                return p;
            }
        }
        throw new SimpleCommandExceptionType(Component.literal("Oyuncu bulunamadı: " + name)).create();
    }
}
