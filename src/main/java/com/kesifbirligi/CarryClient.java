package com.kesifbirligi;

import net.minecraft.client.Minecraft;

/** İstemci: titanı yönetirken zıplama tuşu koşturur. */
public final class CarryClient {
    private CarryClient() {
    }

    public static boolean sprinting() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getVehicle() instanceof PureTitan t && t.isCarrying(mc.player)
                && mc.options.keyJump.isDown();
    }
}
