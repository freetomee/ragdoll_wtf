package fr.freetomee.ragdollwtf;

import fr.freetomee.ragdollwtf.physique.Collisions;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndGatewayBlock;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Ce qui peut faire trébucher (joueurs et mobs), et le décor contre lequel les ragdolls tapent. */
public final class Obstacles {
    private Obstacles() {
    }

    /** Les boîtes de collision du monde, pour la physique. */
    public static Collisions collisions(Entity e) {
        return collisions(e.level(), e);
    }

    public static Collisions collisions(Level l, Entity e) {
        return (x0, y0, z0, x1, y1, z1) -> {
            List<double[]> r = new ArrayList<>();
            for (VoxelShape forme : l.getBlockCollisions(e, new AABB(x0, y0, z0, x1, y1, z1)))
                for (AABB b : forme.toAabbs()) r.add(new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ});
            return r;
        };
    }

    /** Ce qu'il y a dans les pieds de quelqu'un : positions de blocs sans collision (herbe, torche...) et identifiants d'entités. */
    public static Set<Object> autour(LivingEntity p) {
        Set<Object> r = new HashSet<>();
        Level l = p.level();
        AABB b = p.getBoundingBox();
        AABB pieds = new AABB(b.minX + 0.02, p.getY() + 0.01, b.minZ + 0.02, b.maxX - 0.02, p.getY() + 0.35, b.maxZ - 0.02);
        for (BlockPos i : BlockPos.betweenClosed(BlockPos.containing(pieds.minX, pieds.minY, pieds.minZ), BlockPos.containing(pieds.maxX, pieds.maxY, pieds.maxZ))) {
            BlockState s = l.getBlockState(i);
            if (s.isAir() || !s.getFluidState().isEmpty() || s.is(BlockTags.CLIMBABLE) || s.getBlock() instanceof NetherPortalBlock
                    || s.getBlock() instanceof EndPortalBlock || s.getBlock() instanceof EndGatewayBlock) continue;
            if (!s.getCollisionShape(l, i).isEmpty()) continue;
            VoxelShape f = s.getShape(l, i);
            if (f.isEmpty()) continue;
            for (AABB a : f.toAabbs()) {
                if (a.move(i).intersects(pieds)) {
                    r.add(i.immutable());
                    break;
                }
            }
        }
        for (Entity e : l.getEntities(p, pieds.inflate(0.06, 0, 0.06), e -> genant(p, e))) r.add(e.getId());
        return r;
    }

    private static boolean genant(LivingEntity p, Entity e) {
        if (e.isSpectator() || !e.isAlive() || e.isPassengerOfSameVehicle(p) || e instanceof BlockAttachedEntity) return false;
        return e instanceof ItemEntity || e instanceof LivingEntity || e instanceof AreaEffectCloud || e.isPickable();
    }
}
