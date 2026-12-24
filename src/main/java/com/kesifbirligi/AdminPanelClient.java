package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** Admin titan paneli (istemci): her güç bir satır, düğmelerle ver / al / varyant / uyandır. */
public final class AdminPanelClient {
    private AdminPanelClient() {
    }

    public static void open(Net.PanelData data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof PanelScreen old) {
            old.data = data;
            old.rebuild();
            return;
        }
        mc.setScreen(new PanelScreen(data));
    }

    private static String powerName(int index) {
        TitanPowers.Power[] all = TitanPowers.Power.values();
        return index >= 0 && index < all.length ? all[index].label : "?";
    }

    static class PanelScreen extends Screen {
        private static final int W = 470, ROW = 24;
        Net.PanelData data;
        /** Ver için oyuncu seçilen güç (-1 yok). */
        private int picking = -1;
        private int scroll;

        PanelScreen(Net.PanelData data) {
            super(Component.literal("Titan Paneli"));
            this.data = data;
        }

        private int left() {
            return width / 2 - W / 2;
        }

        void rebuild() {
            if (minecraft != null) init(minecraft, width, height);
        }

        @Override
        protected void init() {
            int y = 34;
            for (Net.PanelRow r : data.rows()) {
                int x = left() + W - 4 * 64;
                boolean has = !r.holder().isEmpty();
                addRenderableWidget(Button.builder(Component.literal("Ver"), b -> {
                    picking = r.power();
                    rebuild();
                }).bounds(x, y, 60, 18).build());
                Button take = Button.builder(Component.literal("Al"), b -> send(AdminPanel.TAKE, r.power(), null)).bounds(x + 64, y, 60, 18).build();
                take.active = has;
                addRenderableWidget(take);
                boolean hasVariants = r.power() == TitanPowers.Power.CENE.ordinal() || r.power() == TitanPowers.Power.KURUCU.ordinal();
                Button variant = Button.builder(Component.literal("Varyant"), b -> send(AdminPanel.VARIANT, r.power(), null))
                        .bounds(x + 128, y, 60, 18).build();
                variant.active = has && hasVariants && r.online();
                addRenderableWidget(variant);
                if (r.power() == TitanPowers.Power.KURUCU.ordinal()) {
                    Button awaken = Button.builder(Component.literal(r.awake() == 1 ? "Uyut" : "Uyandır"),
                            b -> send(AdminPanel.AWAKEN, r.power(), null)).bounds(x + 192, y, 60, 18).build();
                    awaken.active = has && !r.villager() && (r.awake() == 0 || r.awake() == 1);
                    addRenderableWidget(awaken);
                }
                y += ROW;
            }
            if (picking >= 0) {
                // Oyuncu seçimi
                int py = y + 26;
                int col = 0;
                for (Net.PanelPlayer pl : data.players()) {
                    int bx = left() + (col % 4) * (W / 4);
                    int by = py + (col / 4) * 22;
                    if (by > height - 30) break;
                    addRenderableWidget(Button.builder(Component.literal(pl.name()), b -> {
                        send(AdminPanel.GIVE, picking, pl.id());
                        picking = -1;
                    }).bounds(bx, by, W / 4 - 4, 18).build());
                    col++;
                }
                addRenderableWidget(Button.builder(Component.literal("Vazgeç"), b -> {
                    picking = -1;
                    rebuild();
                }).bounds(left() + W - 80, y + 4, 80, 18).build());
            }
            addRenderableWidget(Button.builder(Component.literal("Kapat"), b -> onClose()).bounds(width / 2 - 50, height - 24, 100, 20).build());
        }

        private void send(int action, int power, @Nullable UUID target) {
            Net.CHANNEL.sendToServer(new Net.PanelAction(action, power, target != null ? target : new UUID(0L, 0L)));
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            renderBackground(g);
            g.drawCenteredString(font, "§6§l⚡ Titan Paneli", width / 2, 10, 0xFFFFFF);
            g.drawString(font, "§7Güç", left(), 24, 0xFFFFFF);
            g.drawString(font, "§7Sahibi", left() + 92, 24, 0xFFFFFF);
            int y = 34;
            for (Net.PanelRow r : data.rows()) {
                g.fill(left(), y - 2, left() + W, y + ROW - 4, 0x80101010);
                g.drawString(font, "§6" + powerName(r.power()), left() + 4, y + 5, 0xFFFFFF);
                String holder;
                if (r.holder().isEmpty()) {
                    holder = "§8boşta";
                } else {
                    holder = (r.online() || r.villager() ? "§f" : "§7") + r.holder() + " §8(" + r.order() + ". güç)";
                    if (!r.variant().isEmpty() && !"varsayılan".equals(r.variant())) holder += " §b" + r.variant();
                    if (r.awake() == 1) holder += " §6uyanmış";
                    else if (r.awake() == 2) holder += " §6kraliyet";
                    else if (r.awake() == 0) holder += " §7uyanmamış";
                    if (r.crystal() >= 0) holder += " §b❄" + r.crystal() + "sn";
                }
                g.drawString(font, holder, left() + 92, y + 5, 0xFFFFFF);
                y += ROW;
            }
            if (picking >= 0) {
                g.drawString(font, "§e" + powerName(picking) + " §fkime verilsin?", left(), y + 9, 0xFFFFFF);
            } else {
                // Gücü olan oyuncular
                y += 6;
                g.drawString(font, "§7Gücü olan oyuncular (alındığı sırayla):", left(), y, 0xFFFFFF);
                y += 12;
                for (Net.PanelPlayer pl : data.players()) {
                    if (pl.powers().length == 0) continue;
                    if (y > height - 34) break;
                    StringBuilder sb = new StringBuilder("§f" + pl.name() + "§7: ");
                    for (int i = 0; i < pl.powers().length; i++) {
                        if (i > 0) sb.append(" §8→ §7");
                        sb.append(powerName(pl.powers()[i]));
                    }
                    g.drawString(font, sb.toString(), left() + 4, y, 0xFFFFFF);
                    y += 11;
                }
            }
            super.render(g, mouseX, mouseY, delta);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
