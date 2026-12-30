package fr.freetomee.ragdollwtf.client;

import fr.freetomee.ragdollwtf.mixin.client.ModelPartAccessor;
import fr.freetomee.ragdollwtf.physique.Corps;
import fr.freetomee.ragdollwtf.physique.Ragdoll;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Le ragdoll d'un mob, fabriqué tout seul à partir de son modèle : chaque grosse partie (tête, pattes, ailes, queue...)
 * devient un morceau rigide accroché au corps, et le corps suit la caisse simulée par le serveur.
 */
final class PantinMob {
    private static final String[] MEMBRES = {"head", "neck", "leg", "arm", "wing", "tail", "body", "torso", "tentacle", "foot", "feet", "hand", "fin",
            "claw", "segment", "cube", "part", "jaw", "trunk", "rod", "bone"};
    private static final int MAX = 16;

    private static final class Noeud {
        ModelPart part;
        String chemin, nom;
        Matrix4f global;
        Noeud parent;
        float volume;
        boolean haut;
        float x0 = 1e9f, y0 = 1e9f, z0 = 1e9f, x1 = -1e9f, y1 = -1e9f, z1 = -1e9f;
        int indice = -1;
    }

    final Ragdoll ragdoll;
    /** Chemin dans le modèle → numéro du morceau. */
    final Map<String, Integer> morceaux = new HashMap<>();
    /** Repère de la partie du modèle → repère du morceau. */
    final Matrix4f[] decalages;
    /** Inverse de la position du corps dans le modèle au moment de la chute. */
    final Matrix4f corpsInverse;
    /** Corps par rapport à la caisse du serveur : position puis orientation. */
    private final double[] relatif;
    private double[] cible;

    static Matrix4f local(ModelPart p) {
        return new Matrix4f().translation(p.x / 16, p.y / 16, p.z / 16).rotateZYX(p.zRot, p.yRot, p.xRot).scale(p.xScale, p.yScale, p.zScale);
    }

    static Map<String, ModelPart> enfants(ModelPart p) {
        return ((ModelPartAccessor) (Object) p).ragdollwtf$enfants();
    }

    private static List<ModelPart.Cube> cubes(ModelPart p) {
        return ((ModelPartAccessor) (Object) p).ragdollwtf$cubes();
    }

    private static void explorer(ModelPart p, String chemin, String nom, Matrix4f base, Noeud parent, List<Noeud> liste) {
        if (!p.visible) return;
        Noeud n = new Noeud();
        n.part = p;
        n.chemin = chemin;
        n.nom = nom;
        n.parent = parent;
        n.global = new Matrix4f(base).mul(local(p));
        if (!p.skipDraw) for (ModelPart.Cube c : cubes(p)) {
            n.volume += Math.max(0.3f, c.maxX - c.minX) * Math.max(0.3f, c.maxY - c.minY) * Math.max(0.3f, c.maxZ - c.minZ);
            n.x0 = Math.min(n.x0, c.minX);
            n.y0 = Math.min(n.y0, c.minY);
            n.z0 = Math.min(n.z0, c.minZ);
            n.x1 = Math.max(n.x1, c.maxX);
            n.y1 = Math.max(n.y1, c.maxY);
            n.z1 = Math.max(n.z1, c.maxZ);
        }
        liste.add(n);
        enfants(p).forEach((k, e) -> explorer(e, chemin.isEmpty() ? k : chemin + "/" + k, k, n.global, n, liste));
    }

    private static boolean membre(String nom) {
        for (String m : MEMBRES) if (nom.contains(m)) return true;
        return false;
    }

    /** Pour choisir le corps : la plus grosse partie, en préférant ce qui s'appelle « body » à la tête. */
    private static float importance(Noeud n) {
        return n.volume * (n.nom.contains("body") || n.nom.contains("torso") ? 4 : n.nom.contains("head") ? 0.3f : 1);
    }

