package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Köylü Mührü paneli: dört kısıt anahtarı. */
public final class VillagerSealClient {
    private VillagerSealClient() {}

    public static void open(int entityId, String name, int flags) {
        Minecraft.getInstance().setScreen(new SealScreen(entityId, name, flags));
    }

    private static final class SealScreen extends Screen {
        private static final String[] LABELS = {"Evlenemez", "Meslek alamaz", "Eller boş", "Büyümesin"};
        private static final int[] BITS = {VillagerSeal.NO_MARRIAGE, VillagerSeal.NO_JOB, VillagerSeal.EMPTY_HANDS, VillagerSeal.NO_GROWTH};
        private final int entityId;
        private final String name;
        private int flags;

        SealScreen(int entityId, String name, int flags) {
            super(Component.literal("Köylü Mührü"));
            this.entityId = entityId;
            this.name = name;
            this.flags = flags;
        }

        private Component label(int i) {
            boolean on = (flags & BITS[i]) != 0;
            return Component.literal(LABELS[i] + ": " + (on ? "§aAçık" : "§cKapalı"));
        }

        @Override
        protected void init() {
            int x = width / 2 - 80, y = height / 2 - 48;
            for (int i = 0; i < LABELS.length; i++) {
                final int k = i;
                addRenderableWidget(Button.builder(label(i), b -> {
                    flags ^= BITS[k];
                    b.setMessage(label(k));
                }).bounds(x, y + i * 24, 160, 20).build());
            }
            addRenderableWidget(Button.builder(Component.literal("Kaydet"), b -> {
                Net.CHANNEL.sendToServer(new Net.SealSet(entityId, flags));
                onClose();
            }).bounds(x, y + LABELS.length * 24 + 8, 160, 20).build());
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            renderBackground(g);
            g.drawCenteredString(font, "§6Köylü Mührü", width / 2, height / 2 - 76, 0xFFFFFF);
            g.drawCenteredString(font, "§f" + name, width / 2, height / 2 - 62, 0xFFFFFF);
            super.render(g, mouseX, mouseY, partialTick);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
