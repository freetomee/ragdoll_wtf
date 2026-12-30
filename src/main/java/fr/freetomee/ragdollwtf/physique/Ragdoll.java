package fr.freetomee.ragdollwtf.physique;

import java.util.List;
import java.util.Random;

/**
 * La poupée de chiffon : des morceaux rigides (6 pour un joueur) reliés par des articulations, qui tombent, roulent et
 * rebondissent contre les vraies boîtes de collision du monde (dynamique par positions).
 * Aucune dépendance à Minecraft : unités en blocs et en ticks.
 */
public final class Ragdoll {
    public static final int TETE = 0, TORSE = 1, BRAS_D = 2, BRAS_G = 3, JAMBE_D = 4, JAMBE_G = 5;
    public static final int NB = 6;
    /** Un pixel du modèle du joueur, en blocs (le joueur est dessiné à 15/16). */
    public static final double PX = 0.9375 / 16;
    /** Hauteur du pivot du modèle au-dessus des pieds (en blocs). */
    public static final double HAUT = 1.501 * 0.9375;

    /** Centre de chaque morceau dans le modèle, en pixels. */
    public static final double[][] CENTRES = {{0, -4, 0}, {0, 6, 0}, {-6, 4, 0}, {6, 4, 0}, {-1.9, 18, 0}, {1.9, 18, 0}};
    /** Pivot vanilla de chaque morceau (ModelPart), en pixels. */
    public static final double[][] PIVOTS = {{0, 0, 0}, {0, 0, 0}, {-5, 2, 0}, {5, 2, 0}, {-1.9, 12, 0}, {1.9, 12, 0}};
    private static final double[][] TAILLES = {{4, 4, 4}, {4, 6, 2}, {2, 6, 2}, {2, 6, 2}, {2, 6, 2}, {2, 6, 2}};
    private static final double[] MASSES = {1.2, 3.2, 0.7, 0.7, 1.3, 1.3};
    /** Pliure maximale de chaque articulation avec le torse (radians). */
    private static final double[] LIMITES = {0.75, 0, 2.5, 2.5, 1.55, 1.55};

    private static final int SOUS_PAS = 12;
    private static final double GRAVITE = 0.08;
    private static final double FROTTEMENT = 0.55;
    private static final double REBOND = 0.22;

    public final Corps[] corps;
    private final Lien[] liens;
    /** Le morceau principal (torse). */
    public final int principal;
    /** État (position + orientation) au tick précédent, pour l'interpolation. */
    public double[][] avant;
    /** Vitesse perdue d'un coup pendant ce tick (0 si aucun choc). */
    public double choc;
    public boolean toucheSol;
    /** 0 = air, 1 = totalement dans un liquide. */
    public double liquide;

    private double chocAvant;
    private final double[] r1 = new double[3], r2 = new double[3], t1 = new double[3], t2 = new double[3], n = new double[3];

    /**
     * Articulation entre deux morceaux.
     *
     * @param ra     point d'attache dans le repère du morceau a (depuis son centre)
     * @param rb     point d'attache dans le repère du morceau b
     * @param repos  orientation de b par rapport à a au repos (x, y, z, w)
     * @param limite pliure maximale autour du repos (radians)
     * @param amorti freinage de la rotation
     */
    public record Lien(int a, int b, double[] ra, double[] rb, double[] repos, double limite, double amorti) {
    }

    /** Ragdoll quelconque (mobs) : les morceaux sont déjà placés dans le monde. */
    public Ragdoll(Corps[] corps, Lien[] liens, int principal) {
        this.corps = corps;
        this.liens = liens;
        this.principal = principal;
        this.avant = etats();
    }

