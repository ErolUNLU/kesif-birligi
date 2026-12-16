package com.kesifbirligi;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * Komutlarda oyuncu seçimi: sadece kimlikteki RP ismi (Minecraft kullanıcı adı yok).
 * Ayrıca @s (kendin) ve @p (en yakın oyuncu) yazılabilir.
 */
public class PlayerArg {
    /** Oyuncu yazılan argümanların adları, komuttaki sırasıyla. */
    private static final Set<String> SLOTS = Set.of("oyuncu", "isim", "hedef", "kaynak");

    /** Kayıtlı oyuncuların RP isimleri (boşluk ya da Türkçe harf varsa tırnaklı). */
    public static CompletableFuture<Suggestions> suggest(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder b) {
        IdentityData data = IdentityData.get(ctx.getSource().getServer());
        List<String> names = new ArrayList<>();
        for (ServerPlayer p : ctx.getSource().getServer().getPlayerList().getPlayers()) {
            IdentityData.Identity i = data.of(p.getUUID());
            if (!i.registered()) continue;
            String n = i.first();
            names.add(n.matches("[A-Za-z0-9_.+-]+") ? n : "\"" + n + "\"");
        }
        return SharedSuggestionProvider.suggest(names, b);
    }

    /** Oyuncu argümanı: RP ismi, @s ya da @p. body her dala aynı alt komutları ekler. */
    public static void player(ArgumentBuilder<CommandSourceStack, ?> parent, String name,
                              Function<ArgumentBuilder<CommandSourceStack, ?>, ArgumentBuilder<CommandSourceStack, ?>> body) {
        parent.then(body.apply(Commands.argument(name, StringArgumentType.string()).suggests(PlayerArg::suggest)));
        parent.then(body.apply(Commands.literal("@s")));
        parent.then(body.apply(Commands.literal("@p")));
    }

    /** Alt komut ekler (eskiden birden çok yazım içindi, artık tek yazım). */
    public static void literal(ArgumentBuilder<CommandSourceStack, ?> parent,
                               UnaryOperator<LiteralArgumentBuilder<CommandSourceStack>> body, String name) {
        parent.then(body.apply(Commands.literal(name)));
    }

    public static ServerPlayer resolve(CommandContext<CommandSourceStack> ctx, String arg) throws CommandSyntaxException {
        String name;
        try {
            name = StringArgumentType.getString(ctx, arg);
        } catch (IllegalArgumentException e) {
            return selector(ctx, arg);
        }
        IdentityData data = IdentityData.get(ctx.getSource().getServer());
        for (ServerPlayer p : ctx.getSource().getServer().getPlayerList().getPlayers()) {
            IdentityData.Identity i = data.of(p.getUUID());
            if (!i.registered()) continue;
            String full = i.surname().isEmpty() ? i.first() : i.first() + " " + i.surname();
            if (i.first().equalsIgnoreCase(name) || full.equalsIgnoreCase(name)) return p;
        }
        throw new SimpleCommandExceptionType(Component.literal("Bu RP isimde bir oyuncu yok: " + name)).create();
    }

    /** @s / @p: komuttaki kaçıncı oyuncu yeri olduğuna bakarak çözülür (örn. enjekte <hedef> <kaynak>). */
    private static ServerPlayer selector(CommandContext<CommandSourceStack> ctx, String arg) throws CommandSyntaxException {
        int slot = arg.equals("kaynak") ? 1 : 0;
        int seen = 0;
        for (ParsedCommandNode<CommandSourceStack> pn : ctx.getNodes()) {
            CommandNode<CommandSourceStack> n = pn.getNode();
            String which = null;
            if (n instanceof LiteralCommandNode<CommandSourceStack> l && (l.getLiteral().equals("@s") || l.getLiteral().equals("@p"))) {
                which = l.getLiteral();
            } else if (!(n instanceof ArgumentCommandNode<CommandSourceStack, ?> a && SLOTS.contains(a.getName()))) {
                continue;
            }
            if (seen++ != slot) continue;
            if (which == null) break;
            if (which.equals("@s")) return ctx.getSource().getPlayerOrException();
            Vec3 at = ctx.getSource().getPosition();
            ServerPlayer best = null;
            double bestDist = Double.MAX_VALUE;
            for (ServerPlayer p : ctx.getSource().getLevel().players()) {
                if (p.isSpectator()) continue;
                double d = p.distanceToSqr(at);
                if (d < bestDist) {
                    bestDist = d;
                    best = p;
                }
            }
            if (best != null) return best;
            break;
        }
        throw new SimpleCommandExceptionType(Component.literal("Oyuncu bulunamadı.")).create();
    }
}
