package com.kesifbirligi;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationProcessor;

import java.util.Map;

/**
 * DAoT'un kol uzatma sistemi (TitanArmRig/TitanReach) örnek alınarak: titan avını görünce kolları ona doğru uzanır.
 * Kemik adları DAoT'un kol düzeninden alındı. Omuz, dirsek ve bilek kemiklerinin yerleri modelden okunur,
 * iki parçalı kol hedefe göre bükülür ve animasyonla harmanlanır.
 */
public final class TitanArms {
    /** model -> {sol üst kol, sol alt kol, sol el, sağ üst kol, sağ alt kol, sağ el} */
    private static final Map<String, String[]> RIGS = Map.ofEntries(
            Map.entry("abnormal", upperLower("Left_Upper_Arm", "Left_Lower_Arm", "Left_Hand", "Right_Upper_Arm", "Right_Lower_Arm", "Right_Hand")),
            Map.entry("titanfritz", upperLower("Left_Upper_Arm", "Left_Lower_Arm", "Left_Hand", "Right_Upper_Arm", "Right_Lower_Arm", "Right_Hand")),
            Map.entry("titan_beard", upperLower("Left_Upper_Arm", "Left_Lower_Arm", "Left_Hand", "Right_Upper_Arm", "Right_Lower_Arm", "Right_Hand")),
            Map.entry("tropical", upperLower("Left_Upper_Arm", "Left_Lower_Arm", "Left_Hand", "Right_Upper_Arm", "Right_Lower_Arm", "Right_Hand")),
            Map.entry("conniefather", upperLower("Left_Upper_Arm", "Left_Lower_Arm", "Left_Hand", "Right_Upper_Arm", "Right_Lower_Arm", "Right_Hand")),
            Map.entry("fatahh", upperLower("left_shoulder", "left_arm", "left_hand", "right_shoulder", "right_arm", "right_hand")),
            Map.entry("puretitan", upperLower("leftupperarm", "leftlowerarm", "leftwrist", "rightupperarm", "rightlowerarm", "rightwrist")),
            Map.entry("sadtitan", upperLower("lefthand", "lefthand2", "lefthand3", "righthand", "righthand2", "righthand3")),
            Map.entry("yellowtitan", upperLower("lefthand", "lefthand2", "lefthand3", "righthand", "righthand2", "righthand3")),
            Map.entry("sawney", upperLower("lefthand", "lefthand2", "lefthand3", "righthand", "righthand2", "righthand3")),
            Map.entry("small_titan2", upperLower("left_arm", "left_arm2", "left_hand", "right_arm", "right_arm2", "right_hand")),
            Map.entry("mario_titan", upperLower("arm_left_bone", "arm_left_hand_bone", "fist_all", "arm_right_bone", "arm_right_hand_bone", "fist_all2")));
    /** DAoT: iki kol öne uzanırken hafifçe açılır. */
    private static final float SPREAD = 0.16F;

    private TitanArms() {
    }

    private static String[] upperLower(String... names) {
        return names;
    }

    public static void apply(AnimationProcessor<PureTitan> bones, PureTitan titan, float partialTick) {
        String[] rig = RIGS.get(titan.kind().geo);
        if (rig == null) return;
        float wl = Mth.lerp(partialTick, titan.armLO, titan.armL);
        float wr = Mth.lerp(partialTick, titan.armRO, titan.armR);
        if (wl < 0.01F && wr < 0.01F) return;
        Entity target = titan.level().getEntity(titan.reachTarget());
        if (target == null) return;

        // Hedefin modele göre yeri (piksel): GeckoLib modeli gövde yönüne göre (180 - yaw) döndürür
        Vec3 tp = target.getPosition(partialTick).add(0.0, target.getBbHeight() * 0.5, 0.0);
        Vec3 d = tp.subtract(titan.getPosition(partialTick)).scale(16.0);
        float yaw = Mth.rotLerp(partialTick, titan.yBodyRotO, titan.yBodyRot);
        Vector3f local = new Quaternionf().rotateY((float) Math.toRadians(-(180.0F - yaw)))
                .transform(new Vector3f((float) d.x, (float) d.y, (float) d.z));
        boolean both = titan.reachMode() == 1;
        if (wl >= 0.01F) arm(bones, rig[0], rig[1], rig[2], local, wl, both);
        if (wr >= 0.01F) arm(bones, rig[3], rig[4], rig[5], local, wr, both);
    }

