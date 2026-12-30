package fr.freetomee.ragdollwtf;

/** Ajouté à tous les joueurs (serveur et client) : est-il en train de se vautrer ? */
public interface EnRagdoll {
    boolean ragdollwtf$actif();

    void ragdollwtf$actif(boolean actif);
}
