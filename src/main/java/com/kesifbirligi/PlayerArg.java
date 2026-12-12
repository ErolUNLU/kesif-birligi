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

    public static ServerPlayer resolve(CommandContext<CommandSourceStack> ctx, String arg) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, arg);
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
