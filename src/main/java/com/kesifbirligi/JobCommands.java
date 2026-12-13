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
        return Commands.literal("meslek")
                .then(Commands.literal("bilgi").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    Job job = JobData.get(p.server).getJob(p.getUUID());
                    ctx.getSource().sendSuccess(() -> Component.literal("§7⚔ Mesleğin: §r" + job.label), false);
                    return 1;
                }))
                .then(Commands.literal("ver").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("oyuncu", StringArgumentType.string())
                                .suggests(PlayerArg::suggest)
                                .then(Commands.argument("meslek", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                                Arrays.stream(Job.values()).map(Job::id), b))
                                        .executes(ctx -> {
                                            Job job = Job.byId(StringArgumentType.getString(ctx, "meslek"));
                                            if (job == null) {
                                                ctx.getSource().sendFailure(Component.literal("Böyle bir meslek yok. Seçenekler: " + String.join(", ", Arrays.stream(Job.values()).map(Job::id).toList())));
                                                return 0;
                                            }
                                            return set(ctx, job);
                                        }))))
                .then(Commands.literal("al").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("oyuncu", StringArgumentType.string())
                                .suggests(PlayerArg::suggest)
                                .executes(ctx -> set(ctx, Job.CITIZEN))));
    }

    private static int set(CommandContext<CommandSourceStack> ctx, Job job) throws CommandSyntaxException {
        ServerPlayer target = PlayerArg.resolve(ctx, "oyuncu");
        JobData.get(target.server).setJob(target, job);
        target.sendSystemMessage(Component.literal("§a✔ Yeni mesleğin: §r" + job.label));
        ctx.getSource().sendSuccess(() -> target.getDisplayName().copy().append(Component.literal("§7 artık: §r" + job.label)), true);
        return 1;
    }
}
