package fr.freetomee.ragdollwtf.client;

import org.joml.Matrix4f;

import java.util.Map;

/** Ajouté à l'état de rendu de tous les êtres vivants : où dessiner chaque partie d'un mob en ragdoll. */
public interface EtatMob {
    /**
     * @param cibles chemin de la partie → position dans le repère du modèle
     * @param corps  déplacement du corps depuis le début de la chute (pour ce qui n'a pas de morceau à soi)
     * @param poids  1 = ragdoll, 0 = pose normale
     */
    record Pose(Map<String, Matrix4f> cibles, Matrix4f corps, float poids) {
    }

    int ragdollwtf$mob();

    float ragdollwtf$partiel();

    void ragdollwtf$mob(int id, float partiel);

    Pose ragdollwtf$poseMob();

    void ragdollwtf$poseMob(Pose pose);
}
