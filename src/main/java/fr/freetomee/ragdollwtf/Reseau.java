package fr.freetomee.ragdollwtf;

import fr.freetomee.ragdollwtf.physique.Ragdoll;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Chaque joueur simule son propre ragdoll et envoie sa pose ; le serveur s'occupe
 * des dégâts, des objets qui tombent, et prévient les autres joueurs.
 */
public final class Reseau {
    private Reseau() {
    }

    private static void ecrire(FriendlyByteBuf b, double[][] pose) {
        double[] t = pose[Ragdoll.TORSE];
        b.writeDouble(t[0]);
        b.writeDouble(t[1]);
        b.writeDouble(t[2]);
        for (double[] m : pose) {
            for (int i = 0; i < 3; i++) b.writeFloat((float) (m[i] - t[i]));
            for (int i = 3; i < 7; i++) b.writeFloat((float) m[i]);
        }
    }

    private static double[][] lire(FriendlyByteBuf b) {
        double[] t = {b.readDouble(), b.readDouble(), b.readDouble()};
        double[][] pose = new double[Ragdoll.NB][7];
        for (double[] m : pose) {
            for (int i = 0; i < 3; i++) m[i] = b.readFloat() + t[i];
            for (int i = 3; i < 7; i++) m[i] = b.readFloat();
        }
        return pose;
    }

