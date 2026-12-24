package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Ymir'in Konağı (istemci): DAoT'taki ortam sesi, (0, 64, 200)'deki ışık ağacı ve toz efektleri (AAA Particles) ve Konak ekranı. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public final class PathsClient {
    private static int ambientTicks;

    private PathsClient() {
    }

    private static boolean pathsShown, wasInside;
    private static int dustTicks;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || level.dimension() != Paths.PATHS) {
            ambientTicks = 0;
            if (wasInside) {
                // DAoT: konaktan çıkınca ağaç efekti durur
                AaaFx.stopNamed("paths", "paths_effect_emitter");
                wasInside = false;
                pathsShown = false;
            }
            return;
        }
        wasInside = true;
        if (ambientTicks-- <= 0) {
            // DAoT: nether çölü döngüsü, yarım ses, 0.3 perde, 10 saniyede bir
            ambientTicks = 200;
            SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("minecraft", "ambient.nether_wastes.loop"));
            if (sound != null) mc.player.playSound(sound, 0.5F, 0.3F);
        }
        if (!pathsShown) {
            // DAoT PathsAmbientParticleHandler: (0, 64, 200)'deki ışık ağacı efekti
            pathsShown = true;
            AaaFx.playNamed(level, "paths", "paths_effect_emitter", 0.0, 64.0, 200.0, 1.0F);
        }
        if (++dustTicks >= 40) {
            // DAoT: 2 saniyede bir oyuncunun çevresinde süzülen toz
            dustTicks = 0;
            RandomSource r = level.getRandom();
            AaaFx.play(level, "dustambient", mc.player.getX() + (r.nextDouble() - 0.5) * 32.0, mc.player.getY() + (r.nextDouble() - 0.5) * 6.0,
                    mc.player.getZ() + (r.nextDouble() - 0.5) * 32.0, 0.5F + r.nextFloat());
        }
    }

    public static void openList(Net.PathsList m) {
        Minecraft mc = Minecraft.getInstance();
        // Açık ekran varsa seçimler korunarak yenilenir
        if (mc.screen instanceof KonakScreen open) {
            open.update(m);
            return;
        }
        mc.setScreen(new KonakScreen(m));
    }

    /**
     * Ymir'in Konağı ekranı: üstte Gir/Çık, Herkesi Götür ve (seçim varsa) Seçilileri Götür; altta oyuncular, her birinin
     * yanında Seç ve Götür. Seçerek götürülenler konakta yürüyüp konuşabilir; herkesi götürülenler donmuş gelir.
     */
    private static class KonakScreen extends Screen {
        private static final int ROW = 22, TOP = 62;
        private List<Net.PathsEntry> entries;
        private boolean inside;
        private final Set<UUID> picked = new HashSet<>();
        private int scroll;

        KonakScreen(Net.PathsList m) {
            super(Component.literal("Ymir'in Konağı"));
            this.entries = m.entries();
            this.inside = m.inside();
        }

        void update(Net.PathsList m) {
            entries = m.entries();
            inside = m.inside();
            Set<UUID> ids = new HashSet<>();
            for (Net.PathsEntry e : entries) ids.add(e.id());
            picked.retainAll(ids);
            scroll = Math.max(0, Math.min(scroll, Math.max(0, entries.size() - visible())));
            rebuild();
        }

        private int w() {
            return Math.min(340, width - 20);
        }

        private int left() {
            return width / 2 - w() / 2;
        }

        private int visible() {
            return Math.max(1, (height - TOP - 30) / ROW);
        }

        private void rebuild() {
            clearWidgets();
            init();
        }

        @Override
        protected void init() {
            int l = left(), w = w();
            int bw = (w - 8) / 3;
            addRenderableWidget(Button.builder(Component.literal(inside ? "§6Konaktan Çık" : "§6Konağa Gir"), b -> {
                Net.CHANNEL.sendToServer(new Net.PathsAction(0));
                onClose();
            }).bounds(l, 30, bw, 20).build());
            addRenderableWidget(Button.builder(Component.literal("§6Herkesi Götür"), b -> Net.CHANNEL.sendToServer(new Net.PathsAction(1)))
                    .bounds(l + bw + 4, 30, bw, 20).build());
            if (!picked.isEmpty()) {
                addRenderableWidget(Button.builder(Component.literal("§aSeçilileri Götür (" + picked.size() + ")"), b -> {
                    Net.CHANNEL.sendToServer(new Net.PathsBring(new ArrayList<>(picked)));
                    picked.clear();
                    rebuild();
                }).bounds(l + 2 * (bw + 4), 30, w - 2 * (bw + 4), 20).build());
            }
            int y = TOP;
            for (int i = scroll; i < entries.size() && i < scroll + visible(); i++) {
                Net.PathsEntry e = entries.get(i);
                boolean on = picked.contains(e.id());
                addRenderableWidget(Button.builder(Component.literal(on ? "§aSeçili" : "Seç"), b -> {
                    if (!picked.remove(e.id())) picked.add(e.id());
                    rebuild();
                }).bounds(l + w - 108, y + 1, 52, 18).build());
                addRenderableWidget(Button.builder(Component.literal("Götür"), b -> Net.CHANNEL.sendToServer(new Net.PathsBring(List.of(e.id()))))
                        .bounds(l + w - 54, y + 1, 52, 18).build());
                y += ROW;
            }
            addRenderableWidget(Button.builder(Component.literal("Kapat"), b -> onClose()).bounds(width / 2 - 50, height - 24, 100, 20).build());
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            renderBackground(g);
            int l = left(), w = w();
            g.drawCenteredString(font, "§6§l☀ Ymir'in Konağı", width / 2, 10, 0xFFFFFF);
            g.drawString(font, "§7Seçtiklerin serbest gelir, herkesi götürürsen donmuş gelirler.", l, 53 - 1, 0xFFFFFF);
            if (entries.isEmpty()) g.drawCenteredString(font, "§8Sunucuda başka oyuncu yok.", width / 2, TOP + 10, 0xFFFFFF);
            int y = TOP;
            int textMax = w - 116;
            for (int i = scroll; i < entries.size() && i < scroll + visible(); i++) {
                Net.PathsEntry e = entries.get(i);
                boolean on = picked.contains(e.id());
                g.fill(l, y, l + w, y + ROW - 2, on ? 0xA0305A30 : 0x80101010);
                String state = e.allowed() ? " §a(Konakta, serbest)" : e.member() ? " §c(Konakta, donmuş)" : "";
                String name = font.plainSubstrByWidth(e.name(), Math.max(20, textMax - font.width(state)));
                if (!name.equals(e.name())) name = font.plainSubstrByWidth(e.name(), Math.max(20, textMax - font.width(state) - font.width("…"))) + "…";
                g.drawString(font, "§f" + name + state, l + 6, y + 6, 0xFFFFFF);
                y += ROW;
            }
            if (entries.size() > visible()) {
                g.drawCenteredString(font, "§8" + (scroll + 1) + "-" + Math.min(entries.size(), scroll + visible()) + " / " + entries.size()
                        + " (tekerlekle kaydır)", width / 2, height - 36, 0xFFFFFF);
            }
            super.render(g, mouseX, mouseY, delta);
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double delta) {
            int old = scroll;
            scroll = Math.max(0, Math.min(Math.max(0, entries.size() - visible()), scroll - (int) Math.signum(delta)));
            if (scroll != old) rebuild();
            return true;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
