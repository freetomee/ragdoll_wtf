package fr.freetomee.ragdollwtf.client;

import fr.freetomee.ragdollwtf.EnRagdoll;
import fr.freetomee.ragdollwtf.Obstacles;
import fr.freetomee.ragdollwtf.Reseau;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** Tous les mobs en train de tomber, côté client. */
public final class VuesMobs {
    private static final int RELEVE = 6;

    private static final class Vue {
        final double[] debut;
        final float hauteur;
        double[] caisse;
        PantinMob pantin;
        boolean impossible;
        int releve = -1, silence, vu;

        Vue(double[] debut, float hauteur) {
            this.debut = debut;
            this.hauteur = hauteur;
            this.caisse = debut;
        }
    }

    private static final Map<Integer, Vue> VUES = new HashMap<>();
    private static Object niveau;

    private VuesMobs() {
    }

    private static void couche(Minecraft mc, int id, boolean par_terre) {
        Entity e = mc.level == null ? null : mc.level.getEntity(id);
        if (e instanceof Mob m && ((EnRagdoll) m).ragdollwtf$actif() != par_terre) {
            ((EnRagdoll) m).ragdollwtf$actif(par_terre);
            m.refreshDimensions();
        }
    }

    static void debut(Minecraft mc, Reseau.MobDebut p) {
        VUES.put(p.mob(), new Vue(p.caisse(), p.hauteur()));
        couche(mc, p.mob(), true);
    }

    static void pose(Reseau.MobPose p) {
        Vue v = VUES.get(p.mob());
        if (v == null || v.releve >= 0) return;
        v.caisse = p.caisse();
        v.silence = 0;
    }

    static void fin(Minecraft mc, int id) {
        couche(mc, id, false);
        Vue v = VUES.get(id);
        if (v != null && v.releve < 0) v.releve = 0;
    }

    static void tick(Minecraft mc) {
        if (mc.level != niveau) {
            niveau = mc.level;
            VUES.clear();
        }
        if (mc.level == null) return;
        VUES.entrySet().removeIf(en -> {
            Vue v = en.getValue();
            if (v.releve >= 0) return ++v.releve > RELEVE;
            // hors de portée, mort ou disparu
            if (++v.silence > 40) {
                couche(mc, en.getKey(), false);
                return true;
            }
            // on ne simule que ce qui est à l'écran
            if (v.pantin != null && ++v.vu < 20) v.pantin.tick(v.caisse, Obstacles.collisions(mc.level, null));
            return false;
        });
    }

    public static boolean actif(LivingEntity e) {
        return e instanceof Mob && VUES.containsKey(e.getId());
    }

    /**
     * Appelé pendant le rendu, juste avant de dessiner le mob.
     *
     * @param modele repère du modèle → repère du mob
     */
    public static EtatMob.Pose preparer(int id, float partiel, LivingEntityRenderState s, ModelPart racine, Matrix4f modele) {
        Vue v = VUES.get(id);
        if (v == null || v.impossible) return null;
        if (v.pantin == null) {
            if (v.releve >= 0) return null;
            v.pantin = PantinMob.creer(racine, modele, v.debut, v.hauteur, v.caisse);
            if (v.pantin == null) {
                v.impossible = true;
                return null;
            }
        }
        v.vu = 0;
        float poids = 1;
        if (v.releve >= 0) {
            poids = Math.max(0, 1 - (v.releve + partiel) / RELEVE);
            poids = poids * poids * (3 - 2 * poids);
            partiel = 1;
        }
        Matrix4f inverse = new Matrix4f(modele).invert();
        Map<String, Matrix4f> cibles = new HashMap<>();
        Matrix4f corps = null;
        for (var en : v.pantin.morceaux.entrySet()) {
            Matrix4f m = new Matrix4f(inverse).mul(v.pantin.morceau(en.getValue(), partiel, s.x, s.y, s.z));
            cibles.put(en.getKey(), m);
            if (en.getValue() == 0) corps = new Matrix4f(m).mul(v.pantin.corpsInverse);
        }
        return new EtatMob.Pose(cibles, corps, poids);
    }

    /** Place les parties d'un modèle (le mob lui-même, sa laine, son armure, sa selle...). */
    public static void appliquer(ModelPart racine, EtatMob.Pose pose) {
        appliquer(racine, "", new Matrix4f(), pose, false);
    }

    private static boolean contient(String chemin, EtatMob.Pose pose) {
        if (chemin.isEmpty()) return true;
        for (String c : pose.cibles().keySet()) if (c.startsWith(chemin + "/")) return true;
        return false;
    }

    private static void appliquer(ModelPart p, String chemin, Matrix4f base, EtatMob.Pose pose, boolean accroche) {
        Matrix4f local = PantinMob.local(p);
        Matrix4f cible = pose.cibles().get(chemin);
        if (cible == null && !accroche && !contient(chemin, pose)) {
            // une partie inconnue du ragdoll : elle suit le corps
            cible = new Matrix4f(pose.corps()).mul(base).mul(local);
        }
        if (cible != null) {
            accroche = true;
            Matrix4f voulu = new Matrix4f(base).invert().mul(cible);
            Vector3f t = voulu.getTranslation(new Vector3f()).mul(16);
            Quaternionf q = voulu.getUnnormalizedRotation(new Quaternionf()).normalize();
            if (pose.poids() < 1) {
                t = new Vector3f(p.x, p.y, p.z).lerp(t, pose.poids());
                q = new Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot).slerp(q, pose.poids());
            }
            p.x = t.x;
            p.y = t.y;
            p.z = t.z;
            Rendu.tourner(p, q);
            local = PantinMob.local(p);
        }
        Matrix4f global = new Matrix4f(base).mul(local);
        for (var en : PantinMob.enfants(p).entrySet())
            appliquer(en.getValue(), chemin.isEmpty() ? en.getKey() : chemin + "/" + en.getKey(), global, pose, accroche);
    }
}