    /** Client → serveur : je viens de trébucher (joueur = identifiant du joueur percuté, ou -1). */
    public record Debut(int joueur, float vx, float vz) implements CustomPacketPayload {
        public static final Type<Debut> TYPE = new Type<>(RagdollWtf.id("debut"));
        public static final StreamCodec<FriendlyByteBuf, Debut> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeInt(p.joueur);
                    b.writeFloat(p.vx);
                    b.writeFloat(p.vz);
                }, b -> new Debut(b.readInt(), b.readFloat(), b.readFloat()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → serveur : la pose de mon ragdoll, à chaque tick. */
    public record MaPose(double[][] pose) implements CustomPacketPayload {
        public static final Type<MaPose> TYPE = new Type<>(RagdollWtf.id("ma_pose"));
        public static final StreamCodec<FriendlyByteBuf, MaPose> CODEC = CustomPacketPayload.codec(
                (p, b) -> ecrire(b, p.pose), b -> new MaPose(lire(b)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → serveur : je viens de taper quelque chose, à cette vitesse. */
    public record Choc(float force) implements CustomPacketPayload {
        public static final Type<Choc> TYPE = new Type<>(RagdollWtf.id("choc"));
        public static final StreamCodec<FriendlyByteBuf, Choc> CODEC = CustomPacketPayload.codec(
                (p, b) -> b.writeFloat(p.force), b -> new Choc(b.readFloat()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → serveur : je me relève. */
    public record Fin() implements CustomPacketPayload {
        public static final Type<Fin> TYPE = new Type<>(RagdollWtf.id("fin"));
        public static final StreamCodec<FriendlyByteBuf, Fin> CODEC = CustomPacketPayload.codec((p, b) -> {
        }, b -> new Fin());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Serveur → clients : la pose du ragdoll d'un autre joueur. */
    public record Pose(int joueur, double[][] pose) implements CustomPacketPayload {
        public static final Type<Pose> TYPE = new Type<>(RagdollWtf.id("pose"));
        public static final StreamCodec<FriendlyByteBuf, Pose> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeInt(p.joueur);
                    ecrire(b, p.pose);
                }, b -> new Pose(b.readInt(), lire(b)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Serveur → clients : ce joueur se relève. */
    public record FinJoueur(int joueur) implements CustomPacketPayload {
        public static final Type<FinJoueur> TYPE = new Type<>(RagdollWtf.id("fin_joueur"));
        public static final StreamCodec<FriendlyByteBuf, FinJoueur> CODEC = CustomPacketPayload.codec(
                (p, b) -> b.writeInt(p.joueur), b -> new FinJoueur(b.readInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Serveur → client : ce joueur vient de te rentrer dedans. */
    public record Percute(int joueur, float vx, float vz) implements CustomPacketPayload {
        public static final Type<Percute> TYPE = new Type<>(RagdollWtf.id("percute"));
        public static final StreamCodec<FriendlyByteBuf, Percute> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeInt(p.joueur);
                    b.writeFloat(p.vx);
                    b.writeFloat(p.vz);
                }, b -> new Percute(b.readInt(), b.readFloat(), b.readFloat()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Serveur → clients : un mob tombe. Sa caisse (centre + orientation) au repos, et la hauteur du centre au-dessus des pieds. */
    public record MobDebut(int mob, float hauteur, double[] caisse) implements CustomPacketPayload {
        public static final Type<MobDebut> TYPE = new Type<>(RagdollWtf.id("mob_debut"));
        public static final StreamCodec<FriendlyByteBuf, MobDebut> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeInt(p.mob);
                    b.writeFloat(p.hauteur);
                    ecrireCaisse(b, p.caisse);
                }, b -> new MobDebut(b.readInt(), b.readFloat(), lireCaisse(b)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Serveur → clients : où en est la caisse d'un mob, à chaque tick. */
    public record MobPose(int mob, double[] caisse) implements CustomPacketPayload {
        public static final Type<MobPose> TYPE = new Type<>(RagdollWtf.id("mob_pose"));
        public static final StreamCodec<FriendlyByteBuf, MobPose> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeInt(p.mob);
                    ecrireCaisse(b, p.caisse);
                }, b -> new MobPose(b.readInt(), lireCaisse(b)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Serveur → clients : un mob se relève. */
    public record MobFin(int mob) implements CustomPacketPayload {
        public static final Type<MobFin> TYPE = new Type<>(RagdollWtf.id("mob_fin"));
        public static final StreamCodec<FriendlyByteBuf, MobFin> CODEC = CustomPacketPayload.codec(
                (p, b) -> b.writeInt(p.mob), b -> new MobFin(b.readInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static void ecrireCaisse(FriendlyByteBuf b, double[] c) {
        for (int i = 0; i < 3; i++) b.writeDouble(c[i]);
        for (int i = 3; i < 7; i++) b.writeFloat((float) c[i]);
    }

    private static double[] lireCaisse(FriendlyByteBuf b) {
        double[] c = new double[7];
        for (int i = 0; i < 3; i++) c[i] = b.readDouble();
        for (int i = 3; i < 7; i++) c[i] = b.readFloat();
        return c;
    }

    static void init() {
        PayloadTypeRegistry.playS2C().register(MobDebut.TYPE, MobDebut.CODEC);
        PayloadTypeRegistry.playS2C().register(MobPose.TYPE, MobPose.CODEC);
        PayloadTypeRegistry.playS2C().register(MobFin.TYPE, MobFin.CODEC);
        PayloadTypeRegistry.playC2S().register(Debut.TYPE, Debut.CODEC);
        PayloadTypeRegistry.playC2S().register(MaPose.TYPE, MaPose.CODEC);
        PayloadTypeRegistry.playC2S().register(Choc.TYPE, Choc.CODEC);
        PayloadTypeRegistry.playC2S().register(Fin.TYPE, Fin.CODEC);
        PayloadTypeRegistry.playS2C().register(Pose.TYPE, Pose.CODEC);
        PayloadTypeRegistry.playS2C().register(FinJoueur.TYPE, FinJoueur.CODEC);
        PayloadTypeRegistry.playS2C().register(Percute.TYPE, Percute.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Debut.TYPE, (p, ctx) -> ctx.server().execute(() -> Serveur.debut(ctx.player(), p)));
        ServerPlayNetworking.registerGlobalReceiver(MaPose.TYPE, (p, ctx) -> ctx.server().execute(() -> Serveur.pose(ctx.player(), p.pose())));
        ServerPlayNetworking.registerGlobalReceiver(Choc.TYPE, (p, ctx) -> ctx.server().execute(() -> Serveur.choc(ctx.player(), p.force())));
        ServerPlayNetworking.registerGlobalReceiver(Fin.TYPE, (p, ctx) -> ctx.server().execute(() -> Serveur.fin(ctx.player())));
    }
}