    /**
     * @param modele  repère du modèle → repère du mob (rotation du corps, échelle...)
     * @param debut   caisse du serveur au début de la chute
     * @param hauteur hauteur du centre de la caisse au-dessus des pieds
     * @param caisse  caisse du serveur maintenant
     * @return null si le modèle n'a rien d'utilisable
     */
    static PantinMob creer(ModelPart racine, Matrix4f modele, double[] debut, float hauteur, double[] caisse) {
        List<Noeud> tous = new ArrayList<>();
        explorer(racine, "", "", new Matrix4f(), null, tous);
        float total = 0;
        for (Noeud n : tous) total += n.volume;
        if (tous.isEmpty() || total <= 0) return null;
        // la vraie racine : on saute les parties vides à un seul enfant
        Noeud r = tous.get(0);
        while (r.volume == 0) {
            Noeud seul = null;
            int nb = 0;
            for (Noeud n : tous)
                if (n.parent == r) {
                    seul = n;
                    nb++;
                }
            if (nb != 1) break;
            r = seul;
        }
        List<Noeud> choix = new ArrayList<>();
        for (Noeud n : tous) {
            n.haut = n == r || n.parent == r;
            if (n.volume > 0 && (n.haut && n.volume >= 0.08f * total || membre(n.nom) && n.volume >= 0.004f * total)) choix.add(n);
        }
        if (choix.isEmpty()) tous.stream().max(Comparator.comparingDouble(n -> n.volume)).ifPresent(choix::add);
        choix.sort(Comparator.comparingDouble(n -> -importance(n)));
        if (choix.size() > MAX) choix = new ArrayList<>(choix.subList(0, MAX));
        return new PantinMob(choix, modele, debut, hauteur, caisse);
    }

    private PantinMob(List<Noeud> choix, Matrix4f modele, double[] debut, float hauteur, double[] caisse) {
        int nb = choix.size();
        Corps[] corps = new Corps[nb];
        decalages = new Matrix4f[nb];
        double[][] rel = new double[nb][];
        double[][] repos = new double[nb][];
        Vector3f[] pivots = new Vector3f[nb];
        Noeud principal = choix.get(0);
        corpsInverse = new Matrix4f(principal.global).invert();
        double[] v = new double[3];
        for (int i = 0; i < nb; i++) {
            Noeud n = choix.get(i);
            n.indice = i;
            morceaux.put(n.chemin, i);
            Matrix4f m = new Matrix4f(modele).mul(n.global);
            Vector3f echelle = m.getScale(new Vector3f()).div(16);
            Quaternionf q = m.getUnnormalizedRotation(new Quaternionf()).normalize();
            Vector3f centre = m.transformPosition(new Vector3f((n.x0 + n.x1) / 32, (n.y0 + n.y1) / 32, (n.z0 + n.z1) / 32));
            pivots[i] = m.getTranslation(new Vector3f());
            decalages[i] = new Matrix4f().translation(centre).rotate(q).invert().mul(m);
            // les parties très fines (nageoires, ailes...) gardent un peu d'épaisseur, sinon la physique s'emballe
            double mini = Math.max(0.02, 0.18 * Math.max((n.x1 - n.x0) * echelle.x, Math.max((n.y1 - n.y0) * echelle.y, (n.z1 - n.z0) * echelle.z)) / 2);
            Corps c = corps[i] = new Corps(Math.max(mini, (n.x1 - n.x0) / 2 * echelle.x), Math.max(mini, (n.y1 - n.y0) / 2 * echelle.y),
                    Math.max(mini, (n.z1 - n.z0) / 2 * echelle.z), 3 * Math.max(0.12, Math.min(1, n.volume / principal.volume)));
            repos[i] = new double[]{centre.x, centre.y, centre.z, q.x, q.y, q.z, q.w};
            // position par rapport à la caisse au repos, puis là où est la caisse maintenant
            Corps.tourner(-debut[3], -debut[4], -debut[5], debut[6], centre.x, centre.y - hauteur, centre.z, v);
            double[] o = produit(-debut[3], -debut[4], -debut[5], debut[6], q.x, q.y, q.z, q.w);
            rel[i] = new double[]{v[0], v[1], v[2], o[0], o[1], o[2], o[3]};
            c.placer(composer(caisse, rel[i]));
        }
        relatif = rel[0];
        cible = composer(caisse, relatif);
        List<Ragdoll.Lien> liens = new ArrayList<>();
        for (int i = 1; i < nb; i++) {
            Noeud n = choix.get(i), p = n.parent;
            while (p != null && p.indice < 0) p = p.parent;
            int a = p == null ? 0 : p.indice;
            Vector3f pivot = pivots[i];
            // si le corps est lui-même accroché à cette partie, l'articulation est au pivot du corps
            if (p == null) for (Noeud x = principal.parent; x != null; x = x.parent) if (x == n) pivot = pivots[0];
            boolean tete = n.nom.contains("head") || n.nom.contains("neck");
            boolean souple = n.nom.contains("leg") || n.nom.contains("arm") || n.nom.contains("wing") || n.nom.contains("tail") || n.nom.contains("tentacle");
            liens.add(new Ragdoll.Lien(a, i, attache(repos[a], pivot), attache(repos[i], pivot),
                    produit(-repos[a][3], -repos[a][4], -repos[a][5], repos[a][6], repos[i][3], repos[i][4], repos[i][5], repos[i][6]),
                    tete ? 0.75 : souple ? 1.3 : 0.4, tete ? 0.45 : 0.2));
        }
        ragdoll = new Ragdoll(corps, liens.toArray(new Ragdoll.Lien[0]), 0);
    }

