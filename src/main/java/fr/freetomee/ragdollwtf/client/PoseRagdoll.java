package fr.freetomee.ragdollwtf.client;

/** Ajouté à l'état de rendu des joueurs : la pose de leur ragdoll (voir Vues.pose), ou null. */
public interface PoseRagdoll {
    double[] ragdollwtf$pose();

    void ragdollwtf$pose(double[] pose);
}
