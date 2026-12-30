package fr.freetomee.ragdollwtf.mixin;

import fr.freetomee.ragdollwtf.EnRagdoll;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    /** Un mob par terre est moins haut. */
    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void ragdollwtf$aplati(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (!((Object) this instanceof Mob m) || !((EnRagdoll) m).ragdollwtf$actif()) return;
        EntityDimensions d = cir.getReturnValue();
        float h = Math.min(d.height(), Math.max(0.25f, Math.min(d.width() * 0.8f, d.height() * 0.6f)));
        cir.setReturnValue(d.scale(1, h / d.height()));
    }

    /** Son déplacement est géré par la physique (MobsRagdoll). */
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void ragdollwtf$immobile(Vec3 v, CallbackInfo ci) {
        if ((Object) this instanceof Mob m && ((EnRagdoll) m).ragdollwtf$actif()) ci.cancel();
    }
}
