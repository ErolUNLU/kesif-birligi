package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** Admin titan paneli (istemci): her güç iki satır (sahibi ve ayrıntılar), sağda ver / al / varyant / uyandır düğmeleri. */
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
        private static final int ROW = 30, TOP = 24, LIST_LINE = 20, PICK_ROW = 22;
        Net.PanelData data;
        /** Ver için oyuncu seçilen güç (-1 yok). */
        private int picking = -1;
        /** Alttaki listenin (oyuncu seçimi ya da güç sahipleri) kaydırması. */
        private int scroll;

        PanelScreen(Net.PanelData data) {
            super(Component.literal("Titan Paneli"));
            this.data = data;
        }

        private int w() {
            return Math.min(520, width - 20);
        }

        private int left() {
            return width / 2 - w() / 2;
        }

        private int buttonW() {
            return w() < 460 ? 40 : 50;
        }

        /** Düğme sütununun başladığı x. */
        private int buttonsX() {
            return left() + w() - 5 * (buttonW() + 2);
        }

        private int rowsEnd() {
            return TOP + data.rows().size() * ROW;
        }

        /** Alttaki listenin alanı. */
        private int listTop() {
            return rowsEnd() + (picking >= 0 ? 26 : 16);
        }

        private int listBottom() {
            return height - 40;
        }

        private int pickCols() {
            return Math.max(1, w() / 112);
        }

        private int listSize() {
            if (picking >= 0) return (data.players().size() + pickCols() - 1) / pickCols();
            int n = 0;
            for (Net.PanelPlayer pl : data.players()) if (pl.powers().length > 0) n++;
            return n;
        }

        private int listVisible() {
            return Math.max(1, (listBottom() - listTop()) / (picking >= 0 ? PICK_ROW : LIST_LINE));
        }

        void rebuild() {
            scroll = Math.max(0, Math.min(scroll, Math.max(0, listSize() - listVisible())));
            if (minecraft != null) init(minecraft, width, height);
        }

        @Override
        protected void init() {
            int bw = buttonW(), x = buttonsX();
            int y = TOP;
            for (Net.PanelRow r : data.rows()) {
                int by = y + 6;
                boolean has = !r.holder().isEmpty();
                addRenderableWidget(Button.builder(Component.literal("Ver"), b -> {
                    picking = r.power();
                    scroll = 0;
                    rebuild();
                }).bounds(x, by, bw, 18).build());
                Button take = Button.builder(Component.literal("Al"), b -> send(AdminPanel.TAKE, r.power(), null)).bounds(x + bw + 2, by, bw, 18).build();
                take.active = has;
                addRenderableWidget(take);
                boolean hasVariants = r.power() == TitanPowers.Power.CENE.ordinal() || r.power() == TitanPowers.Power.KURUCU.ordinal()
                        || r.power() == TitanPowers.Power.SAVAS_CEKICI.ordinal();
                Button variant = Button.builder(Component.literal("Varyant"), b -> send(AdminPanel.VARIANT, r.power(), null))
                        .bounds(x + 2 * (bw + 2), by, bw, 18).build();
                variant.active = has && hasVariants && r.online();
                addRenderableWidget(variant);
                if (r.power() == TitanPowers.Power.KURUCU.ordinal()) {
                    Button awaken = Button.builder(Component.literal(r.awake() == 1 ? "Uyut" : "Uyandır"),
                            b -> send(AdminPanel.AWAKEN, r.power(), null)).bounds(x + 3 * (bw + 2), by, bw, 18).build();
                    awaken.active = has && !r.villager() && (r.awake() == 0 || r.awake() == 1);
                    addRenderableWidget(awaken);
                    // Savaş Çekici bedeninde koza mı ense mi (görünen durumun tersine geçer)
                    boolean inBody = r.nape() == 1 || r.nape() == 3;
                    Button nape = Button.builder(Component.literal(inBody ? "Ense" : "Koza"), b -> send(AdminPanel.NAPE, r.power(), null))
                            .bounds(x + 4 * (bw + 2), by, bw, 18).build();
                    nape.active = has && r.nape() >= 0 && r.online();
                    nape.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                            "Savaş Çekici bedenine dönüşünce ense bedende mi olsun yoksa koza mı çıksın. Tıklayınca değişir.")));
                    addRenderableWidget(nape);
                }
                y += ROW;
            }
            if (picking >= 0) {
                addRenderableWidget(Button.builder(Component.literal("Vazgeç"), b -> {
                    picking = -1;
                    scroll = 0;
                    rebuild();
                }).bounds(left() + w() - 70, rowsEnd() + 4, 70, 18).build());
                int cols = pickCols(), cw = w() / cols;
                int py = listTop();
                List<Net.PanelPlayer> players = data.players();
                for (int i = scroll * cols; i < players.size() && i < (scroll + listVisible()) * cols; i++) {
                    Net.PanelPlayer pl = players.get(i);
                    int bx = left() + (i % cols) * cw;
                    int by = py + (i / cols - scroll) * PICK_ROW;
                    String label = font.plainSubstrByWidth(pl.name(), cw - 14);
                    if (!label.equals(pl.name())) label = font.plainSubstrByWidth(pl.name(), cw - 14 - font.width("…")) + "…";
                    addRenderableWidget(Button.builder(Component.literal(label), b -> {
                        send(AdminPanel.GIVE, picking, pl.id());
                        picking = -1;
                        scroll = 0;
                    }).bounds(bx, by, cw - 4, 18).build());
                }
            }
            if (picking < 0) {
                // Gücü olanlar listesi: sertleşme ve kristal kırma düğmeleri
                int ly = listTop(), index = 0, shown = 0;
                for (Net.PanelPlayer pl : data.players()) {
                    if (pl.powers().length == 0) continue;
                    if (index++ < scroll) continue;
                    if (shown >= listVisible()) break;
                    String hard = pl.hardening() == 2 ? "§bDoğuştan" : pl.hardening() == 1 ? "§aSertleşme" : "§7Sertleşme yok";
                    Button hb = Button.builder(Component.literal(hard), b -> send(AdminPanel.HARDENING, 0, pl.id()))
                            .bounds(left() + w() - 172, ly, 96, 18).build();
                    hb.active = pl.hardening() != 2;
                    hb.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(pl.hardening() == 2
                            ? "Savaş Çekici ve uyanmış Kurucu sertleşmeyi doğuştan bilir."
                            : "Sertleşme yeteneği (Zırh İksiri ile açılan). Tıklayınca açılır/kapanır.")));
                    addRenderableWidget(hb);
                    if (pl.sealed()) {
                        addRenderableWidget(Button.builder(Component.literal("§bKristali Kır"), b -> send(AdminPanel.BREAK_CRYSTAL, 0, pl.id()))
                                .bounds(left() + w() - 74, ly, 74, 18).build());
                    }
                    ly += LIST_LINE;
                    shown++;
                }
            }
            addRenderableWidget(Button.builder(Component.literal("Kapat"), b -> onClose()).bounds(width / 2 - 50, height - 24, 100, 20).build());
        }

        private void send(int action, int power, @Nullable UUID target) {
            Net.CHANNEL.sendToServer(new Net.PanelAction(action, power, target != null ? target : new UUID(0L, 0L)));
        }

        /** Yazıyı genişliğe sığdırır, sığmazsa sonuna … koyar. */
        private String fit(String text, int max) {
            if (font.width(text) <= max) return text;
            return font.plainSubstrByWidth(text, Math.max(0, max - font.width("…"))) + "…";
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            renderBackground(g);
            int l = left(), w = w();
            g.drawCenteredString(font, "§6§l⚡ Titan Paneli", width / 2, 8, 0xFFFFFF);
            int textX = l + 6, textMax = buttonsX() - textX - 6;
            int y = TOP;
            for (Net.PanelRow r : data.rows()) {
                g.fill(l, y + 1, l + w, y + ROW - 1, 0x80101010);
                // 1. satır: güç ve sahibi
                String holder = r.holder().isEmpty() ? "§8boşta" : (r.online() || r.villager() ? "§f" : "§7") + r.holder();
                g.drawString(font, fit("§6" + powerName(r.power()) + " §8» " + holder, textMax), textX, y + 5, 0xFFFFFF);
                // 2. satır: ayrıntılar
                if (!r.holder().isEmpty()) {
                    StringBuilder d = new StringBuilder("§7" + r.order() + ". güç");
                    if (!r.online() && !r.villager()) d.append(" §8· çevrimdışı");
                    if (!r.variant().isEmpty() && !"varsayılan".equals(r.variant())) d.append(" §8· §bvaryant: ").append(r.variant());
                    if (r.awake() == 1) d.append(" §8· §6uyanmış");
                    else if (r.awake() == 2) d.append(" §8· §6kraliyet");
                    else if (r.awake() == 0) d.append(" §8· §7uyanmamış");
                    if (r.crystal() >= 0) d.append(" §8· §bkristal ").append(r.crystal()).append(" sn");
                    if (r.nape() >= 0) d.append(" §8· §7Savaş Çekici'nde: §f").append(r.nape() % 2 == 1 ? "ense" : "koza")
                            .append(r.nape() >= 2 ? " §7(seçili)" : " §8(otomatik)");
                    g.drawString(font, fit(d.toString(), textMax), textX, y + 17, 0xFFFFFF);
                }
                y += ROW;
            }
            if (picking >= 0) {
                g.drawString(font, fit("§e" + powerName(picking) + " §fkime verilsin?", w - 80), l, rowsEnd() + 9, 0xFFFFFF);
                if (data.players().isEmpty()) g.drawString(font, "§8Çevrimiçi oyuncu yok.", l, listTop() + 4, 0xFFFFFF);
            } else {
                g.drawString(font, "§7Gücü olan oyuncular (alındığı sırayla):", l, rowsEnd() + 4, 0xFFFFFF);
                int ly = listTop(), index = 0, shown = 0;
                for (Net.PanelPlayer pl : data.players()) {
                    if (pl.powers().length == 0) continue;
                    if (index++ < scroll) continue;
                    if (shown >= listVisible()) break;
                    StringBuilder sb = new StringBuilder("§f" + pl.name() + "§7: ");
                    for (int i = 0; i < pl.powers().length; i++) {
                        if (i > 0) sb.append(" §8→ §7");
                        sb.append(powerName(pl.powers()[i]));
                    }
                    if (pl.sealed()) sb.append(" §b(Kristal Uyku)");
                    g.drawString(font, fit(sb.toString(), w - 180), l + 4, ly + 5, 0xFFFFFF);
                    ly += LIST_LINE;
                    shown++;
                }
                if (index == 0) g.drawString(font, "§8Kimsede titan gücü yok.", l + 4, ly, 0xFFFFFF);
            }
            if (listSize() > listVisible()) {
                g.drawCenteredString(font, "§8" + (scroll + 1) + "-" + Math.min(listSize(), scroll + listVisible()) + " / " + listSize()
                        + " (tekerlekle kaydır)", width / 2, height - 36, 0xFFFFFF);
            }
            super.render(g, mouseX, mouseY, delta);
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double delta) {
            int old = scroll;
            scroll = Math.max(0, Math.min(Math.max(0, listSize() - listVisible()), scroll - (int) Math.signum(delta)));
            if (scroll != old) rebuild();
            return true;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
