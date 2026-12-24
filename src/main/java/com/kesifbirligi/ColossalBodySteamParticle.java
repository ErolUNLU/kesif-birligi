package com.kesifbirligi;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** DAoT ColossalBodySteamParticle: dönüşümde gövdeden kalkan, büyüyerek yükselen yarı saydam buhar bulutu. */
public class ColossalBodySteamParticle extends TextureSheetParticle {
    private static final int FADE_IN_TICKS = 5;
    private final SpriteSet sprites;
    private final float maxAlpha;
    private final float baseSize;

    protected ColossalBodySteamParticle(ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, SpriteSet sprites) {
        super(level, x, y, z, xSpeed, ySpeed, zSpeed);
        this.sprites = sprites;
        hasPhysics = false;
        baseSize = 2.4F + random.nextFloat() * 1.6F;
        lifetime = 60 + random.nextInt(50);
        maxAlpha = 0.32F;
        friction = 0.98F;
        rCol = 1.0F;
        gCol = 1.0F;
        bCol = 1.0F;
        xd = xSpeed;
        yd = ySpeed;
        zd = zSpeed;
        quadSize = baseSize;
        alpha = 0.0F;
        oRoll = roll = random.nextFloat() * ((float) Math.PI * 2.0F);
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        float lifeT = (float) age / lifetime;
        yd += 0.012;
        move(xd, yd, zd);
        xd *= friction;
        yd *= friction;
        zd *= friction;
        roll += 0.004F;
        quadSize = baseSize * (1.0F + lifeT * 0.5F);
        alpha = age < FADE_IN_TICKS ? maxAlpha * ((float) age / FADE_IN_TICKS)
                : lifeT > 0.66F ? maxAlpha * (1.0F - (lifeT - 0.66F) / 0.34F) : maxAlpha;
        setSpriteFromAge(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
            return new ColossalBodySteamParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, sprites);
        }
    }
}