    /**
     * Un mob vu par le serveur : une seule caisse rigide de la taille de son corps, qui bascule et roule.
     *
     * @param l largeur de la boîte de collision
     * @param h hauteur de la boîte de collision
     * @param debout sur deux pattes (zombie) ou à quatre pattes (vache)
     */
    public static Ragdoll caisse(double x, double y, double z, float yaw, double l, double h, boolean debout, double vx, double vy, double vz, double elan, long graine) {
        Random a = new Random(graine);
        // debout (zombie) : une planche ; à quatre pattes (vache) : juste le corps, sans les pattes
        Corps c = debout ? new Corps(l * 0.42, h * 0.47, l * 0.22, 3) : new Corps(l * 0.38, Math.min(h * 0.27, l * 0.42), l * 0.5, 3);
        double t = Math.toRadians(-yaw) / 2;
        c.qy = Math.sin(t);
        c.qw = Math.cos(t);
        c.px = x;
        c.py = y + hauteurCaisse(h, debout);
        c.pz = z;
        double hv = Math.sqrt(vx * vx + vz * vz);
        double dx = hv > 1e-4 ? vx / hv : -Math.sin(Math.toRadians(yaw)), dz = hv > 1e-4 ? vz / hv : Math.cos(Math.toRadians(yaw));
        double spin = 0.13 + elan * 0.55 + a.nextDouble() * 0.05;
        // un peu de roulis pour finir sur le côté
        double roulis = (a.nextBoolean() ? 1 : -1) * (debout ? 0.03 : 0.10 + a.nextDouble() * 0.12);
        c.wx = dz * spin + dx * roulis;
        c.wz = -dx * spin + dz * roulis;
        c.wy = (a.nextDouble() - 0.5) * 0.14;
        // les pieds restent sur place, le haut part en avant
        double bras = hauteurCaisse(h, debout) * spin * 0.8;
        c.vx = vx + dx * bras;
        c.vy = vy;
        c.vz = vz + dz * bras;
        return new Ragdoll(new Corps[]{c}, new Lien[0], 0);
    }

    /** Hauteur du centre de la caisse au-dessus des pieds. */
    public static double hauteurCaisse(double h, boolean debout) {
        return debout ? h * 0.5 : h * 0.62;
    }

    /** Altitude du point le plus bas. */
    public double bas() {
        double m = 1e30;
        for (Corps c : corps)
            for (int k = 0; k < 8; k++) {
                coin(c, k, r1);
                m = Math.min(m, c.py + r1[1]);
            }
        return m;
    }

    /** Tire le morceau principal vers une position et une orientation (les autres suivent en ballottant). */
    public void guider(double[] cible, double[] cibleAvant) {
        Corps c = corps[principal];
        double ex = cible[0] - c.px, ey = cible[1] - c.py, ez = cible[2] - c.pz;
        if (ex * ex + ey * ey + ez * ez > 9) {
            for (Corps m : corps) {
                m.px += ex;
                m.py += ey;
                m.pz += ez;
            }
            avant = etats();
            ex = ey = ez = 0;
        }
        c.vx = cible[0] - cibleAvant[0] + ex * 0.5;
        c.vy = cible[1] - cibleAvant[1] + ey * 0.5 + GRAVITE * 0.5;
        c.vz = cible[2] - cibleAvant[2] + ez * 0.5;
        // rotation qui reste à faire : cible × inverse(actuelle)
        double x = -cible[6] * c.qx + cible[3] * c.qw - cible[4] * c.qz + cible[5] * c.qy;
        double y = -cible[6] * c.qy + cible[4] * c.qw - cible[5] * c.qx + cible[3] * c.qz;
        double z = -cible[6] * c.qz + cible[5] * c.qw - cible[3] * c.qy + cible[4] * c.qx;
        double w = cible[6] * c.qw + cible[3] * c.qx + cible[4] * c.qy + cible[5] * c.qz;
        double s = Math.sqrt(x * x + y * y + z * z);
        double k = s < 1e-6 ? 0 : 2 * Math.atan2(s, Math.abs(w)) / s * (w < 0 ? -1 : 1) * 0.5;
        c.wx = x * k;
        c.wy = y * k;
        c.wz = z * k;
    }

