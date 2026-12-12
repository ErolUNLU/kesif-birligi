package com.kesifbirligi;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;

@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class JobCommands {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("jobs")
                .then(Commands.literal("info").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    Job job = JobData.get(p.server).getJob(p.getUUID());
                    ctx.getSource().sendSuccess(() -> Component.literal("§7Mesleğin: §r" + job.label), false);
                    return 1;
                }))
                .then(Commands.literal("hire").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("oyuncu", StringArgumentType.string())
                                .suggests(PlayerArg::suggest)
                                .then(Commands.argument("job", StringArgumentType.word())
                                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                                Arrays.stream(Job.values()).map(Job::id), b))
                                        .executes(ctx -> {
                                            Job job = Job.byId(StringArgumentType.getString(ctx, "job"));
                                            if (job == null) {
                                                ctx.getSource().sendFailure(Component.literal("Böyle bir meslek yok."));
                                                return 0;
                                            }
                                            return set(ctx, job);
                                        }))))
                .then(Commands.literal("fire").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("oyuncu", StringArgumentType.string())
                                .suggests(PlayerArg::suggest)
                                .executes(ctx -> set(ctx, Job.CITIZEN)))));
    }

    private static int set(CommandContext<CommandSourceStack> ctx, Job job) throws CommandSyntaxException {
        ServerPlayer target = PlayerArg.resolve(ctx, "oyuncu");
        JobData.get(target.server).setJob(target, job);
        target.sendSystemMessage(Component.literal("§a✔ Yeni mesleğin: §r" + job.label));
        ctx.getSource().sendSuccess(() -> target.getDisplayName().copy().append(Component.literal(" -> " + job.label)), true);
        return 1;
    }
}
