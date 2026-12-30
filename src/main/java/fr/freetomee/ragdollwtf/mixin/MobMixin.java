package fr.freetomee.ragdollwtf.mixin;

import fr.freetomee.ragdollwtf.EnRagdoll;
import fr.freetomee.ragdollwtf.MobsRagdoll;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MobMixin implements EnRagdoll, MobsRagdoll.Suivable {
    @Unique
    private boolean ragdollwtf$actif;
    @Unique
    private MobsRagdoll.Suivi ragdollwtf$suivi;

    @Override
    public boolean ragdollwtf$actif() {
        return ragdollwtf$actif;
    }

    @Override
    public void ragdollwtf$actif(boolean actif) {
        ragdollwtf$actif = actif;
    }

    @Override
    public MobsRagdoll.Suivi ragdollwtf$suivi() {
        if (ragdollwtf$suivi == null) ragdollwtf$suivi = new MobsRagdoll.Suivi();
        return ragdollwtf$suivi;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void ragdollwtf$tick(CallbackInfo ci) {
        MobsRagdoll.tick((Mob) (Object) this);
    }

    /** Par terre, un mob ne réfléchit plus. */
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void ragdollwtf$assomme(CallbackInfo ci) {
        if (ragdollwtf$actif) ci.cancel();
    }
}