    private static double[] attache(double[] repos, Vector3f pivot) {
        double[] r = new double[3];
        Corps.tourner(-repos[3], -repos[4], -repos[5], repos[6], pivot.x - repos[0], pivot.y - repos[1], pivot.z - repos[2], r);
        return r;
    }

    private static double[] produit(double ax, double ay, double az, double aw, double bx, double by, double bz, double bw) {
        return new double[]{aw * bx + ax * bw + ay * bz - az * by, aw * by + ay * bw + az * bx - ax * bz,
                aw * bz + az * bw + ax * by - ay * bx, aw * bw - ax * bx - ay * by - az * bz};
    }

    private static double[] composer(double[] a, double[] b) {
        double[] v = new double[3];
        Corps.tourner(a[3], a[4], a[5], a[6], b[0], b[1], b[2], v);
        double[] q = produit(a[3], a[4], a[5], a[6], b[3], b[4], b[5], b[6]);
        return new double[]{a[0] + v[0], a[1] + v[1], a[2] + v[2], q[0], q[1], q[2], q[3]};
    }

    /** Avance d'un tick : le corps suit la caisse du serveur. */
    void tick(double[] caisse, fr.freetomee.ragdollwtf.physique.Collisions monde) {
        double[] c = composer(caisse, relatif);
        ragdoll.guider(c, cible);
        cible = c;
        ragdoll.tick(monde);
    }

    /** Position interpolée d'un morceau, par rapport au point donné. */
    Matrix4f morceau(int i, float partiel, double ex, double ey, double ez) {
        double[] a = ragdoll.avant[i], b = ragdoll.corps[i].etat();
        double s = a[3] * b[3] + a[4] * b[4] + a[5] * b[5] + a[6] * b[6] < 0 ? -1 : 1;
        float[] q = new float[4];
        for (int k = 0; k < 4; k++) q[k] = (float) (a[3 + k] + (b[3 + k] * s - a[3 + k]) * partiel);
        return new Matrix4f().translation((float) (a[0] + (b[0] - a[0]) * partiel - ex), (float) (a[1] + (b[1] - a[1]) * partiel - ey), (float) (a[2] + (b[2] - a[2]) * partiel - ez))
                .rotate(new Quaternionf(q[0], q[1], q[2], q[3]).normalize()).mul(decalages[i]);
    }
}
