package fr.freetomee.ragdollwtf.mixin.client;

import fr.freetomee.ragdollwtf.client.MaChute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** En ragdoll, les touches ne déplacent plus le joueur : c'est la physique qui décide. */
@Mixin(Player.class)
public abstract class DeplacementMixin {
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void ragdollwtf$physique(Vec3 touches, CallbackInfo ci) {
        Player p = (Player) (Object) this;
        if (p.level().isClientSide() && MaChute.deplacer(p)) ci.cancel();
    }
}
