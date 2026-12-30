package fr.freetomee.ragdollwtf.mixin.client;

import fr.freetomee.ragdollwtf.client.PoseRagdoll;
import fr.freetomee.ragdollwtf.client.Rendu;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sur HumanoidModel pour que l'armure suive aussi. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void ragdollwtf$pose(HumanoidRenderState state, CallbackInfo ci) {
        if (state instanceof PoseRagdoll p && p.ragdollwtf$pose() != null) Rendu.appliquer((HumanoidModel<?>) (Object) this, state, p.ragdollwtf$pose());
    }
}
