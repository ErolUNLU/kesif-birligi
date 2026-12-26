package com.kesifbirligi;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Titan formunda sohbet: isim yerine titanın adı (kalın, titanın renginde). Savaş Çekici ve uyanmış Kurucu'nun bedenleri
 * konuşabilir; diğerleri yazılan kelimelerin uzunluğuna yakın anlamsız sesler çıkarır.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID)
public final class TitanSohbet {
    private static final String[] SALDIRI = {"ar", "gh", "ha", "ga", "ra", "ag", "rr", "h", "a"};
    private static final String[] ZIRHLI = {"hr", "rr", "oh", "gro", "hm", "uu", "ho", "o", "r"};
    private static final String[] CENE = {"kr", "ak", "gr", "kh", "ra", "rak", "ha", "k", "g"};
    private static final String[] SAVAS = {"hh", "ra", "uh", "gha", "rh", "a", "h"};
    private static final String[] KURUCU = {"oo", "uh", "aa", "hm", "oh", "o", "h"};
    private static final String[] SAF = {"a", "e", "he", "hi", "uu", "ah", "eh", "ha"};

    /** Titan yazı tipi (assets/kesif_birligi/font/titan.json). */
    private static final net.minecraft.resources.ResourceLocation FONT = new net.minecraft.resources.ResourceLocation(KesifBirligi.MODID, "titan");

    private TitanSohbet() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void chat(ServerChatEvent event) {
        ServerPlayer p = event.getPlayer();
        if (p == null) return;
        String name;
        ChatFormatting color;
        String[] sounds;
        boolean speaks;
        // Ense (çıkış) halinde belden yukarısı dışarıda: kendi adıyla, normal yazıyla konuşur
        if (p.getVehicle() instanceof ShifterTitan st && st.isShifter(p) && st.isDismounting()) return;
        if (p.getVehicle() instanceof ShifterTitan st && st.isShifter(p)) {
            name = st.titanName();
            color = colorOf(st);
            sounds = soundsOf(st);
            speaks = speaks(st);
        } else if (Titans.inTitanForm(p) && p.getVehicle() instanceof PureTitan) {
            name = "Saf Titan";
            color = ChatFormatting.GRAY;
            sounds = SAF;
            speaks = false;
        } else {
            return;
        }
        event.setCanceled(true);
        String text = event.getRawText();
        // Titan yazı tipi (pürüzlü, kalın): konuşabilenler yazdığını söyler, diğerleri anlamsız ses çıkarır
        Component said = Component.literal(speaks ? text : babble(text, sounds, p.getRandom())).withStyle(style -> style.withFont(FONT));
        p.server.getPlayerList().broadcastSystemMessage(Component.translatable("chat.type.text",
                Component.literal(name).withStyle(color, ChatFormatting.BOLD), said), false);
    }

    /** Titanın rengi: Saldırı yeşil, Zırhlı sarı, Çene koyu kırmızı, Savaş açık mor, Kurucu bedenleri altın. */
    private static ChatFormatting colorOf(ShifterTitan st) {
        if (st instanceof KurucuTitan || st instanceof YmirTitan) return ChatFormatting.GOLD;
        if (st instanceof SavasCekiciTitan) return ChatFormatting.LIGHT_PURPLE;
        if (st instanceof JawTitan) return ChatFormatting.DARK_RED;
        if (st instanceof ZirhliTitan) return ChatFormatting.YELLOW;
        return ChatFormatting.GREEN;
    }

    private static String[] soundsOf(ShifterTitan st) {
        if (st instanceof KurucuTitan || st instanceof YmirTitan) return KURUCU;
        if (st instanceof SavasCekiciTitan) return SAVAS;
        if (st instanceof JawTitan) return CENE;
        if (st instanceof ZirhliTitan) return ZIRHLI;
        return SALDIRI;
    }

    /** Konuşabilenler: Savaş Çekici ve uyanmış Kurucu'nun bedenleri (Eren'in dev Kurucu'su, Ymir). */
    private static boolean speaks(ShifterTitan st) {
        if (st instanceof SavasCekiciTitan) return true;
        if (!(st instanceof KurucuDevTitan) && !(st instanceof YmirTitan)) return false;
        return st.getServer() != null && st.getShifter() != null && KurucuEmir.awakened(st.getServer(), st.getShifter());
    }

    /** Her kelime ona yakın uzunlukta bir sese döner; noktalama ve boşluklar kalır, büyük harfle yazılan büyük çıkar. */
    static String babble(String text, String[] sounds, RandomSource random) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (!Character.isLetterOrDigit(c)) {
                out.append(c);
                i++;
                continue;
            }
            int start = i;
            while (i < text.length() && Character.isLetterOrDigit(text.charAt(i))) i++;
            String word = text.substring(start, i);
            out.append(sound(word, sounds, random));
        }
        return out.toString();
    }

    private static String sound(String word, String[] sounds, RandomSource random) {
        int n = word.length();
        int target = Math.max(1, n + (n > 2 ? random.nextInt(3) - 1 : 0));
        StringBuilder s = new StringBuilder();
        while (s.length() < target) s.append(sounds[random.nextInt(sounds.length)]);
        String result = s.substring(0, target);
        if (n > 1 && isUpper(word)) return result.toUpperCase(java.util.Locale.ROOT);
        if (Character.isUpperCase(word.charAt(0))) return Character.toUpperCase(result.charAt(0)) + result.substring(1);
        return result;
    }

    private static boolean isUpper(@Nullable String w) {
        if (w == null) return false;
        boolean letter = false;
        for (char c : w.toCharArray()) {
            if (Character.isLetter(c)) {
                letter = true;
                if (!Character.isUpperCase(c)) return false;
            }
        }
        return letter;
    }
}
