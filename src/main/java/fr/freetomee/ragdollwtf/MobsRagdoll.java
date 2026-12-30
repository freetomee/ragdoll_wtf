package fr.freetomee.ragdollwtf;

import fr.freetomee.ragdollwtf.physique.Corps;
import fr.freetomee.ragdollwtf.physique.Ragdoll;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Tous les mobs trébuchent aussi, avec les mêmes règles que les joueurs.
 * Le serveur fait basculer et rouler une caisse à leur taille ; chaque client y accroche le vrai modèle du mob.
 */
public final class MobsRagdoll {
    private static final double MARCHE = 0.05, COURSE = 0.2;
    /** Les mobs trop loin des joueurs ne trébuchent pas (personne ne les voit). */
    private static final double DISTANCE = 64;
    /** Temps avant de pouvoir retomber (ticks), pour qu'ils arrivent quand même à avancer. */
    private static final int REPIT = 20;
    /** En dessous de ce choc, un mob ne se blesse pas : sinon tous les animaux finiraient par mourir tout seuls. */
    private static final double CHOC_MIN = 0.6;

    /** Suivi d'un mob, gardé dans l'entité elle-même (MobMixin). */
    public static final class Suivi {
        private boolean solAvant, saut = true;
        private double ySol, vAvant, dxAvant, dzAvant;
        private int repit = 20;
        private final Set<Object> ignores = new HashSet<>();
        Ragdoll ragdoll;
        private int age, calme, repos;
        private Vec3 attendu;
    }

    public interface Suivable {
        Suivi ragdollwtf$suivi();
    }

    /** Statistiques pour les tests. */
    public static int chutes;

    private MobsRagdoll() {
    }

    private static Suivi suivi(Mob m) {
        return ((Suivable) m).ragdollwtf$suivi();
    }

    public static boolean parTerre(Mob m) {
        return ((EnRagdoll) m).ragdollwtf$actif();
    }

    /** À la fin du tick de chaque mob, côté serveur. */
    public static void tick(Mob m) {
        if (!(m.level() instanceof ServerLevel l)) return;
        Suivi s = suivi(m);
        if (s.ragdoll != null) {
            avancer(l, m, s);
            return;
        }
        if (s.repit > 0) s.repit--;
        double dx = m.getX() - m.xo, dz = m.getZ() - m.zo, v = Math.sqrt(dx * dx + dz * dz);
        boolean sol = m.onGround();
        if (!sol && s.solAvant) s.saut = m.getDeltaMovement().y > 0.1;
        if ((v > MARCHE || s.vAvant > COURSE) && v < 3 && s.repit == 0 && !impossible(m) && l.hasNearbyAlivePlayer(m.getX(), m.getY(), m.getZ(), DISTANCE)) chercher(l, m, s, dx, dz, v, sol);
        if (sol) {
            s.ySol = m.getY();
            s.saut = false;
        }
        s.solAvant = sol;
        s.vAvant = v;
        s.dxAvant = dx;
        s.dzAvant = dz;
    }

    private static boolean impossible(Mob m) {
        return !m.isAlive() || m.isPassenger() || m.isVehicle() || m.isSleeping() || m.isNoGravity() || m.isInWater() || m.isInLava() || m.onClimbable()
                || m instanceof EnderDragon;
    }

    private static void chercher(ServerLevel l, Mob m, Suivi s, double dx, double dz, double v, boolean sol) {
        if (m.horizontalCollision && !m.minorHorizontalCollision && s.vAvant > COURSE && v < s.vAvant * 0.6) {
            double nx = s.dxAvant / s.vAvant, nz = s.dzAvant / s.vAvant;
            AABB b = m.getBoundingBox();
            if (!l.noCollision(m, new AABB(b.minX, m.getY() + 1.02, b.minZ, b.maxX, m.getY() + 1.7, b.maxZ).move(nx * 0.25, 0, nz * 0.25))) {
                lancer(l, m, -s.dxAvant * 0.55, 0.12, -s.dzAvant * 0.55, s.vAvant);
                return;
            }
            if (sol) {
                lancer(l, m, s.dxAvant * 1.15, 0.10 + s.vAvant * 0.35, s.dzAvant * 1.15, s.vAvant);
                return;
            }
        }
        if (!sol || v < MARCHE) return;
        double dy = m.getY() - s.ySol;
        boolean tombe = s.solAvant && dy > 0.005 || dy < -0.005 && dy > -1.3 && !s.saut;
        if (!tombe) {
            Set<Object> autour = Obstacles.autour(m);
            s.ignores.retainAll(autour);
            for (Object o : autour)
                if (!s.ignores.contains(o)) {
                    tombe = true;
                    break;
                }
        }
        if (tombe) lancer(l, m, dx * 1.15, 0.10 + v * 0.35, dz * 1.15, v);
    }