    private static void arm(AnimationProcessor<PureTitan> bones, String upperName, String lowerName, String handName,
                            Vector3f target, float weight, boolean spread) {
        CoreGeoBone upper = bones.getBone(upperName), lower = bones.getBone(lowerName), hand = bones.getBone(handName);
        if (upper == null || lower == null) return;
        Vector3f s = new Vector3f(upper.getPivotX(), upper.getPivotY(), upper.getPivotZ());
        Vector3f e = new Vector3f(lower.getPivotX(), lower.getPivotY(), lower.getPivotZ());
        Vector3f w = hand != null ? new Vector3f(hand.getPivotX(), hand.getPivotY(), hand.getPivotZ())
                : new Vector3f(e).add(new Vector3f(e).sub(s));
        Vector3f restUpper = new Vector3f(e).sub(s);
        Vector3f restLower = new Vector3f(w).sub(e);
        float l1 = restUpper.length(), l2 = restLower.length();
        if (l1 < 1.0E-3F || l2 < 1.0E-3F) return;
        restUpper.normalize();
        restLower.normalize();

        Vector3f t = new Vector3f(target);
        if (spread) t.x += Math.signum(s.x) * SPREAD * t.length();
        Vector3f dir = new Vector3f(t).sub(s);
        float dist = dir.length();
        if (dist < 1.0E-3F) return;
        dir.normalize();

        // İki parçalı kol: hedef uzaktaysa düz uzanır, yakındaysa dirsek aşağı doğru bükülür
        Vector3f upperDir = new Vector3f(dir);
        if (dist < (l1 + l2) * 0.999F) {
            float cos = Mth.clamp((l1 * l1 + dist * dist - l2 * l2) / (2.0F * l1 * dist), -1.0F, 1.0F);
            float a = (float) Math.acos(cos);
            Vector3f pole = new Vector3f(0.0F, -1.0F, 0.0F);
            Vector3f axis = new Vector3f(dir).cross(pole);
            if (axis.lengthSquared() < 1.0E-6F) axis.set(1.0F, 0.0F, 0.0F);
            axis.normalize();
            Vector3f bent = new Quaternionf().rotateAxis(a, axis).transform(new Vector3f(dir));
            if (bent.dot(pole) < dir.dot(pole)) bent = new Quaternionf().rotateAxis(-a, axis).transform(new Vector3f(dir));
            upperDir = bent;
        }
        Vector3f elbow = new Vector3f(upperDir).mul(l1).add(s);
        Vector3f lowerDir = new Vector3f(t).sub(elbow);
        if (lowerDir.lengthSquared() < 1.0E-6F) lowerDir.set(upperDir);
        lowerDir.normalize();

        Quaternionf qu = new Quaternionf().rotationTo(restUpper, upperDir);
        Vector3f lowerInUpper = new Quaternionf(qu).conjugate().transform(new Vector3f(lowerDir));
        Quaternionf ql = new Quaternionf().rotationTo(restLower, lowerInUpper);
        blend(upper, qu, weight);
        blend(lower, ql, weight);
    }

    /** GeckoLib kemiği Z, sonra Y, sonra X ekseninde döndürür: bu sıraya göre açılar alınıp animasyonla harmanlanır. */
    private static void blend(CoreGeoBone bone, Quaternionf q, float w) {
        Vector3f euler = q.getEulerAnglesZYX(new Vector3f());
        bone.setRotX(mix(bone.getRotX(), euler.x, w));
        bone.setRotY(mix(bone.getRotY(), euler.y, w));
        bone.setRotZ(mix(bone.getRotZ(), euler.z, w));
    }

    private static float mix(float from, float to, float w) {
        return from + Mth.wrapDegrees((to - from) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * w;
    }
}
