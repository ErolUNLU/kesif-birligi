package com.kesifbirligi;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Modun bütün komutları tek çatı altında: /kb (ya da /keşifbirliği, /kesifbirligi).
 * Kalıp: /kb <konu> <işlem> <oyuncu> [değer]. Tek başına yazılan konu kendi yardımını gösterir.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public class KbCommands {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(build("kb"));
        event.getDispatcher().register(build("keşifbirliği"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> build(String name) {
        return Commands.literal(name)
                .executes(ctx -> help(ctx, ""))
                .then(IdentityEvents.kimlik())
                .then(JobCommands.meslek())
                .then(IdentityEvents.kan())
                .then(Titans.titan())
                .then(Commands.literal("ense").executes(KbCommands::napes));
    }

    /** /kb ense: en çok titan ensesi kesenler. */
    private static int napes(CommandContext<CommandSourceStack> ctx) {
        var server = ctx.getSource().getServer();
        var list = new java.util.ArrayList<>(NapeStats.get(server).map.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());
        StringBuilder sb = new StringBuilder("§c§l⚔ Ense Sıralaması");
        if (list.isEmpty()) sb.append("\n§8Henüz kimse titan ensesi kesmedi.");
        for (int i = 0; i < list.size() && i < 10; i++) {
            var e = list.get(i);
            String medal = i == 0 ? "§6" : i == 1 ? "§7" : i == 2 ? "§c" : "§8";
            sb.append("\n").append(medal).append(i + 1).append(". §f").append(Titans.rpName(server, e.getKey()))
                    .append(" §8- §e").append(e.getValue()).append(" ense");
        }
        if (ctx.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer p) {
            sb.append("\n§7Senin: §f").append(NapeStats.get(server).of(p.getUUID())).append(" ense");
        }
        String text = sb.toString();
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    /** Tıklanabilir yardım: komuta tıklayınca sohbete yazılır. */
    public static int help(CommandContext<CommandSourceStack> ctx, String topic) {
        boolean op = ctx.getSource().hasPermission(2);
        MutableComponent text = Component.literal("§2§l⚔ Keşif Birliği §8» §7" + switch (topic) {
            case "kan" -> "Kan komutları";
            case "meslek" -> "Meslek komutları";
            case "titan" -> "Titan komutları";
            default -> "Komutlar §8(üstüne gel: açıklama, tıkla: sohbete yaz)";
        });
        switch (topic) {
            case "kan" -> {
                line(text, "/kb kan ver <oyuncu> <Kraliyet|Ackerman|Eldian>", "Oyuncunun kanını değiştirir.");
                line(text, "/kb kan sıfırla <oyuncu>", "Yetenek bekleme sürelerini sıfırlar.");
                line(text, "/kb kan ayar <oyuncu>", "Kraliyet ve Ackerman ayarlarını gösterir.");
                line(text, "/kb kan ayar <oyuncu> ackerman hız <0-10>", "Tek bir ayarı değiştirir. hepsi ile hepsini.");
                line(text, "/kb kan ayar <oyuncu> kraliyet zayıflık <0-60>", "Kraliyet çığlığının etkisini (saniye) değiştirir.");
            }
            case "meslek" -> {
                line(text, "/kb meslek bilgi", "Mesleğini gösterir.");
                if (op) {
                    line(text, "/kb meslek ver <oyuncu> <meslek>", "Meslek verir.");
                    line(text, "/kb meslek al <oyuncu>", "Mesleği alır (vatandaş yapar).");
                }
            }
            case "titan" -> {
                line(text, "/kb titan ver <oyuncu> <güç>", "Titan gücü verir.");
                line(text, "/kb titan ver köylü <güç>", "Baktığın köylüye titan gücü verir.");
                line(text, "/kb titan al <oyuncu|güç>", "Oyuncunun gücünü ya da bir gücü kaldırır.");
                line(text, "/kb titan değiştir <oyuncu> <güç>", "Oyuncunun gücünü alıp yerine yenisini verir (herkeste tek güç).");
                line(text, "/kb titan al köylü", "Baktığın köylünün gücünü kaldırır.");
                line(text, "/kb titan kontrol", "Güçlerin kimde olduğunu ve enjekte edilmişleri gösterir.");
                line(text, "/kb titan geridönüştür <oyuncu>", "Titan bedenindeki oyuncuyu insana döndürür.");
                line(text, "/kb titan çağır <tür>", "İstediğin türde saf titan çağırır.");
                line(text, "/kb titan enjekte <hedef> [kaynak]", "Kaynağın omurilik sıvısını hedefe enjekte eder. köylü: baktığın köylü.");
                line(text, "/kb titan temizle <hedef>", "Omurilik sıvısını siler. köylü: baktığın köylü.");
                line(text, "/kb titan dayanıklılık ver <oyuncu>", "Titan kullanıcısının dayanıklılığını fuller.");
                line(text, "/kb titan dayanıklılık al <oyuncu>", "Titan kullanıcısının dayanıklılığını sıfırlar, dönüşemez.");
                line(text, "/kb titan varyant [seçim]", "Kendi titanının görünümünü gösterir ya da değiştirir (sonraki dönüşümde geçerli).");
            }
            default -> {
                line(text, "/kb kimlik", "Kimlik dosyanı açar.");
                line(text, "/kb meslek", "Meslek komutları.");
                line(text, "/kb ense", "En çok titan ensesi kesenlerin sıralaması.");
                if (op) {
                    line(text, "/kb kimlik kart <oyuncu>", "Yeni kimlik kartı verir.");
                    line(text, "/kb kan", "Kan komutları.");
                    line(text, "/kb titan", "Titan komutları.");
                }
            }
        }
        ctx.getSource().sendSuccess(() -> text, false);
        return 1;
    }

    private static void line(MutableComponent text, String command, String about) {
        // Tıklayınca sadece <...> öncesi yazılır, gerisini oyuncu doldurur
        int arg = command.indexOf('<');
        int opt = command.indexOf('[');
        int cut = arg < 0 ? opt : opt < 0 ? arg : Math.min(arg, opt);
        String suggest = cut < 0 ? command : command.substring(0, cut);
        Style style = Style.EMPTY
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, suggest))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("§7" + about + "\n§8Tıkla: sohbete yaz")));
        text.append(Component.literal("\n§e" + command).withStyle(style))
                .append(Component.literal(" §8- §7" + about));
    }
}
