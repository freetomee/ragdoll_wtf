package fr.freetomee.ragdollwtf.client;

import fr.freetomee.ragdollwtf.physique.Ragdoll;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Place chaque partie du modèle du joueur (et de son armure) là où est le ragdoll. */
public final class Rendu {
    private Rendu() {
    }

    public static void appliquer(HumanoidModel<?> m, HumanoidRenderState s, double[] pose) {
        ModelPart[] parties = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
        float poids = (float) pose[Ragdoll.NB * 7];
        Quaternionf corps = new Quaternionf().rotationY((float) Math.toRadians(-(180 - s.bodyRot)));
        for (int i = 0; i < Ragdoll.NB; i++) {
            int o = i * 7;
            Quaternionf q = new Quaternionf((float) pose[o + 3], (float) pose[o + 4], (float) pose[o + 5], (float) pose[o + 6]);
            // du centre du morceau à son pivot
            Vector3f d = new Vector3f((float) (Ragdoll.PIVOTS[i][0] - Ragdoll.CENTRES[i][0]), (float) (Ragdoll.PIVOTS[i][1] - Ragdoll.CENTRES[i][1]),
                    (float) (Ragdoll.PIVOTS[i][2] - Ragdoll.CENTRES[i][2])).mul((float) Ragdoll.PX).rotate(q);
            double x = pose[o] + d.x - s.x, y = pose[o + 1] + d.y - s.y, z = pose[o + 2] + d.z - s.z;
            // du monde au repère du modèle (demi-tour autour de z)
            Vector3f pos = new Vector3f((float) (-x / Ragdoll.PX), (float) ((Ragdoll.HAUT - y) / Ragdoll.PX), (float) (z / Ragdoll.PX));
            Quaternionf rot = new Quaternionf(0, 0, -1, 0).mul(q);
            ModelPart p = parties[i];
            if (poids < 1) {
                // relevage : mélange avec la pose normale
                Vector3f debout = new Vector3f(p.x, p.y, p.z).rotate(corps);
                Quaternionf qDebout = new Quaternionf(corps).mul(new Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot));
                pos = debout.lerp(pos, poids);
                rot = qDebout.slerp(rot, poids);
            }
            p.x = pos.x;
            p.y = pos.y;
            p.z = pos.z;
            tourner(p, rot);
        }
    }

    /** Donne une orientation à une partie du modèle. */
    static void tourner(ModelPart p, Quaternionf rot) {
        Matrix3f r = new Matrix3f().rotation(rot.normalize());
        // JOML : m[colonne][ligne]
        p.yRot = (float) Math.asin(Math.max(-1, Math.min(1, -r.m02)));
        p.xRot = (float) Math.atan2(r.m12, r.m22);
        p.zRot = (float) Math.atan2(r.m01, r.m00);
    }
}
