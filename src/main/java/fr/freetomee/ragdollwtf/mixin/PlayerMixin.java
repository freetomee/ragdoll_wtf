package fr.freetomee.ragdollwtf.mixin;

import fr.freetomee.ragdollwtf.EnRagdoll;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin implements EnRagdoll {
    @Unique
    private boolean ragdollwtf$actif;

    @Override
    public boolean ragdollwtf$actif() {
        return ragdollwtf$actif;
    }

    @Override
    public void ragdollwtf$actif(boolean actif) {
        ragdollwtf$actif = actif;
    }

    /** En ragdoll, la boîte de collision est toute petite (elle suit le torse). */
    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void ragdollwtf$petiteBoite(CallbackInfo ci) {
        if (!ragdollwtf$actif) return;
        ((Player) (Object) this).setPose(Pose.SWIMMING);
        ci.cancel();
    }

    /** S'accroupir ne retient plus au bord du vide une fois qu'on est tombé. */
    @Inject(method = "isStayingOnGroundSurface", at = @At("HEAD"), cancellable = true)
    private void ragdollwtf$pasRetenu(CallbackInfoReturnable<Boolean> cir) {
        if (ragdollwtf$actif) cir.setReturnValue(false);
    }
}
