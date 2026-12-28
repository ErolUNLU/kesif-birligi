package com.kesifbirligi;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Günlük ekranları (istemci). Metin biçimi: "# " kitap başlığı, "## " bölüm, "### " gün başlığı, boş satır paragraf arası.
 * Kitap ve bölüm başlıkları yeni sayfadan başlar; bölümler sağdaki ayraçlara ve İçindekiler'e düşer.
 */
public final class JournalClient {
    private JournalClient() {}

    public static void open(Net.JournalOpen m) {
        Minecraft mc = Minecraft.getInstance();
        String text = m.kind() == Journal.KIND_PRESET ? loadPreset(mc, m.key()) : m.text();
        mc.setScreen(new BookScreen(text, m.kind() == Journal.KIND_WRITABLE ? m.id() : null, m.editable(), m.signed(), m.title(), m.lectern()));
    }

    private static String loadPreset(Minecraft mc, String key) {
        try {
            Optional<Resource> res = mc.getResourceManager().getResource(new ResourceLocation(KesifBirligi.MODID, "books/" + key + ".md"));
            if (res.isEmpty()) return "# Kitap bulunamadı";
            try (BufferedReader r = res.get().openAsReader()) {
                return r.lines().collect(Collectors.joining("\n"));
            }
        } catch (Exception e) {
            return "# Kitap okunamadı";
        }
    }

    // ---------- Düzen (sayfalara bölme) ----------

    record Line(FormattedCharSequence seq, float scale, int color, int height) {}

    record Toc(int level, String title, int page) {}

    static final class Layout {
        final List<List<Line>> pages = new ArrayList<>();
        final List<Toc> toc = new ArrayList<>();
        final List<Toc> chapters = new ArrayList<>();

        Layout(Font font, String text, int width, int height) {
            List<Line> page = new ArrayList<>();
            int used = 0;
            String[] raw = text.replace("\r", "").split("\n");
            boolean gap = false;
            for (String rawLine : raw) {
                String line = rawLine.strip();
                if (line.isEmpty()) {
                    gap = true;
                    continue;
                }
                int level = line.startsWith("### ") ? 3 : line.startsWith("## ") ? 2 : line.startsWith("# ") ? 1 : 0;
                String body = level == 0 ? line : line.substring(level + 1).strip();
                float scale = level == 1 ? 1.5F : level == 2 ? 1.2F : 1.0F;
                int color = level == 1 ? 0x6E1E14 : level == 2 ? 0x3A2A1C : level == 3 ? 0x5A3A22 : 0x2D2319;
                Style style = level > 0 ? Style.EMPTY.withBold(true) : Style.EMPTY;
                int before = level == 0 ? (gap ? 5 : 0) : (level == 3 ? 8 : 4);
                gap = false;
                // Kitap ve bölüm başlığı yeni sayfadan
                if ((level == 1 || level == 2) && !page.isEmpty()) {
                    pages.add(page);
                    page = new ArrayList<>();
                    used = 0;
                }
                int wrapWidth = (int) (width / scale);
                List<FormattedCharSequence> wrapped = font.split(Component.literal(body).withStyle(style), Math.max(20, wrapWidth));
                int lineH = (int) Math.ceil(10 * scale);
                boolean first = true;
                for (FormattedCharSequence seq : wrapped) {
                    int gapNow = first && !page.isEmpty() ? before : 0;
                    if (used + gapNow + lineH > height && !page.isEmpty()) {
                        pages.add(page);
                        page = new ArrayList<>();
                        used = 0;
                        gapNow = 0;
                    }
                    if (first && level > 0) {
                        Toc t = new Toc(level, body, pages.size());
                        toc.add(t);
                        if (level == 2) chapters.add(t);
                    }
                    page.add(new Line(seq, scale, color, gapNow + lineH));
                    used += gapNow + lineH;
                    first = false;
                }
                if (level > 0) {
                    used += 3;
                    page.add(new Line(FormattedCharSequence.EMPTY, 1.0F, 0, 3));
                }
            }
            if (!page.isEmpty() || pages.isEmpty()) pages.add(page);
        }
    }

    // ---------- Okuma ekranı ----------

