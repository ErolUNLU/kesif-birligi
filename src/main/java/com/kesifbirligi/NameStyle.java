package com.kesifbirligi;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** İsim ve soyismin soyadına göre renklendirilmesi. */
public class NameStyle {
    public static ChatFormatting color(String surname) {
        return switch (surname) {
            case "Fritz" -> ChatFormatting.YELLOW;
            case "Ackerman" -> ChatFormatting.DARK_GRAY;
            case "Reiss", "Tybur", "Azumabito" -> ChatFormatting.RED;
            default -> ChatFormatting.AQUA;
        };
    }

    public static Component of(IdentityData.Identity i) {
        return Component.literal((i.first() + " " + i.surname()).trim()).withStyle(color(i.surname()), ChatFormatting.BOLD);
    }
}
