package com.kesifbirligi;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Yazılarda tuş adları: oyuncunun kendi tuş atamasını gösterir (Kontroller menüsünde değiştirilirse yazı da değişir). */
public final class Keys {
    public static final String WHEEL = "Emir Çarkı", RELOAD = "Bıçak Tak / Çıkar",
            LEFT_HOOK = "Manevra: Sol Kanca", RIGHT_HOOK = "Manevra: Sağ Kanca",
            JUMP = "key.jump", SNEAK = "key.sneak", FORWARD = "key.forward", BACK = "key.back", LEFT = "key.left", RIGHT = "key.right";

    private Keys() {
    }

    /** Sarı renkli, köşeli parantezli tuş adı, örn. [R]. */
    public static MutableComponent key(String mapping) {
        return Component.literal("[").append(Component.keybind(mapping)).append("]").withStyle(ChatFormatting.YELLOW);
    }

    /** "§7metin [tuş] §7metin" şeklinde bir satır. */
    public static MutableComponent line(String before, String mapping, String after) {
        return Component.literal(before).append(key(mapping)).append(Component.literal(after));
    }
}
