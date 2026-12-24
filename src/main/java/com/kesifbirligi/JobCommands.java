package com.kesifbirligi;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import java.util.Arrays;

/** /kb meslek ... */
public class JobCommands {
    public static LiteralArgumentBuilder<CommandSourceStack> meslek() {
        var ver = Commands.literal("ver").requires(s -> s.hasPermission(2));
        // Meslekler Türkçe kelimelerle (Türkçe harfler için her meslek ayrı kelime)
        PlayerArg.player(ver, "oyuncu", target -> {
            for (Job job : Job.values()) target.then(Commands.literal(job.word()).executes(ctx -> set(ctx, job)));
            return target;
        });
        var al = Commands.literal("al").requires(s -> s.hasPermission(2));
        PlayerArg.player(al, "oyuncu", target -> target.executes(ctx -> set(ctx, Job.CITIZEN)));
        return Commands.literal("meslek")
                .executes(ctx -> KbCommands.help(ctx, "meslek"))
                .then(Commands.literal("bilgi").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    Job job = JobData.get(p.server).getJob(p.getUUID());
                    ctx.getSource().sendSuccess(() -> Component.literal("§7⚔ Mesleğin: §r" + job.label), false);
                    return 1;
                }))
                .then(ver)
                .then(al);
    }

    private static int set(CommandContext<CommandSourceStack> ctx, Job job) throws CommandSyntaxException {
        ServerPlayer target = PlayerArg.resolve(ctx, "oyuncu");
        JobData.get(target.server).setJob(target, job);
        target.sendSystemMessage(Component.literal("§a✔ Yeni mesleğin: §r" + job.label));
        ctx.getSource().sendSuccess(() -> target.getDisplayName().copy().append(Component.literal("§7 artık: §r" + job.label)), true);
        return 1;
    }
}
