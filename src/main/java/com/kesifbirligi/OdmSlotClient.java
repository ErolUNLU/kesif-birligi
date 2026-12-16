package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** ODM yuvasının çerçevesini envanter ekranına çizer. */
@Mod.EventBusSubscriber(modid = KesifBirligi.MODID, value = Dist.CLIENT)
public class OdmSlotClient {
    static boolean inCreativeInventory() {
        return Minecraft.getInstance().screen instanceof CreativeModeInventoryScreen;
    }

    @SubscribeEvent
    public static void background(ContainerScreenEvent.Render.Background event) {
        if (!(event.getContainerScreen() instanceof InventoryScreen screen)) return;
        for (Slot s : screen.getMenu().slots) {
            if (!(s instanceof OdmSlot.GearSlot) || !s.isActive()) continue;
            GuiGraphics g = event.getGuiGraphics();
            int x = screen.getGuiLeft() + s.x - 1, y = screen.getGuiTop() + s.y - 1;
            // Vanilla yuva görünümü: koyu üst-sol kenar, açık alt-sağ kenar, gri iç
            g.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
            g.fill(x, y, x + 17, y + 1, 0xFF373737);
            g.fill(x, y, x + 1, y + 17, 0xFF373737);
            g.fill(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
            g.fill(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
            if (!s.hasItem()) {
                // Boşken soluk bir teçhizat simgesi
                g.renderFakeItem(new net.minecraft.world.item.ItemStack(KesifBirligi.ODM_GEAR.get()), x + 1, y + 1);
                g.pose().pushPose();
                g.pose().translate(0, 0, 300);
                g.fill(x + 1, y + 1, x + 17, y + 17, 0xAA8B8B8B);
                g.pose().popPose();
            }
        }
    }
}
