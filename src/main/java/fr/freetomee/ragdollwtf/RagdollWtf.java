package fr.freetomee.ragdollwtf;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Tu trébuches sur tout : un pixel de bloc, de l'herbe, un objet par terre, un mob, un autre joueur... */
public final class RagdollWtf implements ModInitializer {
    public static final String ID = "ragdoll_wtf";
    public static final Logger LOGGER = LoggerFactory.getLogger("Ragdoll WTF");
    /** « X s'est mangé le sol un peu trop fort ». */
    public static final ResourceKey<DamageType> GAMELLE = ResourceKey.create(Registries.DAMAGE_TYPE, id("gamelle"));

    public static Identifier id(String chemin) {
        return Identifier.fromNamespaceAndPath(ID, chemin);
    }

    @Override
    public void onInitialize() {
        Reseau.init();
        Serveur.init();
        SelfTest.init();
    }
}