    /**
     * @param yaw   rotation du corps (degrés, comme Minecraft)
     * @param vx    vitesse au moment de la chute
     * @param elan  force du décollage
     */
    public Ragdoll(double x, double y, double z, float yaw, double vx, double vy, double vz, double elan, long graine) {
        Random h = new Random(graine);
        corps = new Corps[NB];
        principal = TORSE;
        liens = new Lien[NB - 1];
        double a = Math.toRadians(180 - yaw) / 2;
        // rotation du joueur (autour de y) puis passage du repère du modèle au monde (demi-tour autour de z)
        double sy = Math.sin(a), cy = Math.cos(a);
        double q0x = sy, q0y = 0, q0z = cy, q0w = 0;
        double hv = Math.sqrt(vx * vx + vz * vz);
        double dx = hv > 1e-4 ? vx / hv : -Math.sin(Math.toRadians(yaw)), dz = hv > 1e-4 ? vz / hv : Math.cos(Math.toRadians(yaw));
        // les pieds restent bloqués, la tête part en avant : rotation autour de l'axe horizontal perpendiculaire
        double spin = 0.10 + elan * 0.55 + h.nextDouble() * 0.05;
        double wx = dz * spin, wz = -dx * spin, wy = (h.nextDouble() - 0.5) * 0.16;
        for (int i = 0; i < NB; i++) {
            Corps c = corps[i] = new Corps(TAILLES[i][0] * PX, TAILLES[i][1] * PX, TAILLES[i][2] * PX, MASSES[i]);
            c.qx = q0x;
            c.qy = q0y;
            c.qz = q0z;
            c.qw = q0w;
            c.versMonde(CENTRES[i][0] * PX, CENTRES[i][1] * PX, CENTRES[i][2] * PX, r1);
            c.px = x + r1[0];
            c.py = y + HAUT + r1[1];
            c.pz = z + r1[2];
            double rx = c.px - x, ry = c.py - y - 0.55, rz = c.pz - z;
            c.vx = vx + wy * rz - wz * ry;
            c.vy = vy + wz * rx - wx * rz;
            c.vz = vz + wx * ry - wy * rx;
            c.wx = wx + (h.nextDouble() - 0.5) * 0.12;
            c.wy = wy + (h.nextDouble() - 0.5) * 0.12;
            c.wz = wz + (h.nextDouble() - 0.5) * 0.12;
            if (i == BRAS_D || i == BRAS_G) {
                // les bras partent devant pour essayer de se rattraper
                c.wx -= dz * (0.25 + h.nextDouble() * 0.2);
                c.wz += dx * (0.25 + h.nextDouble() * 0.2);
            }
        }
        for (int i = 0, n = 0; i < NB; i++) {
            if (i == TORSE) continue;
            double[] p = PIVOTS[i], a0 = CENTRES[TORSE], b0 = CENTRES[i];
            liens[n++] = new Lien(TORSE, i, new double[]{(p[0] - a0[0]) * PX, (p[1] - a0[1]) * PX, (p[2] - a0[2]) * PX},
                    new double[]{(p[0] - b0[0]) * PX, (p[1] - b0[1]) * PX, (p[2] - b0[2]) * PX}, new double[]{0, 0, 0, 1}, LIMITES[i], i == TETE ? 0.45 : 0.16);
        }
        avant = etats();
    }

    /** Positions et orientations des morceaux : x, y, z, qx, qy, qz, qw. */
    public double[][] etats() {
        double[][] e = new double[corps.length][];
        for (int i = 0; i < corps.length; i++) e[i] = corps[i].etat();
        return e;
    }

    public Corps torse() {
        return corps[principal];
    }

    /** Vitesse du centre de gravité. */
    public double[] vitesse() {
        double x = 0, y = 0, z = 0, m = 0;
        for (Corps c : corps) {
            x += c.vx * c.masse;
            y += c.vy * c.masse;
            z += c.vz * c.masse;
            m += c.masse;
        }
        return new double[]{x / m, y / m, z / m};
    }

