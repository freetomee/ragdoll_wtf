package fr.freetomee.ragdollwtf.client;

import fr.freetomee.ragdollwtf.Reseau;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class RagdollWtfClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Reseau.Pose.TYPE, (p, ctx) -> ctx.client().execute(() -> Vues.recevoir(p.joueur(), p.pose())));
        ClientPlayNetworking.registerGlobalReceiver(Reseau.FinJoueur.TYPE, (p, ctx) -> ctx.client().execute(() -> Vues.finir(p.joueur())));
        ClientPlayNetworking.registerGlobalReceiver(Reseau.Percute.TYPE, (p, ctx) -> ctx.client().execute(() -> Detecteur.percute(ctx.client(), p)));
        ClientPlayNetworking.registerGlobalReceiver(Reseau.MobDebut.TYPE, (p, ctx) -> ctx.client().execute(() -> VuesMobs.debut(ctx.client(), p)));
        ClientPlayNetworking.registerGlobalReceiver(Reseau.MobPose.TYPE, (p, ctx) -> ctx.client().execute(() -> VuesMobs.pose(p)));
        ClientPlayNetworking.registerGlobalReceiver(Reseau.MobFin.TYPE, (p, ctx) -> ctx.client().execute(() -> VuesMobs.fin(ctx.client(), p.mob())));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!mc.isPaused()) {
                Vues.tick(mc);
                VuesMobs.tick(mc);
                MaChute.tick(mc);
                Detecteur.tick(mc);
            }
            AutoTest.tick(mc);
        });
    }
}