    static final class BookScreen extends Screen {
        private static final int[] TAB_COLORS = {0xAA2828, 0x285AA0, 0x3C823C, 0xB48C28, 0x7A3C9A, 0x2A8A8A, 0xB45A28, 0x5A5A5A};
        private String text;
        private final UUID id;
        private final boolean editable;
        private final boolean signed;
        private final String title;
        private final BlockPos lectern;
        private Layout layout;
        private int spread;
        private boolean showToc;
        private int tocScroll;
        private int bx, by, bw, bh, pageW, pageH, pad;

        BookScreen(String text, UUID id, boolean editable, boolean signed, String title, BlockPos lectern) {
            super(Component.literal(title == null || title.isEmpty() ? "Günlük" : title));
            this.text = text == null ? "" : text;
            this.id = id;
            this.editable = editable;
            this.signed = signed;
            this.title = title;
            this.lectern = lectern;
        }

        void setText(String text) {
            this.text = text;
            this.layout = null;
        }

        @Override
        protected void init() {
            int tabW = 46;
            bw = Math.min(width - tabW * 2 - 10, 460);
            bh = Math.min(height - 46, 280);
            bx = (width - bw) / 2;
            by = 10;
            pad = 12;
            pageW = (bw - 24) / 2 - pad * 2;
            pageH = bh - 24 - pad * 2 - 12;
            layout = new Layout(font, text, pageW, pageH);
            spread = Math.min(spread, Math.max(0, (layout.pages.size() - 1) / 2));
            int y = by + bh + 6;
            addRenderableWidget(Button.builder(Component.literal("İçindekiler"), b -> {
                showToc = !showToc;
                tocScroll = 0;
            }).bounds(bx, y, 80, 20).build());
            addRenderableWidget(Button.builder(Component.literal("◀"), b -> turn(-1)).bounds(width / 2 - 90, y, 24, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), b -> turn(1)).bounds(width / 2 + 66, y, 24, 20).build());
            int rx = bx + bw;
            if (editable && id != null) {
                rx -= 70;
                addRenderableWidget(Button.builder(Component.literal("Düzenle"), b -> minecraft.setScreen(new EditScreen(this, id, text)))
                        .bounds(rx, y, 70, 20).build());
                rx -= 64;
                addRenderableWidget(Button.builder(Component.literal("İmzala"), b -> minecraft.setScreen(new SignScreen(this, id)))
                        .bounds(rx, y, 60, 20).build());
            } else if (lectern != null) {
                rx -= 84;
                addRenderableWidget(Button.builder(Component.literal("Kitabı al"), b -> {
                    Net.CHANNEL.sendToServer(new Net.JournalTake(lectern));
                    onClose();
                }).bounds(rx, y, 80, 20).build());
            }
        }

        private void turn(int dir) {
            if (showToc) return;
            int max = Math.max(0, (layout.pages.size() - 1) / 2);
            int next = Math.max(0, Math.min(max, spread + dir));
            if (next != spread) {
                spread = next;
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
            }
        }

        private void goPage(int page) {
            spread = page / 2;
            showToc = false;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            renderBackground(g);
            if (layout == null) layout = new Layout(font, text, pageW, pageH);
            // Kapak
            g.fill(bx - 4, by - 4, bx + bw + 4, by + bh + 4, 0xFF2A160C);
            g.fill(bx, by, bx + bw, by + bh, 0xFF6E3A1E);
            // Sayfalar
            int lx = bx + 12, rx = bx + bw / 2 + 2, py = by + 12, pw = bw / 2 - 14, ph = bh - 24;
            g.fill(lx, py, lx + pw, py + ph, 0xFFF3E8CD);
            g.fill(rx, py, rx + pw, py + ph, 0xFFF3E8CD);
            g.fill(lx + pw, py, rx, py + ph, 0xFF9C8C69);
            // Ayraçlar (bölümler)
            int tabY = by + 14;
            for (int i = 0; i < layout.chapters.size() && tabY + 18 < by + bh; i++, tabY += 22) {
                int c = 0xFF000000 | TAB_COLORS[i % TAB_COLORS.length];
                boolean hover = mouseX >= bx + bw && mouseX < bx + bw + 42 && mouseY >= tabY && mouseY < tabY + 18;
                g.fill(bx + bw - 2, tabY, bx + bw + (hover ? 44 : 40), tabY + 18, c);
                g.drawString(font, "Bölüm " + (i + 1), bx + bw + 3, tabY + 5, 0xFFF8F0E0, false);
            }
            if (showToc) {
                renderToc(g, lx, py, pw, ph, rx, mouseX, mouseY);
            } else {
                renderPage(g, spread * 2, lx + pad, py + pad);
                renderPage(g, spread * 2 + 1, rx + pad, py + pad);
                g.drawString(font, String.valueOf(spread * 2 + 1), lx + pw / 2 - 3, py + ph - 12, 0xFF8C7A5A, false);
                if (spread * 2 + 1 < layout.pages.size()) {
                    g.drawString(font, String.valueOf(spread * 2 + 2), rx + pw / 2 - 3, py + ph - 12, 0xFF8C7A5A, false);
                }
            }
            String counter = showToc ? "İçindekiler" : "Sayfa " + (spread * 2 + 1) + "-" + Math.min(layout.pages.size(), spread * 2 + 2) + " / " + layout.pages.size();
            g.drawCenteredString(font, counter, width / 2, by + bh + 12, 0xFFFFFF);
            super.render(g, mouseX, mouseY, partial);
        }