    /** Agitation générale (sert à savoir quand on peut se relever). */
    public double agitation() {
        double e = 0;
        for (int i = 0; i < corps.length; i++) {
            double[] a = avant[i];
            Corps c = corps[i];
            e = Math.max(e, Math.abs(c.px - a[0]) + Math.abs(c.py - a[1]) + Math.abs(c.pz - a[2]));
        }
        return e;
    }

    public void pousser(double x, double y, double z) {
        for (Corps c : corps) {
            c.vx += x;
            c.vy += y;
            c.vz += z;
        }
    }

    /** Avance d'un tick. */
    public void tick(Collisions monde) {
        double[] v0 = vitesse();
        double x0 = 1e30, y0 = 1e30, z0 = 1e30, x1 = -1e30, y1 = -1e30, z1 = -1e30;
        for (int i = 0; i < corps.length; i++) {
            Corps c = corps[i];
            avant[i] = c.etat();
            double m = 0.12 + Math.sqrt(c.hx * c.hx + c.hy * c.hy + c.hz * c.hz);
            x0 = Math.min(x0, c.px + Math.min(0, c.vx) - m);
            y0 = Math.min(y0, c.py + Math.min(0, c.vy) - m);
            z0 = Math.min(z0, c.pz + Math.min(0, c.vz) - m);
            x1 = Math.max(x1, c.px + Math.max(0, c.vx) + m);
            y1 = Math.max(y1, c.py + Math.max(0, c.vy) + m);
            z1 = Math.max(z1, c.pz + Math.max(0, c.vz) + m);
        }
        List<double[]> boites = monde.boites(x0, y0, z0, x1, y1, z1);
        toucheSol = false;
        double h = 1.0 / SOUS_PAS;
        for (int s = 0; s < SOUS_PAS; s++) sousPas(h, boites);
        double[] v1 = vitesse();
        double g = GRAVITE * (1 - liquide);
        double dx = v1[0] - v0[0], dy = v1[1] - v0[1] + g, dz = v1[2] - v0[2];
        double c = liquide > 0.3 ? 0 : Math.sqrt(dx * dx + dy * dy + dz * dz);
        // un choc s'étale souvent sur deux ticks
        choc = c + chocAvant * 0.6;
        chocAvant = c;
    }

