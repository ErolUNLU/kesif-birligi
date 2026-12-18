package com.kesifbirligi;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** DAoT NapeSteamParticle: yavaşça yükselip sönen buhar; yana fışkıran akışlar biraz daha kısa ömürlü. */
public class NapeSteamParticle extends TextureSheetParticle {
    private static final int FADE_IN = 3, FADE_OUT = 10;
    private final SpriteSet sprites;
    private final float maxAlpha;

    protected NapeSteamParticle(ClientLevel level, double x, double y, double z, double xs, double ys, double zs, SpriteSet sprites,
                                float sizeMul, float alphaMul) {
        super(level, x, y, z, xs, ys, zs);
        this.sprites = sprites;
        this.maxAlpha = 0.85F * alphaMul;
        boolean stream = xs * xs + zs * zs > 0.02;
        lifetime = stream ? 23 + random.nextInt(12) : 35 + random.nextInt(18);
        gravity = 0.0F;
        hasPhysics = false;
        friction = 0.96F;
        double upBase = stream ? 0.045 : 0.03, upJitter = stream ? 0.03 : 0.02;
        xd = xs + (random.nextDouble() - 0.5) * 0.01;
        yd = ys + upBase + random.nextDouble() * upJitter;
        zd = zs + (random.nextDouble() - 0.5) * 0.01;
        quadSize = (0.275F + random.nextFloat() * 0.175F) * sizeMul;
        rCol = 1.0F;
        gCol = 1.0F;
        bCol = 1.0F;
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
        yd += 8.0E-4;
        move(xd, yd, zd);
        xd *= friction;
        yd *= friction;
        zd *= friction;
        roll += 0.005F;
        int left = lifetime - age;
        if (age < FADE_IN) {
            alpha = maxAlpha * age / (float) FADE_IN;
        } else if (left < FADE_OUT) {
            float t = left / (float) FADE_OUT;
            alpha = maxAlpha * t;
            quadSize *= 0.97F + 0.03F * t;
        } else {
            alpha = maxAlpha;
        }
        setSpriteFromAge(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        private final float sizeMul, alphaMul;

        public Provider(SpriteSet sprites, float sizeMul, float alphaMul) {
            this.sprites = sprites;
            this.sizeMul = sizeMul;
            this.alphaMul = alphaMul;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xs, double ys, double zs) {
            return new NapeSteamParticle(level, x, y, z, xs, ys, zs, sprites, sizeMul, alphaMul);
        }
    }
}
