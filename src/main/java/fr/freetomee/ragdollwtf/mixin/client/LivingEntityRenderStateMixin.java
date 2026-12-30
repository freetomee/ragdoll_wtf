package fr.freetomee.ragdollwtf.mixin.client;

import fr.freetomee.ragdollwtf.client.EtatMob;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public abstract class LivingEntityRenderStateMixin implements EtatMob {
    @Unique
    private int ragdollwtf$mob = -1;
    @Unique
    private float ragdollwtf$partiel;
    @Unique
    private Pose ragdollwtf$poseMob;

    @Override
    public int ragdollwtf$mob() {
        return ragdollwtf$mob;
    }

    @Override
    public float ragdollwtf$partiel() {
        return ragdollwtf$partiel;
    }

    @Override
    public void ragdollwtf$mob(int id, float partiel) {
        ragdollwtf$mob = id;
        ragdollwtf$partiel = partiel;
        ragdollwtf$poseMob = null;
    }

    @Override
    public Pose ragdollwtf$poseMob() {
        return ragdollwtf$poseMob;
    }

    @Override
    public void ragdollwtf$poseMob(Pose pose) {
        ragdollwtf$poseMob = pose;
    }
}
