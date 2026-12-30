package fr.freetomee.ragdollwtf.client;

import fr.freetomee.ragdollwtf.RagdollWtf;
import fr.freetomee.ragdollwtf.Reseau;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndGatewayBlock;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashSet;
import java.util.Set;

/** Regarde à chaque tick si le joueur vient de se prendre les pieds dans quelque chose. */
public final class Detecteur {
    /** Vitesse minimale pour trébucher (blocs par tick). */
    private static final double MARCHE = 0.05;
    /** Vitesse minimale pour s'écraser contre un mur. */
    private static final double COURSE = 0.2;

    private static LocalPlayer joueur;
    private static boolean solAvant, saut;
    private static double ySol, vAvant, dxAvant, dzAvant;
    private static int repit;
    /** Ce dans quoi on était déjà en se relevant : ça ne compte pas tant qu'on n'en est pas sorti. */
    private static final Set<Object> IGNORES = new HashSet<>();

    private Detecteur() {
    }

    /** On vient de se relever (ou de descendre d'une monture). */
    static void releve(LocalPlayer p) {
        joueur = p;
        repit = 8;
        solAvant = false;
        saut = true;
        ySol = p.getY();
        IGNORES.clear();
        IGNORES.addAll(autour(p));
    }

    private static boolean impossible(LocalPlayer p) {
        return !p.isAlive() || p.isSpectator() || p.isPassenger() || p.isSleeping() || p.getAbilities().flying || p.isFallFlying()
                || p.isInWater() || p.isInLava() || p.onClimbable();
    }

    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            joueur = null;
            return;
        }
        if (MaChute.enCours()) return;
        if (p != joueur || impossible(p)) {
            boolean nouveau = p != joueur;
            releve(p);
            repit = nouveau ? 10 : 3;
            return;
        }
        if (repit > 0) repit--;
        double dx = p.getX() - p.xo, dz = p.getZ() - p.zo, v = Math.sqrt(dx * dx + dz * dz);
        boolean sol = p.onGround();
        if (!sol && solAvant) saut = p.getDeltaMovement().y > 0.1;
        // accroupi, on ne trébuche jamais
        boolean stable = p.isShiftKeyDown() || p.isCrouching() || repit > 0 || v > 3;
        Set<Object> autour = autour(p);
        IGNORES.retainAll(autour);
        if (!stable) chercher(mc, p, dx, dz, v, sol, autour);
        if (sol) {
            ySol = p.getY();
            saut = false;
        }
        solAvant = sol;
        vAvant = v;
        dxAvant = dx;
        dzAvant = dz;
    }

    private static void chercher(Minecraft mc, LocalPlayer p, double dx, double dz, double v, boolean sol, Set<Object> autour) {
        Level l = mc.level;
        // foncer dans un mur, ou dans un bloc sans sauter
        if (p.horizontalCollision && !p.minorHorizontalCollision && vAvant > COURSE && v < vAvant * 0.6) {
            double nx = dxAvant / vAvant, nz = dzAvant / vAvant;
            AABB b = p.getBoundingBox();
            AABB haut = new AABB(b.minX, p.getY() + 1.02, b.minZ, b.maxX, p.getY() + 1.7, b.maxZ).move(nx * 0.25, 0, nz * 0.25);
            if (!l.noCollision(p, haut)) {
                tomber(mc, texte("mur"), -dxAvant * 0.55, 0.12, -dzAvant * 0.55, vAvant, -1);
                return;
            }
            if (sol) {
                BlockPos pos = BlockPos.containing(p.getX() + nx * 0.6, p.getY() + 0.1, p.getZ() + nz * 0.6);
                BlockState s = l.getBlockState(pos);
                VoxelShape f = s.getCollisionShape(l, pos);
                if (!f.isEmpty()) {
                    pixels(mc, (int) Math.round((pos.getY() + f.max(net.minecraft.core.Direction.Axis.Y) - p.getY()) * 16), s.getBlock().getName(), dxAvant, dzAvant, vAvant);
                    return;
                }
            }
        }
        if (!sol || v < MARCHE) return;
        double dy = p.getY() - ySol;
        // monter une petite marche, même d'un pixel
        if (solAvant && dy > 0.005) {
            pixels(mc, (int) Math.round(dy * 16), l.getBlockState(p.getOnPos()).getBlock().getName(), dx, dz, v);
            return;
        }
        // rater une marche en descendant (sans sauter)
        if (dy < -0.005 && dy > -1.3 && !saut) {
            devant(mc, texte("marche", l.getBlockState(p.getOnPos()).getBlock().getName()), dx, dz, v);
            return;
        }
        for (Object o : autour) {
            if (IGNORES.contains(o)) continue;
            if (o instanceof BlockPos pos) {
                BlockState s = l.getBlockState(pos);
                if (p.getRandom().nextInt(6) == 0) pixels(mc, (int) Math.round(s.getShape(l, pos).max(net.minecraft.core.Direction.Axis.Y) * 16), s.getBlock().getName(), dx, dz, v);
                else devant(mc, texte("sur", s.getBlock().getName()), dx, dz, v);
                return;
            }
            if (o instanceof Integer id) {
                Entity e = l.getEntity(id);
                if (e == null) continue;
                if (e instanceof Player autre && !Vues.parTerre(autre)) {
                    // les deux joueurs rebondissent l'un contre l'autre
                    MaChute.lancer(mc, texte("collision", autre.getName()), -dx * 0.6, 0.12 + v * 0.3, -dz * 0.6, v, autre.getId(), dx, dz);
                } else {
                    devant(mc, e instanceof Player ? texte("corps", e.getName()) : texte("objet", nom(e)), dx, dz, v);
                }
                return;
            }
        }
    }

    /** Un autre joueur vient de me rentrer dedans. */
    static void percute(Minecraft mc, Reseau.Percute p) {
        LocalPlayer moi = mc.player;
        if (moi == null || mc.level == null || MaChute.enCours() || impossible(moi) || moi.isShiftKeyDown()) return;
        Entity autre = mc.level.getEntity(p.joueur());
        double v = Math.sqrt(p.vx() * p.vx() + p.vz() * p.vz());
        tomber(mc, texte("collision", autre == null ? Component.literal("?") : autre.getName()), p.vx() * 1.1, 0.10 + v * 0.3, p.vz() * 1.1, v, -1);
    }

    /** Ce qu'il y a dans les pieds du joueur : positions de blocs sans collision (herbe, torche...) et identifiants d'entités. */
    private static Set<Object> autour(LocalPlayer p) {
        Set<Object> r = new HashSet<>();
        Level l = p.level();
        AABB b = p.getBoundingBox();
        AABB pieds = new AABB(b.minX + 0.02, p.getY() + 0.01, b.minZ + 0.02, b.maxX - 0.02, p.getY() + 0.35, b.maxZ - 0.02);
        for (BlockPos i : BlockPos.betweenClosed(BlockPos.containing(pieds.minX, pieds.minY, pieds.minZ), BlockPos.containing(pieds.maxX, pieds.maxY, pieds.maxZ))) {
            BlockState s = l.getBlockState(i);
            if (s.isAir() || !s.getFluidState().isEmpty() || s.is(BlockTags.CLIMBABLE) || s.getBlock() instanceof NetherPortalBlock
                    || s.getBlock() instanceof EndPortalBlock || s.getBlock() instanceof EndGatewayBlock) continue;
            if (!s.getCollisionShape(l, i).isEmpty()) continue;
            VoxelShape f = s.getShape(l, i);
            if (f.isEmpty()) continue;
            for (AABB a : f.toAabbs()) {
                if (a.move(i).intersects(pieds)) {
                    r.add(i.immutable());
                    break;
                }
            }
        }
        for (Entity e : l.getEntities(p, pieds.inflate(0.06, 0, 0.06), e -> genant(p, e))) r.add(e.getId());
        return r;
    }

    private static boolean genant(LocalPlayer p, Entity e) {
        if (e.isSpectator() || !e.isAlive() || e.isPassengerOfSameVehicle(p) || e instanceof BlockAttachedEntity) return false;
        return e instanceof ItemEntity || e instanceof LivingEntity || e instanceof AreaEffectCloud || e.isPickable();
    }

    private static Component nom(Entity e) {
        if (e instanceof ItemEntity i) return i.getItem().getHoverName();
        if (e instanceof AreaEffectCloud n && n.getParticle().getType() == ParticleTypes.DRAGON_BREATH) return new ItemStack(Items.DRAGON_BREATH).getHoverName();
        return e.getName();
    }

    private static Component texte(String cle, Object... noms) {
        Object[] a = new Object[noms.length];
        for (int i = 0; i < noms.length; i++)
            a[i] = (noms[i] instanceof Component c ? c.copy() : Component.literal(String.valueOf(noms[i]))).withStyle(ChatFormatting.GOLD);
        return Component.literal("» ").withStyle(ChatFormatting.RED)
                .append(Component.translatable(RagdollWtf.ID + "." + cle, a).withStyle(ChatFormatting.WHITE));
    }

    private static void pixels(Minecraft mc, int nb, Component nom, double dx, double dz, double v) {
        nb = Math.max(1, nb);
        devant(mc, texte(nb == 1 ? "pixel" : "pixels", nb, nom), dx, dz, v);
    }

    /** On part en avant, d'autant plus fort qu'on allait vite. */
    private static void devant(Minecraft mc, Component message, double dx, double dz, double v) {
        tomber(mc, message, dx * 1.15, 0.10 + v * 0.35, dz * 1.15, v, -1);
    }

    private static void tomber(Minecraft mc, Component message, double vx, double vy, double vz, double elan, int percute) {
        MaChute.lancer(mc, message, vx, vy, vz, elan, percute, 0, 0);
    }
}
