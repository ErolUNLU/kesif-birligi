package com.kesifbirligi;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.util.RenderUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * DAoT ShiftFormRender + LimbRegrowRender (oluşma kısmı): dönüşen titan ensesinden (boynundan) dışarı doğru köşe köşe oluşur,
 * oluşan kenar kırmızı et rengindedir, ilerleyen cephede hücreler dağınık belirir, kesik yüzeylere et kapağı çizilir.
 * Savaş Çekici 225 tickte ayaklarından yukarı yükselerek oluşur; diğerleri 75 tick.
 */
public final class ShiftFormRender {
    public static final int FORM_TICKS = 75;
    public static final int WARHAMMER_FORM_TICKS = 225;
    private static final float REACH_MARGIN = 1.15F;
    private static final float FORMING_PIXELS = 4.0F;
    private static final float RED_SHARE = 0.3F;
    private static final float RED_MIN_PIXELS = 6.0F;
    private static final int MAX_CELLS = 40;
    private static final Map<Integer, Long> STARTS = new HashMap<>();
    private static final Map<Integer, Vector3f> NECKS = new HashMap<>();
    private static final Map<BakedGeoModel, ModelInfo> MODELS = new IdentityHashMap<>();

    private static int entityId = -1;
    private static float formed;
    private static boolean rise;
    private static ModelInfo info;
    private static Matrix4f rootPose;
    private static boolean radial;
    private static final Vector3f JOINT = new Vector3f();
    private static final Vector3f AXIS = new Vector3f();
    private static float front, band, colourFront, redLength;

    private ShiftFormRender() {
    }

    /** Dönüşüm başlayınca (titan belirdiğinde) çağrılır; başlangıç zamanı geriye dönük verilebilir. */
    public static void start(int titanId, long startTime) {
        STARTS.values().removeIf(t -> startTime - t > 450L || t > startTime + 450L);
        NECKS.keySet().retainAll(STARTS.keySet());
        STARTS.put(titanId, startTime);
        NECKS.remove(titanId);
    }

    public static boolean started(int titanId) {
        return STARTS.containsKey(titanId);
    }

    /** 0..1 oluşma oranı; oluşma bittiyse ya da hiç başlamadıysa 1. */
    public static float progress(int titanId, long now, float partialTick, boolean warhammer) {
        Long start = STARTS.get(titanId);
        if (start == null) return 1.0F;
        float t = ((now - start) + partialTick) / (warhammer ? WARHAMMER_FORM_TICKS : FORM_TICKS);
        if (t >= 1.0F) {
            NECKS.remove(titanId);
            return 1.0F;
        }
        return Mth.clamp(t, 0.0F, 1.0F);
    }

    /** actuallyRender başında: oluşma sürüyorsa bu modelin çizimini köşe köşe büyüt. */
    public static void enterModel(int id, BakedGeoModel model, float progress, boolean warhammer) {
        entityId = -1;
        rootPose = null;
        if (progress >= 1.0F) return;
        formed = progress * (2.0F - progress);
        info = MODELS.computeIfAbsent(model, ShiftFormRender::measure);
        rise = warhammer;
        entityId = id;
    }

    public static void exitModel() {
        entityId = -1;
        rootPose = null;
        radial = false;
    }

    public static boolean forming() {
        return entityId != -1 && rootPose != null;
    }

    /** renderRecursively başında (kök kemikte): oluşma cephesini model uzayından dünyaya taşır. */
    public static void enterBone(PoseStack poseStack, GeoBone bone) {
        if (entityId == -1 || rootPose != null || bone.getParent() != null) return;
        rootPose = new Matrix4f(poseStack.last().pose());
        Vector3f s = rootPose.getScale(new Vector3f());
        float scale = Math.max(s.x, Math.max(s.y, s.z));
        if (rise) {
            Vector4f feet = rootPose.transform(new Vector4f(0.0F, info.bottom(), 0.0F, 1.0F));
            Vector4f up = rootPose.transform(new Vector4f(0.0F, 1.0F, 0.0F, 0.0F));
            Vector3f axis = new Vector3f(up.x, up.y, up.z);
            if (axis.lengthSquared() < 1.0E-12F) axis.set(0.0F, 1.0F, 0.0F);
            axis.normalize();
            float height = (info.top() - info.bottom()) * REACH_MARGIN;
            radial = false;
            AXIS.set(axis);
            begin(new Vector3f(feet.x, feet.y, feet.z), height * scale, scale / 16.0F);
            return;
        }
        Vector3f local = NECKS.getOrDefault(entityId, info.restNeck());
        Vector4f neck = rootPose.transform(new Vector4f(local, 1.0F));
        radial = true;
        begin(new Vector3f(neck.x, neck.y, neck.z), info.reach() * scale, scale / 16.0F);
    }

