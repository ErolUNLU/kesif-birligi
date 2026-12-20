package com.kesifbirligi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.GeoBone;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * DAoT WarhammerTitanRenderer: çekiç yokken çekiç kemikleri gizlenir (çağırma sırasında görünür); sağ ayağın yeri ip
 * için saklanır; ense ipin ortasıdır; çekiç başının yeri sunucuya bildirilir (çekiç vuruşları için).
 */
public class SavasCekiciRenderer extends ShifterTitanRenderer<SavasCekiciTitan> {
    private static final String[] HAMMER_BONES = {"hammer", "group", "hammer_hitbox"};
    private static final Map<Integer, Long> LAST_HAMMER_SEND = new HashMap<>();
    private boolean hidHammer;

    public SavasCekiciRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 2.0F;
    }

    @Override
    protected void beforeRender(SavasCekiciTitan titan) {
        hidHammer = !titan.hasHammer() && !(titan.isTitanAttacking() && titan.attackNumber() == SavasCekiciTitan.SUMMON_NUM);
        for (String name : HAMMER_BONES) {
            GeoBone bone = getGeoModel().getBone(name).orElse(null);
            if (bone == null) continue;
            if (hidHammer) bone.setHidden(true);
            if ("hammer_hitbox".equals(name)) bone.setTrackingMatrices(true);
        }
        GeoBone foot = getGeoModel().getBone("rightfeet").orElse(null);
        if (foot != null) foot.setTrackingMatrices(true);
    }

    @Override
    protected void afterRender(SavasCekiciTitan titan, boolean grown) {
        if (hidHammer) {
            for (String name : HAMMER_BONES) getGeoModel().getBone(name).ifPresent(b -> b.setHidden(false));
        }
        double max = (titan.visualHeight() + 12.0) * (titan.visualHeight() + 12.0);
        GeoBone foot = getGeoModel().getBone("rightfeet").orElse(null);
        if (foot != null && grown) {
            Vec3 pos = vec(foot.getWorldPosition());
            if (pos.distanceToSqr(titan.position()) <= max) titan.clientRightFoot = pos;
        }
        GeoBone hammer = getGeoModel().getBone("hammer_hitbox").orElse(null);
        Minecraft mc = Minecraft.getInstance();
        if (hammer == null || !grown || hidHammer || mc.player == null || mc.player.distanceToSqr(titan) > 4096.0) return;
        Vec3 pos = vec(hammer.getWorldPosition());
        if (pos.distanceToSqr(titan.position()) > max) return;
        long tick = titan.level().getGameTime();
        Long last = LAST_HAMMER_SEND.get(titan.getId());
        if (last != null && last == tick) return;
        LAST_HAMMER_SEND.put(titan.getId(), tick);
        if (LAST_HAMMER_SEND.size() > 256) LAST_HAMMER_SEND.clear();
        Net.CHANNEL.sendToServer(new Net.HammerSync(titan.getId(), pos.x, pos.y, pos.z));
    }

    /** DAoT syncHitboxBones: ense, kristal ile sağ ayak arasındaki ipin ortası. */
    @Nullable
    @Override
    protected Vec3 customNapePos(SavasCekiciTitan titan) {
        if (titan.foundingBody()) {
            // Kurucu'nun Savaş Çekici bedeni: koza yok, ense başın hemen arkasında ve altında
            var head = getGeoModel().getBone("head").orElse(null);
            if (head == null) return null;
            Vec3 h = vec(head.getWorldPosition());
            double yaw = Math.toRadians(titan.yBodyRot);
            return h.add(Math.sin(yaw) * 1.1, -1.0, -Math.cos(yaw) * 1.1);
        }
        int id = titan.crystalId();
        Entity crystal = id == -1 || titan.level() == null ? null : titan.level().getEntity(id);
        if (crystal == null) return null;
        Vec3 foot = titan.clientRightFoot != null ? titan.clientRightFoot : titan.position();
        return crystal.position().add(foot).scale(0.5);
    }
}