    /** Le mob se vautre. */
    public static void lancer(ServerLevel l, Mob m, double vx, double vy, double vz, double elan) {
        Suivi s = suivi(m);
        if (s.ragdoll != null) return;
        double largeur = m.getBbWidth(), hauteur = m.getBbHeight();
        boolean debout = hauteur > 1.9 * largeur && !(m instanceof AbstractHorse);
        s.ragdoll = Ragdoll.caisse(m.getX(), m.getY(), m.getZ(), m.yBodyRot, largeur, hauteur, debout, vx, vy, vz, elan, m.getRandom().nextLong());
        s.age = s.calme = s.repos = 0;
        s.attendu = null;
        chutes++;
        ((EnRagdoll) m).ragdollwtf$actif(true);
        m.refreshDimensions();
        m.getNavigation().stop();
        envoyer(m, new Reseau.MobDebut(m.getId(), (float) Ragdoll.hauteurCaisse(hauteur, debout), s.ragdoll.torse().etat()));
    }

    private static void avancer(ServerLevel l, Mob m, Suivi s) {
        Ragdoll r = s.ragdoll;
        // téléporté (enderman...), monté ou déplacé par autre chose : on arrête là
        if (m.isPassenger() || s.attendu != null && m.position().distanceToSqr(s.attendu) > 2.25) {
            finir(m, s);
            return;
        }
        Corps t = r.torse();
        r.liquide = l.getFluidState(BlockPos.containing(t.px, t.py + 0.1, t.pz)).isEmpty() ? 0 : 1;
        r.tick(Obstacles.collisions(m));
        Vec3 cible = new Vec3(t.px, r.bas(), t.pz);
        m.move(MoverType.SELF, cible.subtract(m.position()));
        if (m.position().distanceToSqr(cible) > 1.2 && l.noCollision(m, m.getBoundingBox().move(cible.subtract(m.position())))) m.setPos(cible);
        m.setDeltaMovement(Vec3.ZERO);
        m.resetFallDistance();
        s.attendu = m.position();
        s.age++;
        envoyer(m, new Reseau.MobPose(m.getId(), t.etat()));
        if (!m.isAlive()) return;
        if (s.repos > 0) s.repos--;
        else if (r.choc > CHOC_MIN) {
            s.repos = 8;
            l.playSound(null, m.getX(), m.getY(), m.getZ(), SoundEvents.GENERIC_BIG_FALL, SoundSource.NEUTRAL, 1, 1);
            m.hurtServer(l, l.damageSources().source(RagdollWtf.GAMELLE), Serveur.degats((float) r.choc));
        }
        boolean eau = r.liquide > 0.5;
        s.calme = eau ? s.age > 8 ? s.calme + 1 : 0 : r.agitation() < 0.03 && r.toucheSol ? s.calme + 1 : 0;
        if (s.age >= 14 && s.calme >= (eau ? 7 : Serveur.TEMPS_AU_SOL) || s.age > 420) finir(m, s);
    }

    private static void finir(Mob m, Suivi s) {
        s.ragdoll = null;
        ((EnRagdoll) m).ragdollwtf$actif(false);
        m.refreshDimensions();
        s.repit = REPIT;
        s.solAvant = false;
        s.saut = true;
        s.ySol = m.getY();
        s.vAvant = 0;
        s.ignores.clear();
        s.ignores.addAll(Obstacles.autour(m));
        envoyer(m, new Reseau.MobFin(m.getId()));
    }

    private static void envoyer(Mob m, CustomPacketPayload p) {
        for (var j : PlayerLookup.tracking(m)) if (ServerPlayNetworking.canSend(j, p.type())) ServerPlayNetworking.send(j, p);
    }
}