    private static void begin(Vector3f origin, float reach, float pixel) {
        JOINT.set(origin);
        front = formed * reach;
        band = FORMING_PIXELS * pixel;
        redLength = Math.max(reach * RED_SHARE, RED_MIN_PIXELS * pixel);
        colourFront = formed * (reach + redLength) - redLength;
    }

    /** Baş kemiği çizilirken boynun o anki yeri saklanır (hareket ederken cephe boyunla gider). */
    private static void seeBone(PoseStack poseStack, GeoBone bone) {
        if (rise || bone != info.head()) return;
        Vector4f p = poseStack.last().pose().transform(new Vector4f(bone.getPivotX() / 16.0F, bone.getPivotY() / 16.0F, bone.getPivotZ() / 16.0F, 1.0F));
        Vector4f local = new Matrix4f(rootPose).invert().transform(p);
        NECKS.put(entityId, new Vector3f(local.x, local.y, local.z));
    }

    /** renderCubesOfBone yerine: oluşma sürüyorsa küpleri kırparak çizer ve true döner. */
    public static boolean renderCubes(PoseStack poseStack, GeoBone bone, VertexConsumer buffer, int light, int overlay,
                                      float red, float green, float blue, float alpha) {
        if (!forming()) return false;
        seeBone(poseStack, bone);
        if (bone.isHidden()) return true;
        for (GeoCube cube : bone.getCubes()) {
            poseStack.pushPose();
            RenderUtils.translateToPivotPoint(poseStack, cube);
            RenderUtils.rotateMatrixAroundCube(poseStack, cube);
            RenderUtils.translateAwayFromPivotPoint(poseStack, cube);
            Matrix4f pose = new Matrix4f(poseStack.last().pose());
            Matrix3f normals = poseStack.last().normal();
            int q = 0;
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) continue;
                Vector3f normal = normals.transform(new Vector3f(quad.normal()));
                drawQuad(quad, pose, normal, buffer, light, overlay, red, green, blue, alpha, System.identityHashCode(cube) * 31 + q++);
            }
            drawCap(cube, pose, buffer, light, overlay, red, green, blue, alpha);
            poseStack.popPose();
        }
        return true;
    }

    private static float along(float x, float y, float z) {
        if (radial) {
            float dx = x - JOINT.x, dy = y - JOINT.y, dz = z - JOINT.z;
            return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        return (x - JOINT.x) * AXIS.x + (y - JOINT.y) * AXIS.y + (z - JOINT.z) * AXIS.z;
    }

    /** DAoT tint: oluşan kenara doğru et kırmızısı (yeşil ve mavi azalır, kırmızı biraz artar). */
    private static float redness(float d) {
        float r = Mth.clamp((d - colourFront) / redLength, 0.0F, 1.0F);
        return r * r * (3.0F - 2.0F * r);
    }

    private static void vertex(VertexConsumer buffer, float x, float y, float z, float red, float green, float blue, float alpha,
                               float rn, float u, float v, int overlay, int light, Vector3f n) {
        float keep = 1.0F - 0.8F * rn;
        buffer.vertex(x, y, z, Math.min(1.0F, red * (1.0F + 0.15F * rn)), green * keep, blue * keep, alpha, u, v, overlay, light, n.x, n.y, n.z);
    }

    private static void drawQuad(GeoQuad quad, Matrix4f pose, Vector3f n, VertexConsumer buffer, int light, int overlay,
                                 float red, float green, float blue, float alpha, int seed) {
        GeoVertex[] v = quad.vertices();
        if (v.length != 4) return;
        float[][] p = new float[4][];
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            Vector4f w = pose.transform(new Vector4f(v[i].position(), 1.0F));
            p[i] = new float[]{w.x, w.y, w.z};
            float d = along(w.x, w.y, w.z);
            min = Math.min(min, d);
            max = Math.max(max, d);
        }
        if (min > front) return;
        if (max <= front - band && max <= colourFront) {
            for (int i = 0; i < 4; i++) {
                buffer.vertex(p[i][0], p[i][1], p[i][2], red, green, blue, alpha, v[i].texU(), v[i].texV(), overlay, light, n.x, n.y, n.z);
            }
            return;
        }
        int cs = Mth.clamp(Math.round(v[0].position().distance(v[1].position()) * 16.0F), 1, MAX_CELLS);
        int ct = Mth.clamp(Math.round(v[0].position().distance(v[3].position()) * 16.0F), 1, MAX_CELLS);
        float[] c = new float[5];
        for (int i = 0; i < cs; i++) {
            for (int j = 0; j < ct; j++) {
                float s0 = (float) i / cs, s1 = (float) (i + 1) / cs, t0 = (float) j / ct, t1 = (float) (j + 1) / ct;
                corner(p, v, (s0 + s1) * 0.5F, (t0 + t1) * 0.5F, c);
                float d = along(c[0], c[1], c[2]);
                if (d > front || (d > front - band && hash(seed, i, j) >= (front - d) / band)) continue;
                emit(buffer, p, v, s0, t0, n, light, overlay, red, green, blue, alpha, c);
                emit(buffer, p, v, s1, t0, n, light, overlay, red, green, blue, alpha, c);
                emit(buffer, p, v, s1, t1, n, light, overlay, red, green, blue, alpha, c);
                emit(buffer, p, v, s0, t1, n, light, overlay, red, green, blue, alpha, c);
            }
        }
    }

    private static void corner(float[][] p, GeoVertex[] v, float s, float t, float[] out) {
        for (int k = 0; k < 3; k++) {
            float a = Mth.lerp(s, p[0][k], p[1][k]);
            float b = Mth.lerp(s, p[3][k], p[2][k]);
            out[k] = Mth.lerp(t, a, b);
        }
        out[3] = Mth.lerp(t, Mth.lerp(s, v[0].texU(), v[1].texU()), Mth.lerp(s, v[3].texU(), v[2].texU()));
        out[4] = Mth.lerp(t, Mth.lerp(s, v[0].texV(), v[1].texV()), Mth.lerp(s, v[3].texV(), v[2].texV()));
    }

    private static void emit(VertexConsumer buffer, float[][] p, GeoVertex[] v, float s, float t, Vector3f n, int light, int overlay,
                             float red, float green, float blue, float alpha, float[] c) {
        corner(p, v, s, t, c);
        vertex(buffer, c[0], c[1], c[2], red, green, blue, alpha, redness(along(c[0], c[1], c[2])), c[3], c[4], overlay, light, n);
    }

    /** Kesilen küpün cephedeki kesitine et rengi kapak. */
    private static void drawCap(GeoCube cube, Matrix4f pose, VertexConsumer buffer, int light, int overlay,
                                float red, float green, float blue, float alpha) {
        float at = front - band;
        if (at <= 0.0F) return;
        Vector3f axis = new Vector3f(AXIS);
        if (radial) {
            Vector3f centre = new Vector3f();
            int count = 0;
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) continue;
                for (GeoVertex v : quad.vertices()) {
                    Vector4f w = pose.transform(new Vector4f(v.position(), 1.0F));
                    centre.add(w.x, w.y, w.z);
                    count++;
                }
            }
            if (count == 0) return;
            centre.div(count).sub(JOINT);
            if (centre.lengthSquared() < 1.0E-12F) return;
            axis.set(centre).normalize();
        }
        List<float[]> hits = new ArrayList<>();
        float u = 0.0F, vv = 0.0F;
        boolean uvSet = false;
        for (GeoQuad quad : cube.quads()) {
            if (quad == null || quad.vertices().length != 4) continue;
            GeoVertex[] v = quad.vertices();
            if (!uvSet) {
                u = (v[0].texU() + v[2].texU()) * 0.5F;
                vv = (v[0].texV() + v[2].texV()) * 0.5F;
                uvSet = true;
            }
            for (int i = 0; i < 4; i++) {
                Vector4f a = pose.transform(new Vector4f(v[i].position(), 1.0F));
                Vector4f b = pose.transform(new Vector4f(v[(i + 1) % 4].position(), 1.0F));
                float da = along(a.x, a.y, a.z) - at;
                float db = along(b.x, b.y, b.z) - at;
                if ((da < 0.0F) == (db < 0.0F) || da == db) continue;
                float k = da / (da - db);
                hits.add(new float[]{Mth.lerp(k, a.x, b.x), Mth.lerp(k, a.y, b.y), Mth.lerp(k, a.z, b.z)});
            }
        }
        if (hits.size() < 3) return;
        float cx = 0.0F, cy = 0.0F, cz = 0.0F;
        for (float[] h : hits) {
            cx += h[0];
            cy += h[1];
            cz += h[2];
        }
        cx /= hits.size();
        cy /= hits.size();
        cz /= hits.size();
        Vector3f e1 = new Vector3f(hits.get(0)[0] - cx, hits.get(0)[1] - cy, hits.get(0)[2] - cz);
        if (e1.lengthSquared() < 1.0E-12F) return;
        e1.normalize();
        Vector3f e2 = new Vector3f(axis).cross(e1);
        final float mx = cx, my = cy, mz = cz;
        hits.sort((h1, h2) -> Float.compare((float) Math.atan2(dot(e2, h1, mx, my, mz), dot(e1, h1, mx, my, mz)),
                (float) Math.atan2(dot(e2, h2, mx, my, mz), dot(e1, h2, mx, my, mz))));
        for (int i = 0; i < hits.size(); i++) {
            float[] a = hits.get(i);
            float[] b = hits.get((i + 1) % hits.size());
            vertex(buffer, mx, my, mz, red, green, blue, alpha, 1.0F, u, vv, overlay, light, axis);
            vertex(buffer, a[0], a[1], a[2], red, green, blue, alpha, 1.0F, u, vv, overlay, light, axis);
            vertex(buffer, b[0], b[1], b[2], red, green, blue, alpha, 1.0F, u, vv, overlay, light, axis);
            vertex(buffer, b[0], b[1], b[2], red, green, blue, alpha, 1.0F, u, vv, overlay, light, axis);
        }
    }

    private static float dot(Vector3f e, float[] h, float cx, float cy, float cz) {
        return e.x * (h[0] - cx) + e.y * (h[1] - cy) + e.z * (h[2] - cz);
    }

    private static float hash(int seed, int i, int j) {
        int h = seed * -1640531535 ^ i * -2048144789 ^ j * -1028477387;
        h ^= h >>> 15;
        h *= 739982445;
        h ^= h >>> 12;
        return (h & 0xFFFFFF) / 1.6777216E7F;
    }

    private static ModelInfo measure(BakedGeoModel model) {
        GeoBone head = model.getBone("head").orElse(null);
        if (head == null) head = find(model, "neck");
        if (head == null) head = find(model, "head");
        Vector3f neck = head != null ? new Vector3f(head.getPivotX() / 16.0F, head.getPivotY() / 16.0F, head.getPivotZ() / 16.0F) : new Vector3f();
        float[] reach = {0.0F, Float.MAX_VALUE, -Float.MAX_VALUE};
        for (GeoBone bone : model.topLevelBones()) farthest(bone, neck, reach);
        if (reach[1] > reach[2]) {
            reach[1] = 0.0F;
            reach[2] = 0.0625F;
        }
        return new ModelInfo(head, neck, Math.max(reach[0], 0.0625F) * REACH_MARGIN, reach[1], Math.max(reach[2], reach[1] + 0.0625F));
    }

    private static GeoBone find(BakedGeoModel model, String part) {
        for (GeoBone bone : model.topLevelBones()) {
            GeoBone found = find(bone, part);
            if (found != null) return found;
        }
        return null;
    }

    private static GeoBone find(GeoBone bone, String part) {
        if (bone.getName().toLowerCase(Locale.ROOT).contains(part)) return bone;
        for (GeoBone child : bone.getChildBones()) {
            GeoBone found = find(child, part);
            if (found != null) return found;
        }
        return null;
    }

    private static void farthest(GeoBone bone, Vector3f from, float[] out) {
        for (GeoCube cube : bone.getCubes()) {
            for (GeoQuad quad : cube.quads()) {
                if (quad == null) continue;
                for (GeoVertex v : quad.vertices()) {
                    out[0] = Math.max(out[0], v.position().distance(from));
                    out[1] = Math.min(out[1], v.position().y());
                    out[2] = Math.max(out[2], v.position().y());
                }
            }
        }
        for (GeoBone child : bone.getChildBones()) farthest(child, from, out);
    }

    private record ModelInfo(GeoBone head, Vector3f restNeck, float reach, float bottom, float top) {
    }
}