    private void sousPas(double h, List<double[]> boites) {
        double airL = Math.pow(liquide > 0.3 ? 0.80 : 0.985, h), airA = Math.pow(liquide > 0.3 ? 0.80 : 0.96, h);
        double g = GRAVITE * (1 - 0.95 * liquide);
        double[] v2 = new double[corps.length];
        for (int i = 0; i < corps.length; i++) {
            Corps c = corps[i];
            c.retenir();
            c.vy -= g * h;
            c.vx *= airL;
            c.vy *= airL;
            c.vz *= airL;
            c.wx *= airA;
            c.wy *= airA;
            c.wz *= airA;
            c.dvx = c.vx;
            c.dvy = c.vy;
            c.dvz = c.vz;
            v2[i] = Math.sqrt(c.vx * c.vx + c.vy * c.vy + c.vz * c.vz);
            c.px += c.vx * h;
            c.py += c.vy * h;
            c.pz += c.vz * h;
            c.pivoter(c.wx * h, c.wy * h, c.wz * h);
        }
        for (int it = 0; it < 3; it++) {
            for (Lien l : liens) articulation(l);
            for (int i = 0; i < corps.length; i++) contacts(corps[i], boites);
        }
        for (int i = 0; i < corps.length; i++) {
            Corps c = corps[i];
            c.vx = (c.px - c.ax) / h;
            c.vy = (c.py - c.ay) / h;
            c.vz = (c.pz - c.az) / h;
            double dx = -c.qw * c.aqx + c.qx * c.aqw - c.qy * c.aqz + c.qz * c.aqy;
            double dy = -c.qw * c.aqy + c.qy * c.aqw - c.qz * c.aqx + c.qx * c.aqz;
            double dz = -c.qw * c.aqz + c.qz * c.aqw - c.qx * c.aqy + c.qy * c.aqx;
            double dw = c.qw * c.aqw + c.qx * c.aqx + c.qy * c.aqy + c.qz * c.aqz;
            double k = (dw < 0 ? -2 : 2) / h;
            c.wx = dx * k;
            c.wy = dy * k;
            c.wz = dz * k;
            // sortir d'un bloc ne doit pas propulser
            double v = Math.sqrt(c.vx * c.vx + c.vy * c.vy + c.vz * c.vz), max = v2[i] * 1.25 + 0.12;
            if (v > max) {
                c.vx *= max / v;
                c.vy *= max / v;
                c.vz *= max / v;
            }
            double w = Math.sqrt(c.wx * c.wx + c.wy * c.wy + c.wz * c.wz);
            if (w > 1.4) {
                c.wx *= 1.4 / w;
                c.wy *= 1.4 / w;
                c.wz *= 1.4 / w;
            }
        }
        for (int i = 0; i < corps.length; i++) rebonds(corps[i], h, boites);
        // amortissement des articulations : les membres ballottent sans tourner en hélice
        for (Lien l : liens) {
            Corps t = corps[l.a], c = corps[l.b];
            double k = Math.min(1, l.amorti * h);
            c.wx += (t.wx - c.wx) * k;
            c.wy += (t.wy - c.wy) * k;
            c.wz += (t.wz - c.wz) * k;
        }
    }

    private void articulation(Lien l0) {
        Corps a = corps[l0.a], b = corps[l0.b];
        a.versMonde(l0.ra[0], l0.ra[1], l0.ra[2], r1);
        b.versMonde(l0.rb[0], l0.rb[1], l0.rb[2], r2);
        double dx = b.px + r2[0] - a.px - r1[0], dy = b.py + r2[1] - a.py - r1[1], dz = b.pz + r2[2] - a.pz - r1[2];
        double c = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (c > 1e-9) {
            double nx = dx / c, ny = dy / c, nz = dz / c;
            double w = poids(a, r1, nx, ny, nz) + poids(b, r2, nx, ny, nz);
            double l = c / w;
            appliquer(a, r1, nx * l, ny * l, nz * l);
            appliquer(b, r2, -nx * l, -ny * l, -nz * l);
        }
        // limite de pliure : rotation par rapport à la position de repos
        double[] e = l0.repos;
        double ax = a.qw * e[0] + a.qx * e[3] + a.qy * e[2] - a.qz * e[1];
        double ay = a.qw * e[1] + a.qy * e[3] + a.qz * e[0] - a.qx * e[2];
        double az = a.qw * e[2] + a.qz * e[3] + a.qx * e[1] - a.qy * e[0];
        double aw = a.qw * e[3] - a.qx * e[0] - a.qy * e[1] - a.qz * e[2];
        double x = b.qx * aw - b.qw * ax - b.qy * az + b.qz * ay;
        double y = b.qy * aw - b.qw * ay - b.qz * ax + b.qx * az;
        double z = b.qz * aw - b.qw * az - b.qx * ay + b.qy * ax;
        double q = b.qw * aw + b.qx * ax + b.qy * ay + b.qz * az;
        if (q < 0) {
            x = -x;
            y = -y;
            z = -z;
            q = -q;
        }
        double s = Math.sqrt(x * x + y * y + z * z);
        double angle = 2 * Math.atan2(s, q);
        if (angle > l0.limite && s > 1e-9) {
            double nx = x / s, ny = y / s, nz = z / s;
            a.inverseInertie(nx, ny, nz, t1);
            b.inverseInertie(nx, ny, nz, t2);
            double wa = t1[0] * nx + t1[1] * ny + t1[2] * nz, wb = t2[0] * nx + t2[1] * ny + t2[2] * nz;
            double l = (angle - l0.limite) * 0.6 / (wa + wb);
            a.pivoter(t1[0] * l, t1[1] * l, t1[2] * l);
            b.pivoter(-t2[0] * l, -t2[1] * l, -t2[2] * l);
        }
    }

