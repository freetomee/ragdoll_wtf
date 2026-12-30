package fr.freetomee.ragdollwtf.physique;

import java.util.List;

/** Donne les boîtes de collision du monde autour du ragdoll : {minX, minY, minZ, maxX, maxY, maxZ}. */
@FunctionalInterface
public interface Collisions {
    List<double[]> boites(double minX, double minY, double minZ, double maxX, double maxY, double maxZ);
}
