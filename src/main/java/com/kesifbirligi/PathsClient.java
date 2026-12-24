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

/** Ymir'in Konağı (istemci): DAoT'taki ortam sesi, (0, 64, 200)'deki ışık ağacı ve toz efektleri (AAA Particles) ve Konağa Götür listesi. */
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
        Minecraft.getInstance().setScreen(new ListScreen(m.entries()));
    }

    /** Yollar'a götür: oyuncuları seç, Götür'e bas. Yollar'daki donmuş biri seçilirse çözülür (yürüyüp konuşabilir). */
    private static class ListScreen extends Screen {
        private static final int ROW = 22, W = 300;
        private final List<Net.PathsEntry> entries;
        private final Set<UUID> picked = new HashSet<>();
        private int scroll;

        ListScreen(List<Net.PathsEntry> entries) {
            super(Component.literal("Konağa Götür"));
            this.entries = entries;
        }

        private int left() {
            return width / 2 - W / 2;
        }

        private int top() {
            return 44;
        }

        private int visible() {
            return Math.max(1, (height - top() - 34) / ROW);
        }

        @Override
        protected void init() {
            addRenderableWidget(Button.builder(Component.literal("§6Götür"), b -> {
                if (!picked.isEmpty()) Net.CHANNEL.sendToServer(new Net.PathsBring(new ArrayList<>(picked)));
                onClose();
            }).bounds(width / 2 - 102, height - 26, 100, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Kapat"), b -> onClose()).bounds(width / 2 + 2, height - 26, 100, 20).build());
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            renderBackground(g);
            g.drawString(font, "§6§l☀ Konağa Götür §8(" + picked.size() + " seçili)", left(), 18, 0xFFFFFF);
            g.drawString(font, "§7Seçtiklerin seninle gelir, hareket edip konuşabilir.", left(), 30, 0xFFFFFF);
            if (entries.isEmpty()) g.drawCenteredString(font, "§8Sunucuda başka oyuncu yok.", width / 2, height / 2, 0xFFFFFF);
            int y = top();
            for (int i = scroll; i < entries.size() && i < scroll + visible(); i++) {
                Net.PathsEntry e = entries.get(i);
                boolean on = picked.contains(e.id());
                boolean hover = mouseX >= left() && mouseX < left() + W && mouseY >= y && mouseY < y + ROW - 2;
                g.fill(left(), y, left() + W, y + ROW - 2, on ? 0xA0305A30 : hover ? 0x80303030 : 0x80101010);
                String state = e.allowed() ? " §a(Ymir'in Konağı'nda, serbest)" : e.member() ? " §c(Ymir'in Konağı'nda, donmuş)" : "";
                g.drawString(font, (on ? "§a☑ " : "§7☐ ") + "§f" + e.name() + state, left() + 6, y + 6, 0xFFFFFF);
                y += ROW;
            }
            super.render(g, mouseX, mouseY, delta);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (super.mouseClicked(mx, my, button)) return true;
            int y = top();
            for (int i = scroll; i < entries.size() && i < scroll + visible(); i++) {
                if (mx >= left() && mx < left() + W && my >= y && my < y + ROW - 2) {
                    UUID id = entries.get(i).id();
                    if (!picked.remove(id)) picked.add(id);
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
