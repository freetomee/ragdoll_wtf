package fr.freetomee.ragdollwtf.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.freetomee.ragdollwtf.client.PoseRagdoll;
import fr.freetomee.ragdollwtf.client.Vues;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void ragdollwtf$noter(Avatar entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        ((PoseRagdoll) state).ragdollwtf$pose(Vues.pose(entity.getId(), partialTick));
    }

    /** Le ragdoll est déjà orienté dans le monde : pas de rotation du corps, de nage ou de mort par-dessus. */
    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void ragdollwtf$sansRotation(AvatarRenderState state, PoseStack pose, float f, float g, CallbackInfo ci) {
        if (((PoseRagdoll) state).ragdollwtf$pose() != null) ci.cancel();
    }
}
