package fr.freetomee.ragdollwtf.mixin.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.freetomee.ragdollwtf.client.EtatMob;
import fr.freetomee.ragdollwtf.client.VuesMobs;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Le moment où le jeu dessine vraiment chaque modèle, juste après l'avoir animé. */
@Mixin(ModelFeatureRenderer.class)
public abstract class ModelFeatureRendererMixin {
    @Inject(method = "renderModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V", shift = At.Shift.AFTER))
    private void ragdollwtf$ragdoll(SubmitNodeStorage.ModelSubmit<?> m, RenderType type, VertexConsumer v, OutlineBufferSource o, MultiBufferSource.BufferSource b, CallbackInfo ci) {
        if (m.state() instanceof EtatMob e && e.ragdollwtf$poseMob() != null) VuesMobs.appliquer(m.model().root(), e.ragdollwtf$poseMob());
    }
}
