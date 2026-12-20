package com.kesifbirligi;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * İstemci: Kurucu emir ekranı. İnsan halindeyken emir çarkından açılır; altta emir barı çıkar, 1-5 tuşları emir verir
 * (hotbar değişmez), 9 kapatır. Titanın içindeyken tuşlar yetenek olarak gider (ShifterClient). Titanlar menüsü de burada.
 */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public final class KurucuClient {
    private static boolean open;
    private static int selected, range = 250, flags;
    /** Çağır'ın bekleme süresinin bittiği istemci tiki. */
    private static long summonReadyAt;
    private static long clientTicks;

    private KurucuClient() {
    }

    public static void hud(Net.KurucuHud m) {
        open = m.open();
        selected = m.selected();
        range = m.range();
        flags = m.flags();
        summonReadyAt = clientTicks + m.summonCooldown();
        if ((flags & 1) == 0) PathsVision.disable();
    }

    /** Kurucu Titan gücü var (Yollar görüşü için). */
    public static boolean founder() {
        return (flags & 1) != 0;
    }

    public static boolean royal() {
        return (flags & 2) != 0;
    }

    public static boolean guards() {
        return (flags & 4) != 0;
    }

    public static int summonCooldownLeft() {
        return (int) Math.max(0, summonReadyAt - clientTicks);
    }

    public static boolean open() {
        return open;
    }

    public static int selected() {
        return selected;
    }

    public static int range() {
        return range;
    }

    /** Titanın içinde değil (emir tuşları hotbar yerine Kurucu emri olur). */
    private static boolean humanMode(Minecraft mc) {
        return mc.player != null && !(mc.player.getVehicle() instanceof ShifterTitan t && t.isShifter(mc.player));
    }

    /** Minecraft tuşları işlemeden önce: 1-5 ve 9 tuşlarını emre çevirir. */
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        clientTicks++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            open = false;
            flags = 0;
            return;
        }
        while (ClientSetup.PATHS.consumeClick()) PathsVision.toggle();
        if (!open || mc.screen != null || !humanMode(mc)) return;
        for (int i = 0; i < 9; i++) {
            boolean pressed = drain(ClientSetup.ABILITY_KEYS[i]) | drain(mc.options.keyHotbarSlots[i]);
            if (pressed) Net.CHANNEL.sendToServer(new Net.KurucuCmd(i + 1));
        }
    }

    private static boolean drain(KeyMapping key) {
        boolean pressed = false;
        while (key.consumeClick()) pressed = true;
        return pressed;
    }

    public static void openList(Net.KurucuList m) {
        Minecraft.getInstance().setScreen(new ListScreen(m.entries(), m.range(), m.exclude()));
    }

    /** Kurucu'nun Titanlar menüsü: bütün titanlar; seçilenlere menzil olmadan emir verilir. */
    private static class ListScreen extends Screen {
        private static final int ROW = 26, W = 400, BW = 46;
        private final List<Net.TitanEntry> entries;
        private final int range;
        private final boolean exclude;
        private int scroll;

        ListScreen(List<Net.TitanEntry> entries, int range, boolean exclude) {
            super(Component.literal("Titanlar"));
            this.entries = entries;
            this.range = range;
            this.exclude = exclude;
        }

        private int left() {
            return width / 2 - W / 2;
        }

        private int top() {
            return 52;
        }

        private int visible() {
            return Math.max(1, (height - top() - 28) / ROW);
        }

        @Override
        protected void init() {
            Button clear = Button.builder(Component.literal("Seçimi kaldır"), b -> Net.CHANNEL.sendToServer(new Net.KurucuAction(-1, 0)))
                    .bounds(width / 2 + W / 2 - 90, 24, 90, 18).build();
            clear.active = entries.stream().anyMatch(Net.TitanEntry::selected);
            addRenderableWidget(clear);
            // Mod: sadece seçililere ya da seçilenler hariç menzildekilere
            addRenderableWidget(Button.builder(Component.literal(exclude ? "§cMod: Seçililer hariç" : "§aMod: Sadece seçililer"),
                    b -> Net.CHANNEL.sendToServer(new Net.KurucuAction(-3, 0))).bounds(left(), height - 22, 150, 18).build());
            // Yok et: emrindeki saf titanlar buhar olup kaybolur
            addRenderableWidget(Button.builder(Component.literal("§cEmrindekileri yok et"), b -> {
                Net.CHANNEL.sendToServer(new Net.KurucuAction(-2, 0));
                onClose();
            }).bounds(width / 2 + W / 2 - 90 - 4 - 120, 24, 120, 18).build());
        }

        private int buttonX() {
            return left() + W - BW - 2;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            renderBackground(g);
            long count = entries.stream().filter(Net.TitanEntry::selected).count();
            g.drawString(font, "§6§l✦ Titanlar §8(" + entries.size() + ")", left(), 22, 0xFFFFFF);
            g.drawString(font, count == 0 ? "§7Seçim yok: emirler " + range + " blok içindeki bütün titanlara gider."
                    : exclude ? "§7Emirler " + range + " blok içindeki titanlara gider, seçtiğin " + count + " titan hariç."
                    : "§7Emirler sadece seçtiğin " + count + " titana gider, menzil yok.", left(), 34, 0xFFFFFF);
            if (entries.isEmpty()) g.drawCenteredString(font, "§8Hiç titan yok.", width / 2, height / 2, 0xFFFFFF);
            int x = left(), y = top();
            for (int i = scroll; i < entries.size() && i < scroll + visible(); i++) {
                Net.TitanEntry e = entries.get(i);
                g.fill(x, y, x + W, y + ROW - 2, e.selected() ? (exclude ? 0xA05A3030 : 0xA0305A30) : 0x80101010);
                boolean shifter = (e.flags() & 1) != 0;
                String name = e.name().isEmpty() ? "§f" + e.kind()
                        : shifter ? "§e" + e.kind() + " §8(§f" + e.name() + "§8)" : "§e" + e.name() + " §8(" + e.kind() + ")";
                g.drawString(font, (e.selected() ? "§a◎ " : "") + name, x + 6, y + 3, 0xFFFFFF);
                String where = e.here() ? e.x() + " " + e.y() + " " + e.z() : e.dim() + " • " + e.x() + " " + e.z();
                g.drawString(font, e.state() + " §8• §7" + where, x + 6, y + 13, 0xFFFFFF);
                int bx = buttonX(), by = y + 3;
                boolean hover = mouseX >= bx && mouseX < bx + BW && mouseY >= by && mouseY < by + 18;
                g.fill(bx, by, bx + BW, by + 18, e.selected() ? (exclude ? 0xFF7D2E2E : 0xFF2E7D4F) : hover ? 0xFF505050 : 0xFF353535);
                g.drawCenteredString(font, e.selected() ? (exclude ? "§fHariç" : "§fSeçili") : "§fSeç", bx + BW / 2, by + 5, 0xFFFFFF);
                y += ROW;
            }
            super.render(g, mouseX, mouseY, delta);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (super.mouseClicked(mx, my, button)) return true;
            int y = top();
            for (int i = scroll; i < entries.size() && i < scroll + visible(); i++) {
                int bx = buttonX(), by = y + 3;
                if (mx >= bx && mx < bx + BW && my >= by && my < by + 18) {
                    Net.CHANNEL.sendToServer(new Net.KurucuAction(entries.get(i).id(), 0));
                    return true;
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
