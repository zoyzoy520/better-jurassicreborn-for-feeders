package net.example.jrtameall;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;

/**
 * ver-1.4.0: mounted attack cone targeting.
 *
 * The mounted attack is an AREA attack in the direction the rider is
 * looking: every living entity inside a forward cone (anchored at the
 * dino's centre, horizontal radius RADIUS, half-angle HALF_ANGLE_DEG,
 * vertical tolerance MAX_DY) takes the dino's per-species attack damage.
 * There is no line-of-sight / wall check - the cone sweeps everything in
 * front of the dino, like a bite-arc.
 *
 * The look direction is computed on the CLIENT and shipped to the server in
 * MountedAttackPayload: the server's copy of the passenger's rotation
 * diverges from the client camera (vehicle position sync + rotation packet
 * timing), while the client view vector IS the crosshair by construction.
 * Positions are taken from the server (authoritative). Server-side only:
 * the caller must run on the server thread.
 */
public final class MountedAttackTargeting {

    /** Horizontal radius of the attack cone, in blocks, from the dino's centre. */
    public static final double RADIUS = 8.0D;

    /** Half-angle of the cone in degrees (full spread is twice this, ~90 deg). */
    public static final double HALF_ANGLE_DEG = 45.0D;

    /** Max vertical offset of a target from the dino's centre, in blocks. */
    public static final double MAX_DY = 5.0D;

    /** Targets this close skip the angle check (the angle is ill-defined at zero distance). */
    private static final double ANGLE_CHECK_MIN_DIST = 1.0D;

    private MountedAttackTargeting() {
    }

    /**
     * All living entities inside the dino's forward attack cone, nearest
     * first. Excludes the rider, the dino itself, dino carcasses (JR's
     * doHurtTarget would treat those as food, not combat) and spectators.
     */
    public static List<LivingEntity> coneTargets(DinosaurEntity dino, LivingEntity rider, Vec3 clientLook) {
        Vec3 anchor = dino.getBoundingBox().getCenter();

        // horizontal projection of the client look direction
        double dirX = clientLook.x;
        double dirZ = clientLook.z;
        double len = Math.sqrt(dirX * dirX + dirZ * dirZ);
        if (len < 1.0E-3) {
            // looking straight up/down: fall back to the rider's yaw
            double yaw = Math.toRadians(rider.getYRot());
            dirX = -Math.sin(yaw);
            dirZ = Math.cos(yaw);
        } else {
            dirX /= len;
            dirZ /= len;
        }
        double cosHalf = Math.cos(Math.toRadians(HALF_ANGLE_DEG));
        double radiusSq = RADIUS * RADIUS;

        AABB area = new AABB(
                anchor.x - RADIUS, anchor.y - MAX_DY, anchor.z - RADIUS,
                anchor.x + RADIUS, anchor.y + MAX_DY, anchor.z + RADIUS);
        List<LivingEntity> hits = new ArrayList<>();
        for (LivingEntity entity : dino.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e != rider
                        && e != dino
                        && !(e instanceof DinosaurEntity other && other.isCarcass())
                        && !e.isSpectator())) {
            double dx = entity.getX() - anchor.x;
            double dz = entity.getZ() - anchor.z;
            double distSq = dx * dx + dz * dz;
            if (distSq > radiusSq) {
                continue;
            }
            double dist = Math.sqrt(distSq);
            if (dist > ANGLE_CHECK_MIN_DIST) {
                double dot = (dx * dirX + dz * dirZ) / dist;
                if (dot < cosHalf) {
                    continue;
                }
            }
            hits.add(entity);
        }
        hits.sort((a, b) -> Double.compare(a.distanceToSqr(anchor), b.distanceToSqr(anchor)));
        return hits;
    }
}
