package fr.freetomee.ragdollwtf.physique;

/**
 * Un morceau rigide du joueur (tête, torse, bras, jambe).
 * Les axes locaux sont ceux du modèle de Minecraft (y vers le bas), en blocs.
 */
public final class Corps {
    /** Centre, orientation (local → monde), vitesses linéaire et angulaire (par tick). */
    public double px, py, pz;
    public double qx, qy, qz, qw = 1;
    public double vx, vy, vz;
    public double wx, wy, wz;

    /** Vitesse juste avant le sous-pas (pour les rebonds). */
    double dvx, dvy, dvz;

    double ax, ay, az;
    double aqx, aqy, aqz, aqw;

    /** Demi-tailles et inverses de la masse et de l'inertie (axes locaux). */
    final double hx, hy, hz;
    final double masse, iMasse;
    final double iix, iiy, iiz;

    public Corps(double hx, double hy, double hz, double masse) {
        this.hx = hx;
        this.hy = hy;
        this.hz = hz;
        this.masse = masse;
        this.iMasse = 1 / masse;
        // inertie d'une boîte, un peu gonflée pour la stabilité
        double k = masse / 3 * 1.6;
        this.iix = 1 / (k * (hy * hy + hz * hz));
        this.iiy = 1 / (k * (hx * hx + hz * hz));
        this.iiz = 1 / (k * (hx * hx + hy * hy));
    }

    /** Vecteur local → monde. */
    public void versMonde(double x, double y, double z, double[] r) {
        tourner(qx, qy, qz, qw, x, y, z, r);
    }

    public static void tourner(double qx, double qy, double qz, double qw, double x, double y, double z, double[] r) {
        double tx = 2 * (qy * z - qz * y), ty = 2 * (qz * x - qx * z), tz = 2 * (qx * y - qy * x);
        r[0] = x + qw * tx + (qy * tz - qz * ty);
        r[1] = y + qw * ty + (qz * tx - qx * tz);
        r[2] = z + qw * tz + (qx * ty - qy * tx);
    }

    /** Inverse de l'inertie appliqué à un vecteur du monde. */
    void inverseInertie(double x, double y, double z, double[] r) {
        tourner(-qx, -qy, -qz, qw, x, y, z, r);
        tourner(qx, qy, qz, qw, r[0] * iix, r[1] * iiy, r[2] * iiz, r);
    }

    /** Petite rotation (vecteur du monde). */
    void pivoter(double x, double y, double z) {
        double n = Math.sqrt(x * x + y * y + z * z);
        if (n > 0.5) {
            double s = 0.5 / n;
            x *= s;
            y *= s;
            z *= s;
        }
        double nx = qx + 0.5 * (x * qw + y * qz - z * qy);
        double ny = qy + 0.5 * (y * qw + z * qx - x * qz);
        double nz = qz + 0.5 * (z * qw + x * qy - y * qx);
        double nw = qw - 0.5 * (x * qx + y * qy + z * qz);
        double l = 1 / Math.sqrt(nx * nx + ny * ny + nz * nz + nw * nw);
        qx = nx * l;
        qy = ny * l;
        qz = nz * l;
        qw = nw * l;
    }

    public void placer(double[] e) {
        px = e[0];
        py = e[1];
        pz = e[2];
        qx = e[3];
        qy = e[4];
        qz = e[5];
        qw = e[6];
    }

    void retenir() {
        ax = px;
        ay = py;
        az = pz;
        aqx = qx;
        aqy = qy;
        aqz = qz;
        aqw = qw;
    }

    public double[] etat() {
        return new double[]{px, py, pz, qx, qy, qz, qw};
    }
}
