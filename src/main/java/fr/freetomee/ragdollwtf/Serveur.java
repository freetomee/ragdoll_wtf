package fr.freetomee.ragdollwtf;

import fr.freetomee.ragdollwtf.physique.Ragdoll;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Côté serveur : dégâts des chocs, barre d'objets qui se vide pendant la chute, et relais vers les autres joueurs. */
public final class Serveur {
    /** Immobilité avant de se relever (ticks) : une seconde de plus que dans la vidéo. */
    public static final int TEMPS_AU_SOL = 27;
    /** Chance de perdre un objet à chaque tick de chute. */
    private static final float CHANCE_OBJET = 0.14f;

    private static final class Etat {
        double[] torse;
        double vitesse;
        int dernier;
        int dernierChoc = -100;
    }

    private static final Map<UUID, Etat> ETATS = new HashMap<>();

    private Serveur() {
    }

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Serveur::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> s.execute(() -> ETATS.remove(h.player.getUUID())));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> ETATS.clear());
    }

    static void debut(ServerPlayer p, Reseau.Debut d) {
        if (!p.isAlive() || p.isSpectator() || p.isPassenger()) return;
        Etat e = new Etat();
        e.dernier = p.level().getServer().getTickCount();
        ETATS.put(p.getUUID(), e);
        ((EnRagdoll) p).ragdollwtf$actif(true);
        // un joueur percuté tombe aussi
        if (d.joueur() >= 0 && p.level().getEntity(d.joueur()) instanceof ServerPlayer autre && autre != p
                && autre.isAlive() && !autre.isSpectator() && autre.distanceToSqr(p) < 16 && !ETATS.containsKey(autre.getUUID())
                && ServerPlayNetworking.canSend(autre, Reseau.Percute.TYPE)) {
            ServerPlayNetworking.send(autre, new Reseau.Percute(p.getId(), d.vx(), d.vz()));
        }
    }

    static void pose(ServerPlayer p, double[][] pose) {
        Etat e = ETATS.get(p.getUUID());
        if (e == null) return;
        double[] t = pose[Ragdoll.TORSE];
        if (e.torse != null) {
            double x = t[0] - e.torse[0], y = t[1] - e.torse[1], z = t[2] - e.torse[2];
            e.vitesse = Math.sqrt(x * x + y * y + z * z);
        }
        e.torse = t;
        e.dernier = p.level().getServer().getTickCount();
        var paquet = new Reseau.Pose(p.getId(), pose);
        for (ServerPlayer autre : PlayerLookup.tracking(p))
            if (autre != p && ServerPlayNetworking.canSend(autre, Reseau.Pose.TYPE)) ServerPlayNetworking.send(autre, paquet);
    }

    /** Plus on arrive vite, plus ça fait mal (à peu près comme une chute de Minecraft, un petit trébuchement fait déjà mal). */
    static float degats(float force) {
        return 1 + 6.25f * force * force;
    }

    static void choc(ServerPlayer p, float force) {
        Etat e = ETATS.get(p.getUUID());
        int t = p.level().getServer().getTickCount();
        if (e == null || t - e.dernierChoc < 8 || !(force > 0)) return;
        e.dernierChoc = t;
        force = Math.min(force, 4);
        var niveau = p.level();
        niveau.playSound(null, p.getX(), p.getY(), p.getZ(), force > 0.6f ? SoundEvents.PLAYER_BIG_FALL : SoundEvents.PLAYER_SMALL_FALL, SoundSource.PLAYERS, 1, 1);
        p.hurtServer(niveau, niveau.damageSources().source(RagdollWtf.GAMELLE), degats(force));
    }

    static void fin(ServerPlayer p) {
        ((EnRagdoll) p).ragdollwtf$actif(false);
        if (ETATS.remove(p.getUUID()) == null) return;
        var paquet = new Reseau.FinJoueur(p.getId());
        for (ServerPlayer autre : PlayerLookup.tracking(p))
            if (autre != p && ServerPlayNetworking.canSend(autre, Reseau.FinJoueur.TYPE)) ServerPlayNetworking.send(autre, paquet);
    }

    private static void tick(MinecraftServer s) {
        if (ETATS.isEmpty()) return;
        List<ServerPlayer> finis = new ArrayList<>();
        for (var it = ETATS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            ServerPlayer p = s.getPlayerList().getPlayer(en.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            Etat e = en.getValue();
            // la vraie chute est remplacée par les chocs du ragdoll
            p.resetFallDistance();
            if (!p.isAlive()) continue;
            if (s.getTickCount() - e.dernier > 60) finis.add(p);
            else if (e.vitesse > 0.1 && p.getRandom().nextFloat() < CHANCE_OBJET) lacher(p);
        }
        finis.forEach(Serveur::fin);
    }

    /** Un objet de la barre d'action s'envole (le reste de l'inventaire est protégé, comme dans la vidéo). */
    static boolean lacher(ServerPlayer p) {
        if (p.hasInfiniteMaterials()) return false;
        Inventory inv = p.getInventory();
        List<Integer> pleins = new ArrayList<>();
        for (int i = 0; i < Inventory.getSelectionSize(); i++) if (!inv.getItem(i).isEmpty()) pleins.add(i);
        if (pleins.isEmpty()) return false;
        int case_ = pleins.get(p.getRandom().nextInt(pleins.size()));
        int nb = inv.getItem(case_).getCount();
        ItemStack perdu = inv.removeItem(case_, nb == 1 ? 1 : 1 + p.getRandom().nextInt(Math.max(1, nb / 2)));
        if (perdu.isEmpty()) return false;
        p.drop(perdu, true, false);
        return true;
    }
}
