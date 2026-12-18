package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** İstemci: titana isim verme kutusu ve titan listesi ekranı. */
public final class TitanScreens {
    private TitanScreens() {
    }

    public static void openName(Net.NameOpen m) {
        Minecraft.getInstance().setScreen(new NameScreen(m.id(), m.name()));
    }

    public static void openList(Net.TitanList m) {
        Minecraft.getInstance().setScreen(new ListScreen(m.entries(), m.exclude()));
    }

    private static class NameScreen extends Screen {
        private final int id;
        private final String current;
        private EditBox box;

        NameScreen(int id, String current) {
            super(Component.literal("Titana İsim Ver"));
            this.id = id;
            this.current = current;
        }

        @Override
        protected void init() {
            box = new EditBox(font, width / 2 - 100, height / 2 - 10, 200, 20, Component.literal("İsim"));
            box.setMaxLength(24);
            box.setValue(current);
            addRenderableWidget(box);
            setInitialFocus(box);
            addRenderableWidget(Button.builder(Component.literal("Onayla"), b -> confirm())
                    .bounds(width / 2 - 100, height / 2 + 16, 98, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Vazgeç"), b -> onClose())
                    .bounds(width / 2 + 2, height / 2 + 16, 98, 20).build());
        }

        private void confirm() {
            Net.CHANNEL.sendToServer(new Net.NameSet(id, box.getValue()));
            onClose();
        }

        @Override
        public boolean keyPressed(int key, int scan, int mods) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                confirm();
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            renderBackground(g);
            g.drawCenteredString(font, "§6§lTitana İsim Ver", width / 2, height / 2 - 40, 0xFFFFFF);
            g.drawCenteredString(font, "§7Boş bırakırsan isim silinir.", width / 2, height / 2 - 26, 0xFFFFFF);
            super.render(g, mouseX, mouseY, delta);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    private static class ListScreen extends Screen {
        private static final int ROW = 26, W = 400;
        private static final String[] BUTTONS = {"Seç", "İsim", "Koru", "Omuz", "Nöbet"};
        private static final int[] ACTIONS = {0, 1, 2, 3, 4};
        private static final int BW = 38;
        private final List<Net.TitanEntry> entries;
        /** "Seçililer hariç" modu. */
        private final boolean exclude;
        private int scroll;

        ListScreen(List<Net.TitanEntry> entries, boolean exclude) {
            super(Component.literal("Titanlarım"));
            this.entries = entries;
            this.exclude = exclude;
        }

        private int left() {
            return width / 2 - W / 2;
        }

        private int top() {
            return 52;
        }

        private int visible() {
            return Math.max(1, (height - top() - 20) / ROW);
        }

        @Override
        protected void init() {
            boolean anySelected = entries.stream().anyMatch(Net.TitanEntry::selected);
            Button clear = Button.builder(Component.literal("Seçimi kaldır"), b -> Net.CHANNEL.sendToServer(new Net.TitanAction(-1, 0)))
                    .bounds(width / 2 + W / 2 - 90, 24, 90, 18).build();
            clear.active = anySelected;
            addRenderableWidget(clear);
            addRenderableWidget(Button.builder(Component.literal(exclude ? "Mod: §cSeçililer hariç" : "Mod: §aSadece seçililer"),
                    b -> Net.CHANNEL.sendToServer(new Net.TitanAction(-1, 1))).bounds(width / 2 + W / 2 - 130, 4, 130, 18).build());
            // Seni taşıyan titan varsa: aşağı inip aramadan oradan in
            for (Net.TitanEntry e : entries) {
                if ((e.flags() & 6) == 0) continue;
                boolean hand = (e.flags() & 2) != 0;
                addRenderableWidget(Button.builder(Component.literal(hand ? "Korumadan in" : "Omuzdan in"), b -> {
                    Net.CHANNEL.sendToServer(new Net.TitanAction(e.id(), hand ? 2 : 3));
                    onClose();
                }).bounds(width / 2 + W / 2 - 90 - 4 - 90, 24, 90, 18).build());
                break;
            }
        }

        /** Satırın sağındaki butonun sol kenarı. */
        private int buttonX(int i) {
            return left() + W - (BUTTONS.length - i) * (BW + 2);
        }

        private boolean active(Net.TitanEntry e, int i) {
            return e.here() || i == 1;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            renderBackground(g);
            g.drawString(font, "§6§l⚔ Titanlarım §8(" + entries.size() + ")", left(), 22, 0xFFFFFF);
            g.drawString(font, exclude ? "§7Emirler seçmediğin (nöbette olmayan) titanlara gider."
                    : "§7Birden çok seçebilirsin; emirler sadece seçililere gider.", left(), 34, 0xFFFFFF);
            if (entries.isEmpty()) g.drawCenteredString(font, "§8Hiç titanın yok.", width / 2, height / 2, 0xFFFFFF);
            int x = left(), y = top();
            for (int i = scroll; i < entries.size() && i < scroll + visible(); i++) {
                Net.TitanEntry e = entries.get(i);
                g.fill(x, y, x + W, y + ROW - 2, !e.selected() ? 0x80101010 : exclude ? 0xA05A3030 : 0xA0305A30);
                String name = e.name().isEmpty() ? "§f" + e.kind() : "§e" + e.name() + " §8(" + e.kind() + ")";
                g.drawString(font, (e.selected() ? (exclude ? "§c✖ " : "§a◎ ") : "") + name, x + 6, y + 3, 0xFFFFFF);
                String where = e.here() ? e.x() + " " + e.y() + " " + e.z() : e.dim() + " • " + e.x() + " " + e.z();
                g.drawString(font, e.state() + " §8• §7" + where, x + 6, y + 13, 0xFFFFFF);
                for (int b = 0; b < BUTTONS.length; b++) {
                    int bx = buttonX(b), by = y + 3;
                    boolean on = (b == 0 && e.selected()) || (b == 2 && (e.flags() & 2) != 0)
                            || (b == 3 && (e.flags() & 4) != 0) || (b == 4 && (e.flags() & 1) != 0);
                    boolean hover = mouseX >= bx && mouseX < bx + BW && mouseY >= by && mouseY < by + 18;
                    int color = !active(e, b) ? 0xFF202020 : on ? (b == 0 && exclude ? 0xFF8A2E2E : 0xFF2E7D4F) : hover ? 0xFF505050 : 0xFF353535;
                    g.fill(bx, by, bx + BW, by + 18, color);
                    g.drawCenteredString(font, (active(e, b) ? "§f" : "§8") + (b == 0 && exclude ? "Hariç" : BUTTONS[b]), bx + BW / 2, by + 5, 0xFFFFFF);
                }
                y += ROW;
            }
            super.render(g, mouseX, mouseY, delta);
            // Butonların açıklaması
            y = top();
            for (int i = scroll; i < entries.size() && i < scroll + visible(); i++) {
                for (int b = 0; b < BUTTONS.length; b++) {
                    int bx = buttonX(b), by = y + 3;
                    if (mouseX >= bx && mouseX < bx + BW && mouseY >= by && mouseY < by + 18) {
                        g.renderTooltip(font, Component.literal(switch (b) {
                            case 0 -> exclude ? "Bu titanı emirlerin dışında tut (tekrar bas: kaldır)"
                                    : "Bu titanı seç, birden çok seçebilirsin (tekrar bas: kaldır)";
                            case 1 -> "Bu titana isim ver";
                            case 2 -> "Beni Koru: seni avucuna alır, titan ölmedikçe hasar almazsın";
                            case 3 -> "Omzuna Al: seni omzuna alır, hasar alabilirsin";
                            default -> "Nöbet: bulunduğu yeri korur (tekrar bas: bırak)";
                        }), mouseX, mouseY);
                    }
                }
                y += ROW;
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (super.mouseClicked(mx, my, button)) return true;
            int y = top();
            for (int i = scroll; i < entries.size() && i < scroll + visible(); i++) {
                Net.TitanEntry e = entries.get(i);
                for (int b = 0; b < BUTTONS.length; b++) {
                    int bx = buttonX(b), by = y + 3;
                    if (mx >= bx && mx < bx + BW && my >= by && my < by + 18) {
                        if (!active(e, b)) return true;
                        if (ACTIONS[b] == 1) {
                            Minecraft.getInstance().setScreen(new NameScreen(e.id(), e.name()));
                        } else {
                            Net.CHANNEL.sendToServer(new Net.TitanAction(e.id(), ACTIONS[b]));
                            if (ACTIONS[b] == 2 || ACTIONS[b] == 3) onClose();
                        }
                        return true;
                    }
                }
                y += ROW;
            }
            return false;
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double delta) {
            scroll = Math.max(0, Math.min(Math.max(0, entries.size() - visible()), scroll - (int) Math.signum(delta)));
            return true;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
