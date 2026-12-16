package com.kesifbirligi;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Tek bir ODM kancası (DAoT HookPoint). Atılma 150 ms, geri sarılma 200 ms sürer. */
public class HookPoint {
    public static final long SHOOT_MS = 150L, RETRACT_MS = 200L;

    public Vec3 position, startPosition;
    public boolean active, isExtending, isRetracting;
    public long shootTime, retractTime;
    public Vec3 playerVelocity = Vec3.ZERO;
    public double maxRopeLength;
    public Entity hookedEntity;
    public Vec3 entityOffset = Vec3.ZERO;

    public void setHook(Vec3 target, Vec3 start) {
        position = target;
        startPosition = start;
        active = true;
        isExtending = true;
        isRetracting = false;
        shootTime = System.currentTimeMillis();
        hookedEntity = null;
    }

    public void setHookOnEntity(Vec3 target, Vec3 start, Entity entity) {
        setHook(target, start);
        hookedEntity = entity;
        entityOffset = target.subtract(entity.position());
    }

    public void updateEntityPosition() {
        if (hookedEntity == null) return;
        if (hookedEntity.isRemoved()) release();
        else position = hookedEntity.position().add(entityOffset);
    }

    public void startRetract(Vec3 from) {
        isRetracting = true;
        isExtending = false;
        retractTime = System.currentTimeMillis();
        startPosition = from;
    }

    public void release() {
        active = false;
        isExtending = false;
        isRetracting = false;
        playerVelocity = Vec3.ZERO;
        maxRopeLength = 0;
        hookedEntity = null;
        entityOffset = Vec3.ZERO;
    }

    public boolean latched() {
        return active && !isExtending && !isRetracting;
    }

    public float extensionProgress() {
        if (!isExtending) return 1.0F;
        float p = Math.min(1.0F, (System.currentTimeMillis() - shootTime) / (float) SHOOT_MS);
        if (p >= 1.0F) isExtending = false;
        return p;
    }

    public float retractionProgress() {
        if (!isRetracting) return 0.0F;
        float p = Math.min(1.0F, (System.currentTimeMillis() - retractTime) / (float) RETRACT_MS);
        if (p >= 1.0F) release();
        return p;
    }

    public Vec3 currentPosition() {
        if (isRetracting) {
            Vec3 pos = position, start = startPosition;
            float p = retractionProgress();
            return pos.lerp(start, p);
        }
        if (isExtending) return startPosition.lerp(position, extensionProgress());
        return position;
    }
}
