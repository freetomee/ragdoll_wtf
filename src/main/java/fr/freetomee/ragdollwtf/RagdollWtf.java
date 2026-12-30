package fr.freetomee.ragdollwtf;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RagdollWtf implements ModInitializer {
    public static final String ID = "ragdoll_wtf";
    public static final Logger LOGGER = LoggerFactory.getLogger("Ragdoll WTF");

    public static Identifier id(String chemin) {
        return Identifier.fromNamespaceAndPath(ID, chemin);
    }

    @Override
    public void onInitialize() {
    }
}