    private double poids(Corps c, double[] r, double nx, double ny, double nz) {
        double x = r[1] * nz - r[2] * ny, y = r[2] * nx - r[0] * nz, z = r[0] * ny - r[1] * nx;
        c.inverseInertie(x, y, z, t1);
        return c.iMasse + t1[0] * x + t1[1] * y + t1[2] * z;
    }

    private void appliquer(Corps c, double[] r, double x, double y, double z) {
        c.px += x * c.iMasse;
        c.py += y * c.iMasse;
        c.pz += z * c.iMasse;
        c.inverseInertie(r[1] * z - r[2] * y, r[2] * x - r[0] * z, r[0] * y - r[1] * x, t1);
        c.pivoter(t1[0], t1[1], t1[2]);
    }

    private void contacts(Corps c, List<double[]> boites) {
        double m = Math.sqrt(c.hx * c.hx + c.hy * c.hy + c.hz * c.hz);
        if (!proche(c, m, boites)) return;
        for (int k = 0; k < 12; k++) {
            coin(c, k, r1);
            double d = penetration(boites, c.px + r1[0], c.py + r1[1], c.pz + r1[2], n);
            if (d <= 0) continue;
            double nx = n[0], ny = n[1], nz = n[2];
            if (ny > 0.5) toucheSol = true;
            double l = Math.min(d, 0.06) / poids(c, r1, nx, ny, nz);
            appliquer(c, r1, nx * l, ny * l, nz * l);
            // frottement : on annule (en partie) le glissement du point depuis le début du sous-pas
            coin(c, k, r1);
            coinAvant(c, k, r2);
            double gx = c.px + r1[0] - c.ax - r2[0], gy = c.py + r1[1] - c.ay - r2[1], gz = c.pz + r1[2] - c.az - r2[2];
            double gn = gx * nx + gy * ny + gz * nz;
            gx -= gn * nx;
            gy -= gn * ny;
            gz -= gn * nz;
            double g = Math.sqrt(gx * gx + gy * gy + gz * gz);
            if (g > 1e-9) {
                gx /= g;
                gy /= g;
                gz /= g;
                double lf = Math.min(g / poids(c, r1, gx, gy, gz), FROTTEMENT * l);
                appliquer(c, r1, -gx * lf, -gy * lf, -gz * lf);
            }
        }
    }

    private boolean proche(Corps c, double m, List<double[]> boites) {
        for (double[] b : boites)
            if (c.px + m > b[0] && c.px - m < b[3] && c.py + m > b[1] && c.py - m < b[4] && c.pz + m > b[2] && c.pz - m < b[5]) return true;
        return false;
    }

    /** Petit rebond des points qui viennent de taper. */
    private void rebonds(Corps c, double h, List<double[]> boites) {
        double m = Math.sqrt(c.hx * c.hx + c.hy * c.hy + c.hz * c.hz) + 0.01;
        if (!proche(c, m, boites)) return;
        for (int k = 0; k < 8; k++) {
            coin(c, k, r1);
            coinAvant(c, k, r2);
            double d = penetration(boites, c.px + r1[0], c.py + r1[1] - 0.004, c.pz + r1[2], n);
            if (d <= 0) continue;
            double nx = n[0], ny = n[1], nz = n[2];
            double vn = (c.vx + c.wy * r1[2] - c.wz * r1[1]) * nx + (c.vy + c.wz * r1[0] - c.wx * r1[2]) * ny + (c.vz + c.wx * r1[1] - c.wy * r1[0]) * nz;
            // vitesse d'arrivée approchée du choc de ce tick
            double arrivee = Math.max(0, chocLocal(c, nx, ny, nz));
            double voulu = arrivee > 0.18 ? arrivee * REBOND : 0;
            if (vn < voulu) {
                double j = (voulu - vn) * 0.5 / poids(c, r1, nx, ny, nz);
                c.vx += nx * j * c.iMasse;
                c.vy += ny * j * c.iMasse;
                c.vz += nz * j * c.iMasse;
                c.inverseInertie((r1[1] * nz - r1[2] * ny) * j, (r1[2] * nx - r1[0] * nz) * j, (r1[0] * ny - r1[1] * nx) * j, t1);
                c.wx += t1[0];
                c.wy += t1[1];
                c.wz += t1[2];
            }
        }
    }

