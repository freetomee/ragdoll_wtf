package fr.freetomee.ragdollwtf.client;

import fr.freetomee.ragdollwtf.physique.Ragdoll;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;

/** Les ragdolls à dessiner : le mien et ceux des autres joueurs, avec un relevage en douceur. */
public final class Vues {
    /** Durée du relevage (ticks). */
    private static final int RELEVE = 6;

    public static final class Vue {
        double[][] avant, apres;
        private double[][] recue;
        /** -1 : en pleine chute ; sinon nombre de ticks depuis le début du relevage. */
        int releve = -1;
        private int silence;
    }

    private static final Map<Integer, Vue> VUES = new HashMap<>();
    private static Object niveau;

    private Vues() {
    }

    static void recevoir(int id, double[][] pose) {
        Vue v = VUES.computeIfAbsent(id, i -> new Vue());
        if (v.releve >= 0) {
            v = new Vue();
            VUES.put(id, v);
        }
        v.recue = pose;
        v.silence = 0;
        if (v.apres == null) v.avant = v.apres = pose;
    }

    static void finir(int id) {
        Vue v = VUES.get(id);
        if (v != null && v.releve < 0) v.releve = 0;
    }

    static void oublier(int id) {
        VUES.remove(id);
    }

    /** Pose de mon propre ragdoll : directement celle de la simulation. */
    static void mienne(int id, Ragdoll r) {
        Vue v = VUES.get(id);
        if (v == null || v.releve >= 0) VUES.put(id, v = new Vue());
        v.avant = r.avant.clone();
        v.apres = r.etats();
        v.recue = null;
        v.silence = 0;
    }

    static void tick(Minecraft mc) {
        if (mc.level != niveau) {
            niveau = mc.level;
            VUES.clear();
        }
        int moi = mc.player == null ? -1 : mc.player.getId();
        VUES.entrySet().removeIf(en -> {
            Vue v = en.getValue();
            if (v.releve >= 0) return ++v.releve > RELEVE;
            if (en.getKey() == moi) return false;
            v.avant = v.apres;
            if (v.recue != null) v.apres = v.recue;
            if (++v.silence > 80) v.releve = 0;
            return false;
        });
    }

    /** Ce joueur est-il par terre (en ragdoll) ? */
    static boolean parTerre(Entity e) {
        Vue v = VUES.get(e.getId());
        return v != null && v.releve < 0;
    }

    /** Pose interpolée (6 × x, y, z, qx, qy, qz, qw dans le monde) suivie du poids du ragdoll (1 = ragdoll, 0 = debout), ou null. */
    public static double[] pose(int id, float partiel) {
        Vue v = VUES.get(id);
        if (v == null || v.apres == null) return null;
        double[] r = new double[Ragdoll.NB * 7 + 1];
        double f = v.releve >= 0 ? 1 : partiel;
        for (int i = 0; i < Ragdoll.NB; i++) {
            double[] a = v.avant[i], b = v.apres[i];
            for (int k = 0; k < 3; k++) r[i * 7 + k] = a[k] + (b[k] - a[k]) * f;
            double s = a[3] * b[3] + a[4] * b[4] + a[5] * b[5] + a[6] * b[6] < 0 ? -1 : 1, n = 0;
            for (int k = 3; k < 7; k++) {
                double q = a[k] + (b[k] * s - a[k]) * f;
                r[i * 7 + k] = q;
                n += q * q;
            }
            n = Math.sqrt(n);
            for (int k = 3; k < 7; k++) r[i * 7 + k] /= n;
        }
        double p = 1;
        if (v.releve >= 0) {
            p = Math.max(0, 1 - (v.releve + partiel) / RELEVE);
            p = p * p * (3 - 2 * p);
        }
        r[Ragdoll.NB * 7] = p;
        return r;
    }
}