        private void renderPage(GuiGraphics g, int index, int x, int y) {
            if (index < 0 || index >= layout.pages.size()) return;
            int cy = y;
            for (Line line : layout.pages.get(index)) {
                cy += line.height() - (int) Math.ceil(10 * line.scale());
                if (line.seq() != FormattedCharSequence.EMPTY) {
                    g.pose().pushPose();
                    g.pose().translate(x, cy, 0);
                    g.pose().scale(line.scale(), line.scale(), 1.0F);
                    g.drawString(font, line.seq(), 0, 0, 0xFF000000 | line.color(), false);
                    g.pose().popPose();
                }
                cy += (int) Math.ceil(10 * line.scale());
            }
        }

        private int tocRows(int ph) {
            return (ph - 2 * pad) / 11;
        }

        private void renderToc(GuiGraphics g, int lx, int py, int pw, int ph, int rx, int mouseX, int mouseY) {
            int rows = tocRows(ph);
            for (int i = 0; i < rows * 2; i++) {
                int idx = tocScroll + i;
                if (idx >= layout.toc.size()) break;
                Toc t = layout.toc.get(idx);
                int x = (i < rows ? lx : rx) + pad + (t.level() - 1) * 8;
                int y = py + pad + (i % rows) * 11;
                boolean hover = mouseX >= x && mouseX < (i < rows ? lx : rx) + pw - pad && mouseY >= y && mouseY < y + 10;
                String label = font.plainSubstrByWidth(t.title(), pw - pad * 2 - (t.level() - 1) * 8 - 18);
                int color = hover ? 0xFFAA2828 : t.level() == 3 ? 0xFF5A4632 : 0xFF2D2319;
                g.drawString(font, Component.literal(label).withStyle(t.level() < 3 ? ChatFormatting.BOLD : ChatFormatting.RESET), x, y, color, false);
                String num = String.valueOf(t.page() + 1);
                g.drawString(font, num, (i < rows ? lx : rx) + pw - pad - font.width(num), y, 0xFF8C7A5A, false);
            }
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button == 0 && layout != null) {
                int tabY = by + 14;
                for (int i = 0; i < layout.chapters.size() && tabY + 18 < by + bh; i++, tabY += 22) {
                    if (mx >= bx + bw && mx < bx + bw + 44 && my >= tabY && my < tabY + 18) {
                        goPage(layout.chapters.get(i).page());
                        return true;
                    }
                }
                if (showToc) {
                    int lx = bx + 12, rx = bx + bw / 2 + 2, py = by + 12, pw = bw / 2 - 14, ph = bh - 24;
                    int rows = tocRows(ph);
                    for (int i = 0; i < rows * 2; i++) {
                        int idx = tocScroll + i;
                        if (idx >= layout.toc.size()) break;
                        int x0 = (i < rows ? lx : rx) + pad, y = py + pad + (i % rows) * 11;
                        if (mx >= x0 && mx < x0 + pw - pad && my >= y && my < y + 10) {
                            goPage(layout.toc.get(idx).page());
                            return true;
                        }
                    }
                }
            }
            return super.mouseClicked(mx, my, button);
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double delta) {
            if (showToc) {
                int rows = tocRows(bh - 24);
                int max = Math.max(0, layout.toc.size() - rows * 2);
                tocScroll = (int) Math.max(0, Math.min(max, tocScroll - Math.signum(delta) * rows));
            } else {
                turn(delta > 0 ? -1 : 1);
            }
            return true;
        }

        @Override
        public boolean keyPressed(int key, int scan, int mods) {
            if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_PAGE_UP) {
                turn(-1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_PAGE_DOWN) {
                turn(1);
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    // ---------- Yazma ekranı ----------

    static final class EditScreen extends Screen {
        private final BookScreen parent;
        private final UUID id;
        private final String initial;
        private MultiLineEditBox box;

        EditScreen(BookScreen parent, UUID id, String text) {
            super(Component.literal("Günlüğü düzenle"));
            this.parent = parent;
            this.id = id;
            this.initial = text;
        }

        @Override
        protected void init() {
            int w = Math.min(width - 40, 460), h = height - 80;
            int x = (width - w) / 2;
            String value = box != null ? box.getValue() : initial;
            box = new MultiLineEditBox(font, x, 28, w, h, Component.literal("Yazmaya başla..."), Component.literal("Günlük"));
            box.setCharacterLimit(Journal.MAX_TEXT);
            box.setValue(value);
            addRenderableWidget(box);
            setInitialFocus(box);
            int y = height - 44;
            addRenderableWidget(Button.builder(Component.literal("Kaydet"), b -> save()).bounds(width / 2 - 104, y, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Vazgeç"), b -> minecraft.setScreen(parent)).bounds(width / 2 + 4, y, 100, 20).build());
        }

        private void save() {
            String text = box.getValue();
            if (text.length() > Journal.MAX_TEXT) text = text.substring(0, Journal.MAX_TEXT);
            int total = Math.max(1, (text.length() + Journal.CHUNK - 1) / Journal.CHUNK);
            for (int i = 0; i < total; i++) {
                int a = i * Journal.CHUNK, b = Math.min(text.length(), a + Journal.CHUNK);
                Net.CHANNEL.sendToServer(new Net.JournalSave(id, i, total, text.substring(a, b)));
            }
            parent.setText(text);
            minecraft.setScreen(parent);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            renderBackground(g);
            g.drawCenteredString(font, "# Kitap başlığı   ## Bölüm   ### Gün başlığı   (boş satır = yeni paragraf)", width / 2, 12, 0xC8C8C8);
            super.render(g, mouseX, mouseY, partial);
        }

        @Override
        public void onClose() {
            minecraft.setScreen(parent);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    // ---------- İmzalama ekranı ----------

    static final class SignScreen extends Screen {
        private final BookScreen parent;
        private final UUID id;
        private EditBox name;

        SignScreen(BookScreen parent, UUID id) {
            super(Component.literal("Günlüğü imzala"));
            this.parent = parent;
            this.id = id;
        }

        @Override
        protected void init() {
            name = new EditBox(font, width / 2 - 100, height / 2 - 10, 200, 20, Component.literal("Başlık"));
            name.setMaxLength(50);
            addRenderableWidget(name);
            setInitialFocus(name);
            addRenderableWidget(Button.builder(Component.literal("İmzala ve kilitle"), b -> {
                String t = name.getValue().strip();
                if (t.isEmpty()) return;
                Net.CHANNEL.sendToServer(new Net.JournalSign(id, t));
                minecraft.setScreen(null);
            }).bounds(width / 2 - 104, height / 2 + 20, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Vazgeç"), b -> minecraft.setScreen(parent))
                    .bounds(width / 2 + 4, height / 2 + 20, 100, 20).build());
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            renderBackground(g);
            g.drawCenteredString(font, "Günlüğün başlığını yaz", width / 2, height / 2 - 40, 0xFFFFFF);
            g.drawCenteredString(font, "İmzalanınca kilitlenir, kimse düzenleyemez.", width / 2, height / 2 - 26, 0xAAAAAA);
            super.render(g, mouseX, mouseY, partial);
        }

        @Override
        public void onClose() {
            minecraft.setScreen(parent);
        }
    }
}