    private double chocLocal(Corps c, double nx, double ny, double nz) {
        return -(c.dvx * nx + c.dvy * ny + c.dvz * nz);
    }

    private static void coin(Corps c, int k, double[] r) {
        double[] l = COINS[k];
        c.versMonde(l[0] * c.hx, l[1] * c.hy, l[2] * c.hz, r);
    }

    private static void coinAvant(Corps c, int k, double[] r) {
        double[] l = COINS[k];
        Corps.tourner(c.aqx, c.aqy, c.aqz, c.aqw, l[0] * c.hx, l[1] * c.hy, l[2] * c.hz, r);
    }

    /** Les 8 coins, plus le milieu des 4 grandes arêtes (pour bien s'accrocher aux angles des blocs). */
    private static final double[][] COINS = {
            {-1, -1, -1}, {1, -1, -1}, {-1, 1, -1}, {1, 1, -1}, {-1, -1, 1}, {1, -1, 1}, {-1, 1, 1}, {1, 1, 1},
            {-1, 0, -1}, {1, 0, -1}, {-1, 0, 1}, {1, 0, 1}};

    /** Profondeur d'un point dans le décor et direction de sortie (en ignorant les faces collées à un autre bloc). */
    static double penetration(List<double[]> boites, double x, double y, double z, double[] n) {
        double mieux = -1, secours = -1;
        double[] ns = null;
        for (double[] b : boites) {
            if (x <= b[0] || x >= b[3] || y <= b[1] || y >= b[4] || z <= b[2] || z >= b[5]) continue;
            for (int f = 0; f < 6; f++) {
                double d;
                double ex = x, ey = y, ez = z, nx = 0, ny = 0, nz = 0;
                switch (f) {
                    case 0 -> { d = b[4] - y; ey = b[4] + 1e-4; ny = 1; }
                    case 1 -> { d = x - b[0]; ex = b[0] - 1e-4; nx = -1; }
                    case 2 -> { d = b[3] - x; ex = b[3] + 1e-4; nx = 1; }
                    case 3 -> { d = z - b[2]; ez = b[2] - 1e-4; nz = -1; }
                    case 4 -> { d = b[5] - z; ez = b[5] + 1e-4; nz = 1; }
                    default -> { d = y - b[1]; ey = b[1] - 1e-4; ny = -1; }
                }
                if (dedans(boites, ex, ey, ez)) {
                    if (f == 0 && (secours < 0 || d < secours)) {
                        secours = d;
                        ns = new double[]{0, 1, 0};
                    }
                    continue;
                }
                if (mieux < 0 || d < mieux) {
                    mieux = d;
                    n[0] = nx;
                    n[1] = ny;
                    n[2] = nz;
                }
            }
        }
        if (mieux < 0 && ns != null) {
            n[0] = ns[0];
            n[1] = ns[1];
            n[2] = ns[2];
            return secours;
        }
        return mieux;
    }

    private static boolean dedans(List<double[]> boites, double x, double y, double z) {
        for (double[] b : boites) if (x > b[0] && x < b[3] && y > b[1] && y < b[4] && z > b[2] && z < b[5]) return true;
        return false;
    }
}
