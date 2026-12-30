package fr.freetomee.ragdollwtf.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.freetomee.ragdollwtf.client.EtatMob;
import fr.freetomee.ragdollwtf.client.VuesMobs;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Shadow
    protected EntityModel<LivingEntityRenderState> model;
    /** Repère du mob, avant la rotation du corps et l'échelle. */
    @Unique
    private final Matrix4f ragdollwtf$origine = new Matrix4f();

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void ragdollwtf$noter(LivingEntity e, LivingEntityRenderState s, float partiel, CallbackInfo ci) {
        ((EtatMob) s).ragdollwtf$mob(VuesMobs.actif(e) ? e.getId() : -1, partiel);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V", at = @At("HEAD"))
    private void ragdollwtf$origine(LivingEntityRenderState s, PoseStack pile, SubmitNodeCollector c, CameraRenderState cam, CallbackInfo ci) {
        if (((EtatMob) s).ragdollwtf$mob() >= 0) ragdollwtf$origine.set(pile.last().pose());
    }

    /** Le modèle est orienté et prêt à être dessiné : on calcule où va chaque partie. */
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;isBodyVisible(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)Z"))
    private void ragdollwtf$preparer(LivingEntityRenderState s, PoseStack pile, SubmitNodeCollector c, CameraRenderState cam, CallbackInfo ci) {
        EtatMob e = (EtatMob) s;
        if (e.ragdollwtf$mob() < 0) return;
        model.setupAnim(s);
        Matrix4f repere = new Matrix4f(ragdollwtf$origine).invert().mul(pile.last().pose());
        e.ragdollwtf$poseMob(VuesMobs.preparer(e.ragdollwtf$mob(), e.ragdollwtf$partiel(), s, model.root(), repere));
    }

    /** Pour ce qui se tient au modèle : objets en main, blocs portés... */
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V", shift = At.Shift.AFTER))
    private void ragdollwtf$couches(LivingEntityRenderState s, PoseStack pile, SubmitNodeCollector c, CameraRenderState cam, CallbackInfo ci) {
        EtatMob.Pose p = ((EtatMob) s).ragdollwtf$poseMob();
        if (p != null) VuesMobs.appliquer(model.root(), p);
    }
}
