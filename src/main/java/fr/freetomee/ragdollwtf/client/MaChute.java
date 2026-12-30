package fr.freetomee.ragdollwtf.client;

import fr.freetomee.ragdollwtf.EnRagdoll;
import fr.freetomee.ragdollwtf.Reseau;
import fr.freetomee.ragdollwtf.physique.Ragdoll;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Ma propre chute : simulation du ragdoll, déplacement du joueur avec lui, caméra, et chocs envoyés au serveur. */
public final class MaChute {
    /** Demi-hauteur de la petite boîte de collision du joueur en ragdoll. */
    private static final double DEMI = 0.3;
    private static final float CHOC_MIN = 0.24f;

    private static Ragdoll ragdoll;
    private static LocalPlayer joueur;
    private static int age, calme;
    private static boolean avance, premierChoc;
    private static float chocMax;
    private static int chocAttente, chocRepos;
    private static CameraType camera;

    private MaChute() {
    }

    public static boolean enCours() {
        return ragdoll != null;
    }

    public static Ragdoll ragdoll() {
        return ragdoll;
    }

    /**
     * On se vautre.
     *
     * @param message    affiché au-dessus de la barre d'action
     * @param percute    identifiant du joueur dans lequel on est rentré, ou -1
     */
    static void lancer(Minecraft mc, Component message, double vx, double vy, double vz, double elan, int percute, double pvx, double pvz) {
        LocalPlayer p = mc.player;
        if (p == null || ragdoll != null || !ClientPlayNetworking.canSend(Reseau.Debut.TYPE)) return;
        joueur = p;
        ragdoll = new Ragdoll(p.getX(), p.getY(), p.getZ(), p.yBodyRot, vx, vy, vz, elan, p.getRandom().nextLong());
        age = calme = 0;
        premierChoc = false;
        chocMax = 0;
        chocAttente = chocRepos = 0;
        ((EnRagdoll) p).ragdollwtf$actif(true);
        ClientPlayNetworking.send(new Reseau.Debut(percute, (float) pvx, (float) pvz));
        Vues.mienne(p.getId(), ragdoll);
        camera = mc.options.getCameraType();
        if (camera.isFirstPerson()) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        mc.gui.setOverlayMessage(message, false);
        AutoTest.message = message.getString();
    }

    /** Appelé à la place du déplacement normal du joueur (DeplacementMixin). */
    public static boolean deplacer(Player p) {
        if (ragdoll == null || p != joueur) return false;
        avancer(p);
        return true;
    }

    private static void avancer(Player p) {
        avance = true;
        Level l = p.level();
        var torse = ragdoll.torse();
        ragdoll.liquide = l.getFluidState(BlockPos.containing(torse.px, torse.py + 0.1, torse.pz)).isEmpty() ? 0 : 1;
        ragdoll.tick((x0, y0, z0, x1, y1, z1) -> boites(p, x0, y0, z0, x1, y1, z1));
        // le joueur suit son torse
        Vec3 cible = new Vec3(torse.px, torse.py - DEMI, torse.pz);
        Vec3 pas = cible.subtract(p.position());
        double[] v = ragdoll.vitesse();
        p.setDeltaMovement(pas);
        p.move(MoverType.SELF, pas);
        if (p.position().distanceToSqr(cible) > 1.2 && l.noCollision(p, p.getBoundingBox().move(cible.subtract(p.position())))) p.setPos(cible);
        p.setDeltaMovement(v[0], v[1], v[2]);
        Vues.mienne(p.getId(), ragdoll);
    }

    private static List<double[]> boites(Player p, double x0, double y0, double z0, double x1, double y1, double z1) {
        List<double[]> r = new ArrayList<>();
        for (var forme : p.level().getBlockCollisions(p, new AABB(x0, y0, z0, x1, y1, z1)))
            for (AABB b : forme.toAabbs()) r.add(new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ});
        return r;
    }

    static void tick(Minecraft mc) {
        if (ragdoll == null) return;
        // réapparition, changement de monde...
        if (mc.player != joueur || mc.level == null) {
            arreter(mc, false);
            return;
        }
        if (!avance) avancer(joueur);
        avance = false;
        if (joueur.isPassenger() || joueur.isSpectator() || joueur.isSleeping()) {
            arreter(mc, true);
            return;
        }
        age++;
        if (!joueur.isAlive()) return;
        ClientPlayNetworking.send(new Reseau.MaPose(ragdoll.etats()));
        chocs();
        boolean tranquille = ragdoll.liquide > 0.5 ? age > 8 : ragdoll.agitation() < 0.03 && ragdoll.toucheSol;
        calme = tranquille ? calme + 1 : 0;
        if (age >= 14 && calme >= 7 || age > 400 && ragdoll.toucheSol) arreter(mc, true);
    }

    /** Un choc s'étale sur quelques ticks : on n'envoie que le plus fort. */
    private static void chocs() {
        if (chocRepos > 0) chocRepos--;
        float c = (float) ragdoll.choc;
        if (!premierChoc && age > 3 && ragdoll.toucheSol) {
            // le premier contact avec le sol fait toujours mal
            premierChoc = true;
            c = Math.max(c, 0.3f);
        }
        if (chocAttente > 0) {
            chocMax = Math.max(chocMax, c);
            if (--chocAttente == 0) {
                ClientPlayNetworking.send(new Reseau.Choc(chocMax));
                chocMax = 0;
                chocRepos = 8;
            }
        } else if (c > CHOC_MIN && chocRepos == 0) {
            chocMax = c;
            chocAttente = 2;
        }
    }

    private static void arreter(Minecraft mc, boolean seRelever) {
        LocalPlayer p = joueur;
        ragdoll = null;
        joueur = null;
        if (p != null) {
            ((EnRagdoll) p).ragdollwtf$actif(false);
            if (seRelever) Vues.finir(p.getId());
            else Vues.oublier(p.getId());
        }
        if (mc.level != null && ClientPlayNetworking.canSend(Reseau.Fin.TYPE)) ClientPlayNetworking.send(new Reseau.Fin());
        if (camera != null && camera.isFirstPerson() && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(camera);
        camera = null;
        if (seRelever && p != null) Detecteur.releve(p);
    }
}
