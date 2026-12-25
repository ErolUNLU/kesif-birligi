package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * İstemci: yetenek yerleşimi, 0 tuşuyla sayfa (1/2), K ile yetenek ekranı. Titan ekranındaki yetenek barı yerleşime göre
 * yeniden dizilir (bedenin kendi yetenekleri kendi simgesi ve bekleme süresiyle, diğer güçlerinkiler katalogdaki simgeyle).
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public final class AbilityLoadoutClient {
    @Nullable
    private static int[] slots;
    private static int[] powers = new int[0];
    private static int form;
    private static int page;
    /** Dönüşülecek bedenin gücü (-1 yok) ve uyanmış Kurucu'nun beden seçebilmesi. */
    private static int body = -1;
    private static boolean bodySelect;
    private static boolean involuntary = true;
    /** Başka gücün yetenekleri: ref -> {kalan, toplam, açık}. */
    private static final java.util.Map<Integer, int[]> CROSS = new java.util.HashMap<>();

    public static void crossHud(int[] data) {
        CROSS.clear();
        for (int i = 0; i + 3 < data.length; i += 4) CROSS.put(data[i], new int[]{data[i + 1], data[i + 2], data[i + 3]});
    }

    /** İkinci sayfada kullanılabilecek bir şey var mı (tek güçte 0 tuşu boşa geçmesin). */
    public static boolean hasSecondPage() {
        if (powers.length > 1) return true;
        if (slots != null) for (int i = 9; i < 18; i++) if (slots[i] != 0) return true;
        return false;
    }

    /** O sayfadaki ilk gücün simgesi için güç (sayfa göstergesi). */
    @Nullable
    public static TitanPowers.Power pagePower(int p) {
        if (slots == null) return p == 0 && body >= 0 ? powerAt(body) : null;
        for (int i = p * 9; i < p * 9 + 9; i++) {
            TitanPowers.Power pw = AbilityCatalog.power(slots[i]);
            if (pw != null) return pw;
        }
        return null;
    }

    private AbilityLoadoutClient() {
    }

    public static void sync(Net.LoadoutSync m) {
        int[] old = slots;
        slots = m.slots().length == AbilityLoadout.SLOTS ? m.slots() : null;
        powers = m.powers();
        form = m.kurucuForm();
        body = m.body();
        bodySelect = m.bodySelect();
        involuntary = m.involuntary();
        // Yerleşim değiştiyse ekran yenilenir; sadece beden değiştiyse yapılan düzenleme kaybolmaz
        if (Minecraft.getInstance().screen instanceof AbilityScreen screen) {
            if (!java.util.Arrays.equals(old, slots)) screen.reload();
            screen.rebuild();
        }
    }

    public static int page() {
        return page;
    }

    private static ResourceLocation icon(String name) {
        return new ResourceLocation(KesifBirligi.MODID, "textures/gui/shifter/" + name + ".png");
    }

    @Nullable
    private static TitanPowers.Power powerAt(int i) {
        TitanPowers.Power[] all = TitanPowers.Power.values();
        return i >= 0 && i < all.length ? all[i] : null;
    }

    /** Bu fiziksel tuş (0-8) şu anki sayfada bedenin kendi yeteneği olan slot'u mu çalıştırıyor. */
    public static boolean isBodySlot(ShifterTitan t, int key, int bodySlot) {
        if (slots == null) return page == 0 && key + 1 == bodySlot;
        int ref = slots[page * 9 + key];
        return AbilityCatalog.power(ref) == AbilityCatalog.bodyOf(t) && AbilityCatalog.slot(ref) == bodySlot;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        while (ClientSetup.ABILITY_PAGE.consumeClick()) {
            if (powers.length == 0) continue;
            if (page == 0 && !hasSecondPage()) {
                mc.player.displayClientMessage(Component.literal("§7İkinci gücün yok, 2. sayfa boş."), true);
                continue;
            }
            page = 1 - page;
            mc.player.displayClientMessage(Component.literal("§6⚡ Yetenek sayfası " + (page + 1)), true);
        }
        while (ClientSetup.ABILITY_SCREEN.consumeClick()) {
            if (mc.screen != null) continue;
            if (powers.length == 0) {
                mc.player.displayClientMessage(Component.literal("§c✖ Titan gücün yok."), true);
                continue;
            }
            mc.setScreen(new AbilityScreen());
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        slots = null;
        powers = new int[0];
        page = 0;
        CROSS.clear();
        body = -1;
        bodySelect = false;
    }

    /** Ekrandaki bar: bedenin dizileri yerleşime göre yeniden dizilir. */
    public record Bar(ResourceLocation[] icons, String[] labels, boolean[] locked, int[] remaining, int[] total, int active) {}

    public static Bar remap(ShifterTitan t, int active, ResourceLocation[] icons, @Nullable String[] labels, @Nullable boolean[] locked,
                            int[] remaining, int[] total) {
        ResourceLocation[] oi = new ResourceLocation[9];
        String[] ol = new String[9];
        boolean[] ok = new boolean[9];
        int[] or = new int[9], ot = new int[9];
        int oa = -1;
        TitanPowers.Power body = AbilityCatalog.bodyOf(t);
        for (int i = 0; i < 9; i++) {
            int ref = slots == null ? (page == 0 && body != null ? AbilityCatalog.ref(body, i + 1) : 0) : slots[page * 9 + i];
            if (ref == AbilityCatalog.CRYSTAL) {
                // Genel: Kristal Uyku (bütün titanlarda)
                oi[i] = icon(AbilityCatalog.CRYSTAL_INFO.icon());
                continue;
            }
            if (ref == AbilityCatalog.FORTRESS) {
                oi[i] = icon(AbilityCatalog.FORTRESS_INFO.icon());
                ok[i] = !(t instanceof KurucuDevTitan);
                continue;
            }
            TitanPowers.Power pw = AbilityCatalog.power(ref);
            if (pw == null || AbilityCatalog.get(pw, AbilityCatalog.slot(ref), form) == null) continue;
            int s = AbilityCatalog.slot(ref) - 1;
            if (pw == body) {
                oi[i] = s < icons.length ? icons[s] : null;
                ol[i] = labels != null && s < labels.length ? labels[s] : null;
                ok[i] = locked != null && s < locked.length && locked[s];
                or[i] = s < remaining.length ? remaining[s] : 0;
                ot[i] = s < total.length ? total[s] : 0;
                if (active == s) oa = i;
                continue;
            }
            AbilityCatalog.Info info = AbilityCatalog.get(pw, s + 1, form);
            if (info == null) continue;
            oi[i] = info.icon() != null ? icon(info.icon()) : null;
            ol[i] = info.label() != null ? info.label() : info.icon() == null ? info.name() : null;
            ok[i] = !info.cross() || (info.royal() && !KurucuClient.royal());
            int[] c = CROSS.get(ref);
            if (c != null && !ok[i]) {
                or[i] = c[0];
                ot[i] = c[1];
                if (c[2] != 0 && oa < 0) oa = i;
            }
        }
        return new Bar(oi, ol, ok, or, ot, oa);
    }

    // ---------- Yetenek ekranı ----------

    /** Spring DAoT'taki gibi: bütün güçlerin yetenekleri, iki sayfa 9'ar yuva. Tıkla al, yuvaya tıkla koy; sağ tık boşaltır. */
    static class AbilityScreen extends Screen {
        private static final int SLOT = 22, STEP = 24;
        private int[] edit = new int[AbilityLoadout.SLOTS];
        private int held, scroll, maxScroll;
        private final List<int[]> entries = new ArrayList<>(); // {ref, x, y}

        AbilityScreen() {
            super(Component.literal("Yetenekler"));
            reload();
        }

        void reload() {
            edit = slots != null ? slots.clone() : new int[AbilityLoadout.SLOTS];
            held = 0;
        }

        void rebuild() {
            if (minecraft != null) init(minecraft, width, height);
        }

        private int barX() {
            return width / 2 - (9 * STEP) / 2;
        }

        /** Sayfaların başladığı yer (beden seçimi varsa onun altında). */
        private int top0() {
            return bodySelect ? 74 : 52;
        }

        private int listTop() {
            return top0() + 76;
        }

        private int listBottom() {
            return height - 34;
        }

        @Override
        protected void init() {
            int y = height - 28;
            addRenderableWidget(Button.builder(Component.literal("Kaydet"), b -> {
                Net.CHANNEL.sendToServer(new Net.LoadoutSet(edit.clone()));
                onClose();
            }).bounds(width / 2 - 154, y, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Sıfırla"), b -> Net.CHANNEL.sendToServer(new Net.LoadoutSet(new int[0])))
                    .bounds(width / 2 - 50, y, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Kapat"), b -> onClose()).bounds(width / 2 + 54, y, 100, 20).build());
            if (powers.length > 0) {
                // Gücünü yiyerek devretmek isteyen istemsiz dönüşümü kapatabilir
                Button inv = Button.builder(Component.literal(involuntary ? "§aİstemsiz Dönüşüm: Açık" : "§cİstemsiz Dönüşüm: Kapalı"),
                        b -> Net.CHANNEL.sendToServer(new Net.InvoluntaryToggle())).bounds(width - 150, 8, 142, 18).build();
                inv.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                        "Açıkken ölümcül hasar alınca (dayanıklılığın yetiyorsa) kendiliğinden titana dönüşürsün.\n"
                                + "Kapalıyken ölümcül hasarda titana dönüşmezsin. Gücünü bir başkasına yiyerek almasına izin vermek istiyorsan kapat.")));
                addRenderableWidget(inv);
            }
            if (bodySelect) {
                // Uyanmış Kurucu: dönüşeceği titan (Kurucu Titan'ın Eren mi Ymir mi olacağı varyant komutundan)
                List<TitanPowers.Power> choices = AbilityLoadout.BODY_CHOICES;
                int w = 76, total = choices.size() * (w + 4) - 4, x = width / 2 - total / 2;
                for (TitanPowers.Power pw : choices) {
                    boolean on = pw.ordinal() == body;
                    String label = pw == TitanPowers.Power.KURUCU ? "Kurucu Titan" : pw.label.replace(" Titanı", "").replace(" Titan", "");
                    Button b = Button.builder(Component.literal((on ? "§6" : "§f") + label), btn -> Net.CHANNEL.sendToServer(new Net.KurucuBody(pw.ordinal())))
                            .bounds(x, 42, w, 18).build();
                    b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Dönüşeceğin titan")));
                    b.active = !on;
                    addRenderableWidget(b);
                    x += w + 4;
                }
            }
        }

        @Nullable
        private TitanPowers.Power body() {
            if (body >= 0) return powerAt(body);
            for (int i : powers) {
                TitanPowers.Power p = powerAt(i);
                if (p != null && Titans.hasBody(p)) return p;
            }
            return null;
        }

        /** Kristal Kale: Kurucu gücü, kraliyet kanı, Eren bedeni. */
        private boolean fortressAvailable() {
            boolean kurucu = false;
            for (int i : powers) if (i == TitanPowers.Power.KURUCU.ordinal()) kurucu = true;
            return kurucu && KurucuClient.royal() && form == AbilityCatalog.FORM_EREN;
        }

        private boolean usable(int ref) {
            if (ref == AbilityCatalog.CRYSTAL) return true;
            if (ref == AbilityCatalog.FORTRESS) return fortressAvailable();
            TitanPowers.Power pw = AbilityCatalog.power(ref);
            if (pw == null) return false;
            AbilityCatalog.Info info = AbilityCatalog.get(pw, AbilityCatalog.slot(ref), form);
            if (info == null) return false;
            if (info.royal() && !KurucuClient.royal()) return false;
            return pw == body() || info.cross();
        }

        private void drawAbility(GuiGraphics g, int ref, int x, int y, boolean highlight) {
            g.fill(x, y, x + SLOT, y + SLOT, highlight ? 0xFF2E7D4F : 0xFF202020);
            g.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, highlight ? 0xFF3E9D6F : 0xFF3A3A3A);
            AbilityCatalog.Info info = AbilityCatalog.info(ref, form);
            if (info == null) return;
            boolean ok = usable(ref);
            g.setColor(ok ? 1.0F : 0.4F, ok ? 1.0F : 0.4F, ok ? 1.0F : 0.4F, 1.0F);
            if (info.icon() != null) {
                g.blit(icon(info.icon()), x + 3, y + 3, 16, 16, 0.0F, 0.0F, 32, 32, 32, 32);
            } else {
                String text = info.label() != null ? info.label() : info.name();
                float scale = Math.min(0.65F, 18.0F / Math.max(1, font.width(text)));
                g.pose().pushPose();
                g.pose().translate(x + (SLOT - font.width(text) * scale) / 2.0F, y + (SLOT - 9.0F * scale) / 2.0F, 0.0F);
                g.pose().scale(scale, scale, 1.0F);
                g.drawString(font, text, 0, 0, 0xFFFFFF, true);
                g.pose().popPose();
            }
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            renderBackground(g);
            g.drawCenteredString(font, "§6§l⚡ Yetenekler", width / 2, 8, 0xFFFFFF);
            g.drawCenteredString(font, "§7Yeteneğe tıkla, sonra yuvaya tıkla. Sağ tık yuvayı boşaltır.", width / 2, 19, 0xFFFFFF);
            g.drawCenteredString(font, "§7Oyunda sayfalar arasında 0 tuşuyla geçersin.", width / 2, 29, 0xFFFFFF);
            String hover = null;
            int bx = barX();
            for (int pageRow = 0; pageRow < 2; pageRow++) {
                int y = top0() + pageRow * 34;
                g.drawString(font, "§e" + (pageRow + 1) + ". sayfa", bx - 50, y + 7, 0xFFFFFF);
                for (int i = 0; i < 9; i++) {
                    int x = bx + i * STEP;
                    g.drawCenteredString(font, "§7" + (i + 1), x + SLOT / 2, y - 9, 0xFFFFFF);
                    boolean over = mouseX >= x && mouseX < x + SLOT && mouseY >= y && mouseY < y + SLOT;
                    drawAbility(g, edit[pageRow * 9 + i], x, y, over && held != 0);
                    if (over) hover = tooltip(edit[pageRow * 9 + i]);
                }
            }
            // Güçlerin yetenekleri (çok güç varsa fare tekerleğiyle kayar)
            entries.clear();
            int top = listTop(), bottom = listBottom();
            boolean inList = mouseY >= top && mouseY < bottom;
            g.enableScissor(0, top - 1, width, bottom);
            int y = top - scroll;
            TitanPowers.Power body = body();
            for (int i : powers) {
                TitanPowers.Power pw = powerAt(i);
                if (pw == null) continue;
                g.drawString(font, "§6" + pw.label + (pw == body ? " §7(beden)" : ""), bx - 50, y, 0xFFFFFF);
                y += 11;
                int col = 0;
                for (int s = 1; s <= 9; s++) {
                    if (AbilityCatalog.get(pw, s, form) == null) continue;
                    int ref = AbilityCatalog.ref(pw, s);
                    int x = bx + col * STEP;
                    if (y + SLOT > top && y < bottom) entries.add(new int[]{ref, x, y});
                    boolean over = inList && mouseX >= x && mouseX < x + SLOT && mouseY >= y && mouseY < y + SLOT;
                    drawAbility(g, ref, x, y, held == ref);
                    if (over) hover = tooltip(ref);
                    col++;
                }
                y += SLOT + 6;
            }
            // Genel: bütün titanlarda çalışan yetenekler
            g.drawString(font, "§6Genel §7(bütün titanlarda)", bx - 50, y, 0xFFFFFF);
            y += 11;
            if (fortressAvailable()) {
                int ref = AbilityCatalog.FORTRESS, x = bx + STEP;
                if (y + SLOT > top && y < bottom) entries.add(new int[]{ref, x, y});
                boolean over = inList && mouseX >= x && mouseX < x + SLOT && mouseY >= y && mouseY < y + SLOT;
                drawAbility(g, ref, x, y, held == ref);
                if (over) hover = tooltip(ref);
            }
            {
                int ref = AbilityCatalog.CRYSTAL, x = bx;
                if (y + SLOT > top && y < bottom) entries.add(new int[]{ref, x, y});
                boolean over = inList && mouseX >= x && mouseX < x + SLOT && mouseY >= y && mouseY < y + SLOT;
                drawAbility(g, ref, x, y, held == ref);
                if (over) hover = tooltip(ref);
                y += SLOT + 6;
            }
            g.disableScissor();
            maxScroll = Math.max(0, y + scroll - top - (bottom - top));
            scroll = Math.min(scroll, maxScroll);
            if (maxScroll > 0) g.drawString(font, "§8⇅", bx + 9 * STEP + 4, top, 0xFFFFFF);
            super.render(g, mouseX, mouseY, delta);
            if (held != 0) drawAbility(g, held, mouseX - SLOT / 2, mouseY - SLOT / 2, true);
            if (hover != null) g.renderTooltip(font, Component.literal(hover), mouseX, mouseY);
        }

        @Nullable
        private String tooltip(int ref) {
            if (ref == AbilityCatalog.CRYSTAL) return "Genel: Kristal Uyku §7(Zırh İksiri gerekir; Savaş Çekici ve uyanmış Kurucu hariç)";
            if (ref == AbilityCatalog.FORTRESS) return "Kurucu Titanı: Kristal Kale §7(Eren bedeninde, etrafına dev kristal kale)";
            TitanPowers.Power pw = AbilityCatalog.power(ref);
            if (pw == null) return null;
            AbilityCatalog.Info info = AbilityCatalog.get(pw, AbilityCatalog.slot(ref), form);
            if (info == null) return null;
            String extra = info.royal() && !KurucuClient.royal() ? " §c(kraliyet kanı gerekir)"
                    : pw != body() && !info.cross() ? " §c(bu bedende çalışmaz)" : "";
            return pw.label + ": " + info.name() + extra;
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (super.mouseClicked(mx, my, button)) return true;
            int bx = barX();
            for (int pageRow = 0; pageRow < 2; pageRow++) {
                int y = top0() + pageRow * 34;
                for (int i = 0; i < 9; i++) {
                    int x = bx + i * STEP;
                    if (mx < x || mx >= x + SLOT || my < y || my >= y + SLOT) continue;
                    int index = pageRow * 9 + i;
                    if (button == 1) {
                        edit[index] = 0;
                    } else if (held != 0) {
                        int old = edit[index];
                        edit[index] = held;
                        held = old;
                    } else {
                        held = edit[index];
                        edit[index] = 0;
                    }
                    return true;
                }
            }
            for (int[] e : entries) {
                if (my < listTop() || my >= listBottom()) break;
                if (mx >= e[1] && mx < e[1] + SLOT && my >= e[2] && my < e[2] + SLOT) {
                    held = held == e[0] ? 0 : e[0];
                    return true;
                }
            }
            held = 0;
            return false;
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double delta) {
            scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (delta * 20)));
            return true;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
