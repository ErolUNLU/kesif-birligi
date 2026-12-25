package com.kesifbirligi;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** B basılıyken açık kalan, imleçsiz halka çark. */
public class WheelScreen extends Screen {
    private static final int INNER = 46, OUTER = 114, ICON = 80;
    private static final String[] ICONS = {"§a💚", "§6⚔", "§e👑", "§6👑", "§c🔫", "§c⚡", "§4🔥", "§2🧥", "§4✋", "§4👣", "§4⚔", "§4☠",
            "§4☰", "§8👁", "§6✦", "§e☀", "§e➹", "§6☀", "§c🩸", "§6🩸", "§4👑"};
    private static final String[][] LABELS = {{"Sasageyo!"}, {"Hücum!"}, {"Erwin'in", "Sözü"}, {"Kraliyet", "Çığlığı"},
            {"Fişek", "Rengi"}, {"Savaş", "İçgüdüsü"}, {"Adrenalin"}, {"Kapüşon"},
            {"Dur"}, {"Takip"}, {"Saldır"}, {"Serbest"}, {"Titanlarım"}, {"Gizlilik"}, {"Kurucu", "Emirleri"},
            {"Ymir'in", "Konağı"}, {"Konağa", "Götür"}, {"Herkesi", "Götür"}, {"Kan Yemini", "İste"}, {"Yemini", "Kabul Et"},
            {"Kraliyet", "Emirleri"}};

    private final Net.Wheel data;
    private final List<Integer> ids = new ArrayList<>();
    private final long opened = System.currentTimeMillis();
    private int selected = -1;

    public WheelScreen(Net.Wheel data) {
        super(Component.literal("Emir Çarkı"));
        this.data = data;
        for (int i = 0; i < ICONS.length; i++) {
            // Titan emirleri (8-12) çarkta değil, Kraliyet Emirleri listesinde (kısayol tuşları çalışır)
            if (i >= 8 && i <= 12) continue;
            if ((data.mask() & (1 << i)) != 0) ids.add(i);
        }
    }

    @Override
    protected void init() {
        // İmleç görünür: üstüne gelip B'yi bırakınca ya da tıklayınca seçilir
        GLFW.glfwSetInputMode(minecraft.getWindow().getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
    }

    @Override
    public void removed() {
        GLFW.glfwSetInputMode(minecraft.getWindow().getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
    }

    @Override
    public void tick() {
        int key = ClientSetup.WHEEL.getKey().getValue();
        if (!InputConstants.isKeyDown(minecraft.getWindow().getWindow(), key)) {
            int choice = selected;
            onClose();
            if (choice >= 0) Net.CHANNEL.sendToServer(new Net.Action(choice));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && selected >= 0) {
            int choice = selected;
            onClose();
            Net.CHANNEL.sendToServer(new Net.Action(choice));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private int cooldown(int id) {
        long passed = (System.currentTimeMillis() - opened) / 1000;
        return (int) Math.max(0, data.cooldowns()[id] - passed);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int cx = width / 2, cy = height / 2;
        double slice = Math.PI * 2 / ids.size();
        double dx = mouseX - cx, dy = mouseY - cy;
        int hovered = -1;
        if (dx * dx + dy * dy > 18 * 18) {
            double angle = Math.atan2(dy, dx) + Math.PI / 2 + slice / 2;
            hovered = (int) (((angle % (Math.PI * 2)) + Math.PI * 2) % (Math.PI * 2) / slice) % ids.size();
        }
        selected = hovered < 0 ? -1 : ids.get(hovered);

        for (int n = 0; n < ids.size(); n++) {
            double start = -Math.PI / 2 - slice / 2 + n * slice;
            sector(g, cx, cy, start + 0.015, start + slice - 0.015, n == hovered ? 0xD02E7D4F : 0xB0101A14);
        }

        for (int n = 0; n < ids.size(); n++) {
            int id = ids.get(n);
            double angle = -Math.PI / 2 + n * slice;
            int x = cx + (int) (Math.cos(angle) * ICON);
            int y = cy + (int) (Math.sin(angle) * ICON);
            String color = n == hovered ? "§e" : "§f";
            g.drawCenteredString(font, ICONS[id], x, y - 14, 0xFFFFFF);
            g.drawCenteredString(font, color + LABELS[id][0], x, y - 3, 0xFFFFFF);
            String second = LABELS[id].length > 1 ? color + LABELS[id][1] : id == 6 ? color + "Patlaması" : "";
            if (id == 5 && data.awake()) second = "§aAktif";
            if (id == 9 && data.following()) second = color + "Takibi Bırak";
            if (id == 12 && (data.titanState() & 4) != 0) second = "§a(seçili var)";
            if (id == 13) second = (data.titanState() & 8) != 0 ? "§aAçık" : "§7Kapalı";
            if (id == 14 && (data.titanState() & 16) != 0) second = "§aAçık";
            if (id == 20 && KraliyetClient.open()) second = "§aAçık";
            if (cooldown(id) > 0) {
                int s = cooldown(id);
                second = "§cCD " + (s >= 60 ? s / 60 + ":" + String.format("%02d", s % 60) : s + "s");
            }
            g.drawCenteredString(font, second, x, y + 7, 0xFFFFFF);
        }
        g.drawCenteredString(font, selected < 0 ? "§6⚔" : "§6" + Orders.NAMES[selected], cx, cy - 4, 0xFFFFFF);
    }

    private void sector(GuiGraphics g, int cx, int cy, double from, double to, int color) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int steps = 32;
        for (int i = 0; i < steps; i++) {
            double a = from + (to - from) * i / steps;
            double b = from + (to - from) * (i + 1) / steps;
            point(buffer, m, cx, cy, a, OUTER, color);
            point(buffer, m, cx, cy, a, INNER, color);
            point(buffer, m, cx, cy, b, INNER, color);
            point(buffer, m, cx, cy, b, OUTER, color);
        }
        Tesselator.getInstance().end();
        RenderSystem.enableCull();
    }

    private static void point(BufferBuilder buffer, Matrix4f m, int cx, int cy, double angle, int radius, int color) {
        buffer.vertex(m, cx + (float) (Math.cos(angle) * radius), cy + (float) (Math.sin(angle) * radius), 0)
                .color(color).endVertex();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
