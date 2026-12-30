package fr.freetomee.ragdollwtf;

import fr.freetomee.ragdollwtf.physique.Ragdoll;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Auto-test lancé seulement sur GitHub (variable RAGDOLLWTF_SELFTEST). */
final class SelfTest {
    private static int ok, ko;

    private SelfTest() {
    }

    static void init() {
        if (System.getenv("RAGDOLLWTF_SELFTEST") == null) return;
        ServerLifecycleEvents.SERVER_STARTED.register(SelfTest::run);
    }

    private static void verifier(String nom, boolean bon) {
        if (bon) ok++;
        else {
            ko++;
            RagdollWtf.LOGGER.error("SELFTEST ÉCHEC : " + nom);
        }
    }

    private static void run(MinecraftServer s) {
        try {
            var l = s.overworld();
            FakePlayer p = FakePlayer.get(l);
            verifier("le type de dégâts existe", l.damageSources().source(RagdollWtf.GAMELLE).getMsgId().equals("ragdoll_wtf.gamelle"));
            RagdollWtf.LOGGER.info("SELFTEST mort : " + l.damageSources().source(RagdollWtf.GAMELLE).getLocalizedDeathMessage(p).getString());
            p.getInventory().clearContent();
            p.getInventory().setItem(2, new ItemStack(Items.DIAMOND_SWORD));
            p.getInventory().setItem(20, new ItemStack(Items.DIAMOND, 5));
            verifier("la barre perd son objet", Serveur.lacher(p) && p.getInventory().getItem(2).isEmpty());
            verifier("le reste de l'inventaire est protégé", !Serveur.lacher(p) && p.getInventory().getItem(20).getCount() == 5);
            verifier("petit choc = environ un cœur", Serveur.degats(0.3f) > 1 && Serveur.degats(0.3f) < 2.5f);
            verifier("énorme choc = mort", Serveur.degats(1.8f) >= 20);
            // aller-retour réseau de la pose d'un joueur
            double[][] pose = new Ragdoll(100.5, 64, -3000.25, 30, 0.2, 0.2, 0, 0.2, 1).etats();
            var tampon = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            Reseau.Pose.CODEC.encode(tampon, new Reseau.Pose(12, pose));
            int taille = tampon.readableBytes();
            Reseau.Pose lu = Reseau.Pose.CODEC.decode(tampon);
            boolean pareil = lu.joueur() == 12 && tampon.readableBytes() == 0;
            for (int i = 0; i < pose.length; i++) for (int k = 0; k < 7; k++) pareil &= Math.abs(pose[i][k] - lu.pose()[i][k]) < 1e-4;
            verifier("la pose passe bien par le réseau (" + taille + " octets)", pareil);
        } catch (Throwable t) {
            ko++;
            RagdollWtf.LOGGER.error("SELFTEST ÉCHEC", t);
        }
        RagdollWtf.LOGGER.info("SELFTEST TERMINÉ : " + ok + " OK, " + ko + " échecs");
    }
}
