package fr.freetomee.ragdollwtf.mixin.client;

import fr.freetomee.ragdollwtf.client.PoseRagdoll;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
public abstract class AvatarRenderStateMixin implements PoseRagdoll {
    @Unique
    private double[] ragdollwtf$pose;

    @Override
    public double[] ragdollwtf$pose() {
        return ragdollwtf$pose;
    }

    @Override
    public void ragdollwtf$pose(double[] pose) {
        ragdollwtf$pose = pose;
    }
}
