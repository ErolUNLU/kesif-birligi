package com.kesifbirligi;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

import java.lang.reflect.Method;

/**
 * AAA Particles (Effekseer) köprüsü: DAoT'un efekt dosyaları (assets/kesif_birligi/effeks) DAoT'taki gibi oynatılır.
 * AAA Particles zorunlu bağımlılık; yine de API'ye yansımayla erişilir, sürüm farkında oyun çökmez, efekt çıkmaz.
 * Sunucuda çağrılınca AAA Particles efekti yakındaki oyunculara kendisi gönderir, istemcide doğrudan oynatır.
 */
public final class AaaFx {
    private static final Logger LOG = LogUtils.getLogger();
    private static boolean tried, ok;
    private static Method create, position, scale, bind, relative, add;

    private AaaFx() {
    }

    private static boolean init() {
        if (tried) return ok;
        tried = true;
        try {
            Class<?> info = Class.forName("mod.chloeprime.aaaparticles.api.common.ParticleEmitterInfo");
            Class<?> level = Class.forName("mod.chloeprime.aaaparticles.api.common.AAALevel");
            create = info.getMethod("create", Level.class, ResourceLocation.class);
            position = info.getMethod("position", double.class, double.class, double.class);
            scale = info.getMethod("scale", float.class);
            bind = info.getMethod("bindOnEntity", Entity.class);
            relative = info.getMethod("entitySpaceRelativePosition", double.class, double.class, double.class);
            add = level.getMethod("addParticle", Level.class, double.class, info);
            ok = true;
        } catch (Throwable t) {
            LOG.error("AAA Particles bulunamadı ya da sürümü uyumsuz, DAoT efektleri oynatılamayacak", t);
            ok = false;
        }
        return ok;
    }

    private static ResourceLocation id(String name) {
        return new ResourceLocation(KesifBirligi.MODID, name);
    }

    /** Bir noktada efekt. */
    public static void play(Level level, String name, double x, double y, double z, float size) {
        if (level == null || !init()) return;
        try {
            Object info = create.invoke(null, level, id(name));
            info = position.invoke(info, x, y, z);
            info = scale.invoke(info, size);
            add.invoke(null, level, 512.0, info);
        } catch (Throwable t) {
            LOG.debug("AAA efekti oynatılamadı: {}", name, t);
        }
    }

    /** Bir varlığa bağlı efekt (varlıkla birlikte hareket eder); yOffset varlığın üstünde. */
    public static void bound(Level level, String name, Entity entity, float size, double yOffset) {
        bound(level, name, null, entity, size, yOffset);
    }

    /** Adlı yayıcıyla varlığa bağlı efekt (stopNamed ile durdurulabilir). */
    public static void bound(Level level, String name, @javax.annotation.Nullable String emitter, Entity entity, float size, double yOffset) {
        if (level == null || entity == null || !init()) return;
        try {
            Object info = emitter == null ? create.invoke(null, level, id(name))
                    : create.getDeclaringClass().getMethod("create", Level.class, ResourceLocation.class, ResourceLocation.class)
                    .invoke(null, level, id(name), id(emitter));
            info = scale.invoke(info, size);
            info = bind.invoke(info, entity);
            if (yOffset != 0.0) info = relative.invoke(info, 0.0, yOffset, 0.0);
            add.invoke(null, level, 512.0, info);
        } catch (Throwable t) {
            LOG.debug("AAA efekti oynatılamadı: {}", name, t);
        }
    }

    /** Adlı yayıcı ile efekt (sonradan stopNamed ile durdurulabilir; döngülü efektler için). */
    public static void playNamed(Level level, String name, String emitter, double x, double y, double z, float size) {
        if (level == null || !init()) return;
        try {
            Method named = create.getDeclaringClass().getMethod("create", Level.class, ResourceLocation.class, ResourceLocation.class);
            Object info = named.invoke(null, level, id(name), id(emitter));
            info = position.invoke(info, x, y, z);
            info = scale.invoke(info, size);
            add.invoke(null, level, 512.0, info);
        } catch (Throwable t) {
            LOG.debug("AAA efekti oynatılamadı: {}", name, t);
        }
    }

    /** İstemci: adlı yayıcıyı durdurur (DAoT stopPathsEffect). */
    public static void stopNamed(String name, String emitter) {
        if (!init()) return;
        try {
            Class<?> registry = Class.forName("mod.chloeprime.aaaparticles.api.client.EffectRegistry");
            Object holder = registry.getMethod("get", ResourceLocation.class).invoke(null, id(name));
            if (holder == null) return;
            java.util.Optional<?> def = (java.util.Optional<?>) holder.getClass().getMethod("lazyGet").invoke(holder);
            if (def.isEmpty()) return;
            Object effect = def.get();
            Class<?> type = Class.forName("mod.chloeprime.aaaparticles.api.client.effekseer.ParticleEmitter$Type");
            Method get = effect.getClass().getMethod("getNamedEmitter", type, ResourceLocation.class);
            for (Object t : type.getEnumConstants()) {
                java.util.Optional<?> em = (java.util.Optional<?>) get.invoke(effect, t, id(emitter));
                if (em.isPresent()) em.get().getClass().getMethod("stop").invoke(em.get());
            }
        } catch (Throwable t) {
            LOG.debug("AAA efekti durdurulamadı: {}", name, t);
        }
    }

    /** DAoT kan efekti (EffectPayload "blood"). */
    public static void blood(Level level, double x, double y, double z, float size) {
        play(level, "blood", x, y, z, size);
    }
}
