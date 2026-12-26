package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Admin titan paneli (istemci). İki sekme:
 * Güçler: her güç iki satır (sahibi ve ayrıntılar), sağda ver / al / varyant / uyandır / koza-ense; altta güç sahipleri
 * (dayanıklılık doldur/boşalt, sertleşme, kristal kırma) ve üstte Kristal Uyku süresi.
 * Kontrol: gücü olan köylüler, omurilik sıvısı enjekte edilmişler (temizle) ve oyuncuya sıvı enjekte etme.
 */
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

    private static final UUID NONE = new UUID(0L, 0L);

    static class PanelScreen extends Screen {
        private static final int ROW = 30, TOP = 24, LIST_LINE = 20, PICK_ROW = 22;
        Net.PanelData data;
        /** 0 Güçler, 1 Kontrol. */
        private int tab;
        /** Ver için oyuncu seçilen güç (-1 yok). */
        private int picking = -1;
        /** Sıvı enjekte: 0 yok, 1 hedef seçiliyor, 2 kaynak seçiliyor. */
        private int injectStep;
        @Nullable private UUID injectTarget;
        /** Kontrol: yönetilen köylü (null: liste). */
        @Nullable private UUID managing;
        private String injectTargetName = "";
        /** Alttaki listenin kaydırması. */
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

        private int right() {
            return left() + w();
        }

        private int buttonW() {
            return w() < 440 ? 44 : 54;
        }

        /** Güç satırlarındaki düğme sütununun başladığı x. */
        private int buttonsX() {
            return right() - 4 * (buttonW() + 2);
        }

        private int rowsEnd() {
            return TOP + data.rows().size() * ROW;
        }

        private boolean grid() {
            return picking >= 0 || injectStep > 0;
        }

        /** Alttaki listenin alanı. */
        private int listTop() {
            if (tab == 1) return grid() ? TOP + 26 : TOP + 24;

            return rowsEnd() + (picking >= 0 ? 26 : 16);
        }

        private int listBottom() {
            return height - 40;
        }

        private int pickCols() {
            return Math.max(1, w() / 112);
        }

        /** Oyuncu seçme ızgarasındaki seçenekler. */
        private record Choice(String label, Runnable run) {}

        private List<Choice> choices() {
            List<Choice> out = new ArrayList<>();
            if (picking >= 0) {
                for (Net.PanelPlayer pl : data.players()) {
                    out.add(new Choice(pl.name(), () -> {
                        send(AdminPanel.GIVE, picking, pl.id(), null);
                        picking = -1;
                        scroll = 0;
                    }));
                }
            } else if (injectStep == 1) {
                for (Net.PanelPlayer pl : data.players()) {
                    if (pl.powers().length > 0 || pl.injected()) continue;
                    out.add(new Choice(pl.name(), () -> {
                        injectTarget = pl.id();
                        injectTargetName = pl.name();
                        injectStep = 2;
                        scroll = 0;
                        rebuild();
                    }));
                }
            } else if (injectStep == 2) {
                out.add(new Choice("§cSaf titan sıvısı", () -> finishInject(null)));
                for (Net.PanelPlayer pl : data.players()) {
                    if (pl.id().equals(injectTarget)) continue;
                    out.add(new Choice(pl.name() + "'in sıvısı", () -> finishInject(pl.id())));
                }
            }
            return out;
        }

        private void finishInject(@Nullable UUID source) {
            if (injectTarget != null) send(AdminPanel.INJECT, 0, injectTarget, source);
            injectStep = 0;
            injectTarget = null;
            scroll = 0;
        }

        /** Kontrol sekmesinin satırları: başlık ya da kayıt; kayıtta temizle / yönet / kaldır düğmesi olabilir. */
        private record Line(String text, boolean title, @Nullable UUID clean, @Nullable UUID manage, @Nullable UUID unprotect) {
            Line(String text, boolean title, @Nullable UUID clean) {
                this(text, title, clean, null, null);
            }
        }

        private List<Line> controlLines() {
            List<Line> out = new ArrayList<>();
            out.add(new Line("§6Gücü olan köylüler", true, null));
            if (data.villagers().isEmpty()) out.add(new Line("§8Yok.", false, null));
            for (Net.PanelVillager v : data.villagers()) {
                String t = "§e" + powerName(v.power()) + " §8» §f" + v.name() + " §7(" + v.where() + ")" + (v.shifted() ? " §c[titan: " + v.status() + "]" : "");
                out.add(new Line(t, false, null, v.id(), null));
            }
            out.add(new Line("§6Omurilik sıvısı enjekte edilmişler", true, null));
            if (data.injected().isEmpty()) out.add(new Line("§8Yok.", false, null));
            for (Net.PanelInjected in : data.injected()) {
                String t = "§f" + in.name() + " §8» §7" + in.source() + (in.owner() ? " §6(onun titanı olur)" : "")
                        + (in.transforming() ? " §c(dönüşüyor)" : "");
                out.add(new Line(t, false, in.id()));
            }
            out.add(new Line("§6Dokunulmazlar", true, null));
            if (data.protectedList().isEmpty()) out.add(new Line("§8Yok.", false, null));
            for (Net.PanelProtected pr : data.protectedList()) out.add(new Line("§f" + pr.name() + " §8» §7" + pr.by(), false, null, null, pr.id()));
            return out;
        }

        private List<Net.PanelPlayer> holders() {
            List<Net.PanelPlayer> out = new ArrayList<>();
            for (Net.PanelPlayer pl : data.players()) if (pl.powers().length > 0) out.add(pl);
            return out;
        }

        private int listSize() {
            if (tab == 1 && managed() != null) return 0;
            if (grid()) return (choices().size() + pickCols() - 1) / pickCols();
            return tab == 1 ? controlLines().size() : holders().size();
        }

        private int listVisible() {
            return Math.max(1, (listBottom() - listTop()) / (grid() ? PICK_ROW : LIST_LINE));
        }

        void rebuild() {
            scroll = Math.max(0, Math.min(scroll, Math.max(0, listSize() - listVisible())));
            if (minecraft != null) init(minecraft, width, height);
        }

        private void switchTab(int t) {
            tab = t;
            managing = null;
            picking = -1;
            injectStep = 0;
            scroll = 0;
            rebuild();
        }

        @Override
        protected void init() {
            // Sekmeler
            Button powersTab = Button.builder(Component.literal("Güçler"), b -> switchTab(0)).bounds(left(), 4, 56, 16).build();
            powersTab.active = tab != 0;
            addRenderableWidget(powersTab);
            Button controlTab = Button.builder(Component.literal("Kontrol"), b -> switchTab(1)).bounds(left() + 58, 4, 56, 16).build();
            controlTab.active = tab != 1;
            addRenderableWidget(controlTab);
            if (tab == 0) initPowers();
            else initControl();
            if (grid()) initGrid();
            addRenderableWidget(Button.builder(Component.literal("Kapat"), b -> onClose()).bounds(width / 2 - 50, height - 24, 100, 20).build());
        }

        private void initPowers() {
            // Kristal Uyku süresi
            int sec = data.crystalSeconds();
            addRenderableWidget(Button.builder(Component.literal("-"), b -> send(AdminPanel.CRYSTAL_TIME, Math.max(10, sec - 10), null, null))
                    .bounds(right() - 34, 4, 16, 16).tooltip(Tooltip.create(Component.literal("Kristal Uyku süresi -10 sn"))).build());
            addRenderableWidget(Button.builder(Component.literal("+"), b -> send(AdminPanel.CRYSTAL_TIME, Math.min(3600, sec + 10), null, null))
                    .bounds(right() - 16, 4, 16, 16).tooltip(Tooltip.create(Component.literal("Kristal Uyku süresi +10 sn"))).build());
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
                Button take = Button.builder(Component.literal("Al"), b -> send(AdminPanel.TAKE, r.power(), null, null)).bounds(x + bw + 2, by, bw, 18).build();
                take.active = has;
                addRenderableWidget(take);
                boolean hasVariants = r.power() == TitanPowers.Power.CENE.ordinal() || r.power() == TitanPowers.Power.KURUCU.ordinal()
                        || r.power() == TitanPowers.Power.SAVAS_CEKICI.ordinal() || r.power() == TitanPowers.Power.ZIRHLI.ordinal()
                        || r.power() == TitanPowers.Power.SALDIRI.ordinal();
                Button variant = Button.builder(Component.literal("Varyant"), b -> send(AdminPanel.VARIANT, r.power(), null, null))
                        .bounds(x + 2 * (bw + 2), by, bw, 18).build();
                // Köylü sahibinde de çalışır (Kurucu köylünün varyantı yok)
                variant.active = has && hasVariants && (r.online() || r.villager());
                addRenderableWidget(variant);
                if (r.power() == TitanPowers.Power.KURUCU.ordinal()) {
                    Button awaken = Button.builder(Component.literal(r.awake() == 1 ? "Uyut" : "Uyandır"),
                            b -> send(AdminPanel.AWAKEN, r.power(), null, null)).bounds(x + 3 * (bw + 2), by, bw, 18).build();
                    awaken.active = has && !r.villager() && (r.awake() == 0 || r.awake() == 1);
                    addRenderableWidget(awaken);
                }
                if (r.power() == TitanPowers.Power.SAVAS_CEKICI.ordinal()) {
                    // Dönüşünce koza mı çıksın, ense mi bedende olsun (uyanmış Kurucu'da hep ense)
                    boolean inBody = r.nape() == 1 || r.nape() == 3;
                    Button nape = Button.builder(Component.literal(inBody ? "Ense" : "Koza"), b -> send(AdminPanel.NAPE, r.power(), null, null))
                            .bounds(x + 3 * (bw + 2), by, bw, 18).build();
                    nape.active = has && (r.online() || r.villager()) && (r.nape() == 0 || r.nape() == 3);
                    nape.setTooltip(Tooltip.create(Component.literal(r.nape() == 1
                            ? "Uyanmış Kurucu'da ense her zaman bedende."
                            : "Savaş Çekici'ne dönüşünce koza mı çıksın, ense mi bedende olsun. Tıklayınca değişir.")));
                    addRenderableWidget(nape);
                }
                y += ROW;
            }
            if (picking >= 0) {
                addRenderableWidget(Button.builder(Component.literal("Vazgeç"), b -> {
                    picking = -1;
                    scroll = 0;
                    rebuild();
                }).bounds(right() - 70, rowsEnd() + 4, 70, 18).build());
                return;
            }
            // Güç sahipleri: dayanıklılık, sertleşme, kristal kırma
            int ly = listTop();
            List<Net.PanelPlayer> list = holders();
            for (int i = scroll; i < list.size() && i < scroll + listVisible(); i++) {
                Net.PanelPlayer pl = list.get(i);
                int kx = right() - 70, hx = kx - 92, ex = hx - 48, fx = ex - 48;
                Button fill = Button.builder(Component.literal("Doldur"), b -> send(AdminPanel.STAMINA_FILL, 0, pl.id(), null))
                        .bounds(fx, ly, 46, 18).tooltip(Tooltip.create(Component.literal("Dayanıklılığı fuller."))).build();
                Button empty = Button.builder(Component.literal("Boşalt"), b -> send(AdminPanel.STAMINA_EMPTY, 0, pl.id(), null))
                        .bounds(ex, ly, 46, 18).tooltip(Tooltip.create(Component.literal("Dayanıklılığı sıfırlar, dönüşemez."))).build();
                fill.active = empty.active = pl.stamina() >= 0;
                addRenderableWidget(fill);
                addRenderableWidget(empty);
                String hard = pl.hardening() == 2 ? "§bDoğuştan" : pl.hardening() == 1 ? "§aSertleşme" : "§7Sertleşme yok";
                Button hb = Button.builder(Component.literal(hard), b -> send(AdminPanel.HARDENING, 0, pl.id(), null)).bounds(hx, ly, 90, 18).build();
                hb.active = pl.hardening() != 2;
                hb.setTooltip(Tooltip.create(Component.literal(pl.hardening() == 2
                        ? "Savaş Çekici ve uyanmış Kurucu sertleşmeyi doğuştan bilir."
                        : "Sertleşme yeteneği (Zırh İksiri ile açılan). Tıklayınca açılır/kapanır.")));
                addRenderableWidget(hb);
                if (pl.sealed()) {
                    addRenderableWidget(Button.builder(Component.literal("§bKristali Kır"), b -> send(AdminPanel.BREAK_CRYSTAL, 0, pl.id(), null))
                            .bounds(kx, ly, 70, 18).build());
                }
                ly += LIST_LINE;
            }
        }

        @Nullable
        private Net.PanelVillager managed() {
            if (managing == null) return null;
            for (Net.PanelVillager v : data.villagers()) if (v.id().equals(managing)) return v;
            return null;
        }

        private void villager(int action, int param) {
            if (managing != null) send(AdminPanel.VILLAGER, action * 100 + param, managing, null);
        }

        /** Köylünün yönetim sayfası: dönüşüm, emirler, yetenekler, kontrol, ayarlar. */
        private void initVillager(Net.PanelVillager v) {
            int l = left(), y = TOP + 44, bw = (w() - 4 * 4) / 5;
            addRenderableWidget(Button.builder(Component.literal("Geri"), b -> {
                managing = null;
                scroll = 0;
                rebuild();
            }).bounds(right() - 60, TOP, 60, 18).build());
            // Dönüşüm
            Button shift = Button.builder(Component.literal("§cDönüştür"), b -> villager(KoyluTitan.A_SHIFT, 0)).bounds(l, y, bw, 18).build();
            shift.active = !v.shifted();
            addRenderableWidget(shift);
            String[] revert = {"Hemen in", "10 sn sonra in", "30 sn sonra in", "60 sn sonra in"};
            int[] secs = {0, 10, 30, 60};
            for (int i = 0; i < 4; i++) {
                int sec = secs[i];
                Button r = Button.builder(Component.literal(revert[i]), b -> villager(sec == 0 ? KoyluTitan.A_REVERT : KoyluTitan.A_REVERT_IN, sec))
                        .bounds(l + (i + 1) * (bw + 4), y, bw, 18).build();
                r.active = v.shifted();
                addRenderableWidget(r);
            }
            // Emirler
            y += 30;
            int[] orders = {KoyluTitan.O_FOLLOW, KoyluTitan.O_STAY, KoyluTitan.O_GOTO, KoyluTitan.O_ATTACK, KoyluTitan.O_FREE};
            String[] tips = {"Seni takip eder.", "Olduğu yerde bekler (saldırana karşılık verir).", "Baktığın yere gider (128 blok).",
                    "Baktığın hedefe saldırır (128 blok).", "Kendi başına: tarafına göre davranır."};
            for (int i = 0; i < orders.length; i++) {
                int o = orders[i];
                Button b2 = Button.builder(Component.literal(KoyluTitan.orderName(o)), b -> villager(KoyluTitan.A_ORDER, o))
                        .bounds(l + i * (bw + 4), y, bw, 18).tooltip(Tooltip.create(Component.literal(tips[i]))).build();
                b2.active = v.shifted();
                addRenderableWidget(b2);
            }
            // Yetenekler
            y += 30;
            TitanPowers.Power pw = v.power() >= 0 && v.power() < TitanPowers.Power.values().length ? TitanPowers.Power.values()[v.power()] : null;
            int sw = (w() - 8 * 2) / 9;
            for (int slot = 1; slot <= 9; slot++) {
                AbilityCatalog.Info info = pw != null ? AbilityCatalog.get(pw, slot, AbilityCatalog.FORM_ELDIAN) : null;
                int sl = slot;
                Button ab = Button.builder(Component.literal(String.valueOf(slot)), b -> villager(KoyluTitan.A_ABILITY, sl))
                        .bounds(l + (slot - 1) * (sw + 2), y, sw, 18)
                        .tooltip(Tooltip.create(Component.literal(info != null ? info.name() : "Boş yuva"))).build();
                ab.active = v.shifted() && info != null;
                addRenderableWidget(ab);
            }
            // Kontrol Et
            y += 30;
            Button puppet = Button.builder(Component.literal("§6Kontrol Et"), b -> {
                villager(KoyluTitan.A_PUPPET, 0);
                onClose();
            }).bounds(l, y, w(), 20).tooltip(Tooltip.create(Component.literal(
                    "Titanın ensesine geçip kendin oynarsın (bütün yetenekler). Güç sana geçmez. Çıkmak için X."))).build();
            puppet.active = v.shifted();
            addRenderableWidget(puppet);
            // Ayarlar
            y += 30;
            String[] modes = {"§aKendi kendine", "§eSadece emirle", "§cHiç dönüşmez"};
            String[] sides = {"§7Tarafsız", "§aDost", "§cDüşman"};
            int cw = (w() - 6 * 4) / 7;
            addRenderableWidget(Button.builder(Component.literal(modes[Math.max(0, Math.min(2, v.mode()))]), b -> villager(KoyluTitan.A_MODE, 0))
                    .bounds(l, y, cw, 18).tooltip(Tooltip.create(Component.literal(
                            "Dönüşme izni: kendi kendine (ölümcül hasarda), sadece emirle (panelden), hiç."))).build());
            addRenderableWidget(Button.builder(Component.literal(sides[Math.max(0, Math.min(2, v.side()))]), b -> villager(KoyluTitan.A_SIDE, 0))
                    .bounds(l + (cw + 4), y, cw, 18).tooltip(Tooltip.create(Component.literal(
                            "Tarafsız: sadece saldırana. Dost: saf titanlara da. Düşman: oyunculara ve köylülere de."))).build());
            addRenderableWidget(Button.builder(Component.literal(v.autoRevert() ? "§aKendi iner" : "§cKendi inmez"),
                    b -> villager(KoyluTitan.A_AUTOREVERT, 0)).bounds(l + 2 * (cw + 4), y, cw, 18).tooltip(Tooltip.create(Component.literal(
                    "Açık: saldıran yoksa 1 dakika sonra iner, dayanıklılık erir. Kapalı: sen indirene kadar titan kalır, dayanıklılık erimez."))).build());
            String[] diffs = {"§aKolay", "§eNormal", "§cZor"};
            addRenderableWidget(Button.builder(Component.literal(diffs[Math.max(0, Math.min(2, v.difficulty()))]), b -> villager(KoyluTitan.A_DIFFICULTY, 0))
                    .bounds(l + 3 * (cw + 4), y, cw, 18).tooltip(Tooltip.create(Component.literal(
                            "Dövüş zorluğu: vuruşlar arası ara, seri uzunluğu, korunma ve yetenek sıklığı."))).build());
            addRenderableWidget(Button.builder(Component.literal("Doldur"), b -> villager(KoyluTitan.A_FILL, 0)).bounds(l + 4 * (cw + 4), y, cw, 18).build());
            addRenderableWidget(Button.builder(Component.literal("Boşalt"), b -> villager(KoyluTitan.A_EMPTY, 0)).bounds(l + 5 * (cw + 4), y, cw, 18).build());
            String hard = v.hardening() == 2 ? "§bDoğuştan" : v.hardening() == 1 ? "§aSertleşme" : "§7Sertleşme yok";
            addRenderableWidget(Button.builder(Component.literal(hard), b -> villager(KoyluTitan.A_HARDENING, 0)).bounds(l + 6 * (cw + 4), y, cw, 18)
                    .tooltip(Tooltip.create(Component.literal(v.hardening() == 2 ? "Savaş Çekici: sertleşme doğuştan gelir."
                            : "Sertleşme yeteneği. Tıklayınca açılır/kapanır."))).build());
        }

        private void initControl() {
            Net.PanelVillager v = managed();
            if (managing != null && v == null) managing = null;
            if (v != null) {
                initVillager(v);
                return;
            }
            if (injectStep > 0) {
                addRenderableWidget(Button.builder(Component.literal("Vazgeç"), b -> {
                    injectStep = 0;
                    injectTarget = null;
                    scroll = 0;
                    rebuild();
                }).bounds(right() - 70, TOP, 70, 18).build());
                return;
            }
            addRenderableWidget(Button.builder(Component.literal("§cSıvı Enjekte Et"), b -> {
                injectStep = 1;
                scroll = 0;
                rebuild();
            }).bounds(right() - 110, TOP, 110, 18).tooltip(Tooltip.create(Component.literal(
                    "Bir oyuncuya omurilik sıvısı enjekte eder: önce kişiyi, sonra kimin sıvısı olduğunu seç."))).build());
            int ly = listTop();
            List<Line> lines = controlLines();
            for (int i = scroll; i < lines.size() && i < scroll + listVisible(); i++) {
                Line line = lines.get(i);
                if (line.clean() != null) {
                    UUID id = line.clean();
                    addRenderableWidget(Button.builder(Component.literal("Temizle"), b -> send(AdminPanel.CLEAN, 0, id, null))
                            .bounds(right() - 60, ly, 60, 18).tooltip(Tooltip.create(Component.literal("Omurilik sıvısını siler, titana dönüşmez."))).build());
                }
                if (line.manage() != null) {
                    UUID id = line.manage();
                    addRenderableWidget(Button.builder(Component.literal("§6Yönet"), b -> {
                        managing = id;
                        scroll = 0;
                        rebuild();
                    }).bounds(right() - 60, ly, 60, 18).tooltip(Tooltip.create(Component.literal("Köylünün titanını yönet: dönüşüm, emirler, kontrol, ayarlar."))).build());
                }
                if (line.unprotect() != null) {
                    UUID id = line.unprotect();
                    addRenderableWidget(Button.builder(Component.literal("Kaldır"), b -> send(AdminPanel.UNPROTECT, 0, id, null))
                            .bounds(right() - 60, ly, 60, 18).tooltip(Tooltip.create(Component.literal("Dokunulmazlığı kaldırır."))).build());
                }
                ly += LIST_LINE;
            }
        }

        private void initGrid() {
            int cols = pickCols(), cw = w() / cols;
            int py = listTop();
            List<Choice> list = choices();
            for (int i = scroll * cols; i < list.size() && i < (scroll + listVisible()) * cols; i++) {
                Choice c = list.get(i);
                int bx = left() + (i % cols) * cw;
                int by = py + (i / cols - scroll) * PICK_ROW;
                addRenderableWidget(Button.builder(Component.literal(fitPlain(c.label(), cw - 14)), b -> c.run().run())
                        .bounds(bx, by, cw - 4, 18).build());
            }
        }

        private void send(int action, int power, @Nullable UUID target, @Nullable UUID extra) {
            Net.CHANNEL.sendToServer(new Net.PanelAction(action, power, target != null ? target : NONE, extra != null ? extra : NONE));
        }

        /** Yazıyı genişliğe sığdırır, sığmazsa sonuna … koyar. */
        private String fit(String text, int max) {
            if (font.width(text) <= max) return text;
            return font.plainSubstrByWidth(text, Math.max(0, max - font.width("…"))) + "…";
        }

        private String fitPlain(String text, int max) {
            return fit(text, max);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            renderBackground(g);
            int l = left(), w = w();
            g.drawCenteredString(font, "§6§l⚡ Titan Paneli", width / 2, 8, 0xFFFFFF);
            if (tab == 0) renderPowers(g, l, w);
            else renderControl(g, l, w);
            if (listSize() > listVisible()) {
                g.drawCenteredString(font, "§8" + (scroll + 1) + "-" + Math.min(listSize(), scroll + listVisible()) + " / " + listSize()
                        + " (tekerlekle kaydır)", width / 2, height - 36, 0xFFFFFF);
            }
            super.render(g, mouseX, mouseY, delta);
        }

        private void renderPowers(GuiGraphics g, int l, int w) {
            String crystal = "§bKristal Uyku: §f" + data.crystalSeconds() + " sn";
            g.drawString(font, crystal, right() - 38 - font.width(crystal), 8, 0xFFFFFF);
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
                    if (r.nape() >= 0) d.append(" §8· §7dönüşünce: §f").append(r.nape() == 0 ? "koza" : "ense")
                            .append(r.nape() == 1 ? " §6(Kurucu)" : r.nape() == 3 ? " §7(seçili)" : "");
                    g.drawString(font, fit(d.toString(), textMax), textX, y + 17, 0xFFFFFF);
                }
                y += ROW;
            }
            if (picking >= 0) {
                g.drawString(font, fit("§e" + powerName(picking) + " §fkime verilsin?", w - 80), l, rowsEnd() + 9, 0xFFFFFF);
                if (data.players().isEmpty()) g.drawString(font, "§8Çevrimiçi oyuncu yok.", l, listTop() + 4, 0xFFFFFF);
                return;
            }
            g.drawString(font, "§7Gücü olan oyuncular (alındığı sırayla):", l, rowsEnd() + 4, 0xFFFFFF);
            int ly = listTop();
            List<Net.PanelPlayer> list = holders();
            int textEnd = right() - 70 - 92 - 48 - 48 - 6;
            for (int i = scroll; i < list.size() && i < scroll + listVisible(); i++) {
                Net.PanelPlayer pl = list.get(i);
                StringBuilder sb = new StringBuilder("§f" + pl.name() + "§7: ");
                for (int k = 0; k < pl.powers().length; k++) {
                    if (k > 0) sb.append(" §8→ §7");
                    sb.append(powerName(pl.powers()[k]));
                }
                if (pl.stamina() >= 0) sb.append(" §8· §a%").append(pl.stamina());
                if (pl.sealed()) sb.append(" §b(Kristal Uyku)");
                g.drawString(font, fit(sb.toString(), textEnd - l - 4), l + 4, ly + 5, 0xFFFFFF);
                ly += LIST_LINE;
            }
            if (list.isEmpty()) g.drawString(font, "§8Kimsede titan gücü yok.", l + 4, ly + 5, 0xFFFFFF);
        }

        private void renderControl(GuiGraphics g, int l, int w) {
            Net.PanelVillager v = managed();
            if (v != null) {
                g.drawString(font, fit("§6" + powerName(v.power()) + " §8» §f" + v.name(), w - 70), l, TOP + 5, 0xFFFFFF);
                String info = "§7" + (v.shifted() ? "§cTitan halinde §8· §7durum: §f" + v.status() : "İnsan halinde") + " §8· §7yer: §f" + v.where()
                        + " §8· §7dayanıklılık: §a%" + v.stamina();
                g.drawString(font, fit(info, w), l, TOP + 20, 0xFFFFFF);
                g.drawString(font, "§8Dönüşüm", l, TOP + 34, 0xFFFFFF);
                g.drawString(font, "§8Emirler (baktığın yer / hedef)", l, TOP + 64, 0xFFFFFF);
                g.drawString(font, "§8Yetenekler", l, TOP + 94, 0xFFFFFF);
                g.drawString(font, "§8Ayarlar", l, TOP + 154, 0xFFFFFF);
                return;
            }
            if (injectStep == 1) {
                g.drawString(font, "§cKime omurilik sıvısı enjekte edilsin?", l, TOP + 5, 0xFFFFFF);
                if (choices().isEmpty()) g.drawString(font, "§8Enjekte edilebilecek oyuncu yok (gücü olanlar ve zaten enjekte edilmişler çıkmaz).",
                        l, listTop() + 4, 0xFFFFFF);
                return;
            }
            if (injectStep == 2) {
                g.drawString(font, fit("§f" + injectTargetName + " §ciçin kimin sıvısı?", w - 80), l, TOP + 5, 0xFFFFFF);
                return;
            }
            int ly = listTop();
            List<Line> lines = controlLines();
            for (int i = scroll; i < lines.size() && i < scroll + listVisible(); i++) {
                Line line = lines.get(i);
                if (line.title()) g.fill(l, ly + 1, l + w, ly + LIST_LINE - 1, 0x80101010);
                int max = w - (line.clean() != null || line.manage() != null || line.unprotect() != null ? 70 : 8);
                g.drawString(font, fit(line.text(), max), l + 4, ly + 6, 0xFFFFFF);
                ly += LIST_LINE;
            }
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
