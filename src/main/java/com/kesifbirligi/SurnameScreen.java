package com.kesifbirligi;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

public class SurnameScreen extends Screen {
    public SurnameScreen() {
        super(Component.literal("Soyadı Kaydı"));
    }

    @Override
    protected void init() {
        List<String> choices = AoTSurnames.forcedChoices(Net.ownBlood(minecraft.player.getUUID()));
        int x = width / 2 - (choices.size() * 110 - 6) / 2;
        for (String s : choices) {
            addRenderableWidget(Button.builder(Component.literal(s), b -> {
                Net.CHANNEL.sendToServer(new Net.Choose(s));
                onClose();
            }).bounds(x, height / 2 + 10, 104, 20).build());
            x += 110;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int left = width / 2 - 180, top = height / 2 - 70;
        g.fill(left, top, left + 360, top + 130, 0xF5102013);
        g.renderOutline(left, top, 360, 130, 0xFFD4AC0D);
        g.renderOutline(left + 1, top + 1, 358, 128, 0xFF2ECC71);
        Bloodline blood = Net.ownBlood(minecraft.player.getUUID());
        g.drawCenteredString(font, "§6⚔ §f§lSOYADI KAYDI §r§6⚔", width / 2, top + 12, 0xFFFFFF);
        g.drawCenteredString(font, "§7Kanın: " + blood.label + "§7. Bir soyadı seçmek zorundasın.", width / 2, top + 30, 0xFFFFFF);
        g.drawCenteredString(font, "§7İsmin: §f" + Net.own(minecraft.player.getUUID()).first() + " §8(değişmez)", width / 2, top + 46, 0xFFFFFF);
        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
