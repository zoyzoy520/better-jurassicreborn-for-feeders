package net.example.jrtameall;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * ver-1.4.0: mounted attack accessors. DinosaurMountedAttackMixin declares
 * "implements MountedAttackAccess" and Mixin merges the interface into
 * DinosaurEntity (the same interface-extension trick as PlayerRideableJumping
 * in DinosaurRidingMixin), so any code holding a DinosaurEntity can cast to
 * this interface and drive the mounted attack from outside the mixin.
 *
 * Plain interface, NOT registered in jr_tame_all.mixins.json. Lives in the
 * ROOT package on purpose: classes inside the mixin package
 * (net.example.jrtameall.mixin) are owned by the Mixin pipeline and ordinary
 * code referencing them directly fails with IllegalClassLoadError.
 */
public interface MountedAttackAccess {

    /**
     * Full mounted attack (server-only): guards, cone target sweep
     * (MountedAttackTargeting), JR damage/animation, sound. {@code lookDir}
     * is the CLIENT rider view vector (the crosshair); the server anchors
     * the cone at the dino and sweeps everything in front of it.
     */
    void jr_tame_all$mountedAttack(Player rider, Vec3 lookDir);

    /** Starts (or restarts) the per-species attack cooldown; runs on both sides. */
    void jr_tame_all$startMountedAttackCooldown();

    /** Remaining cooldown ticks (decremented in aiStep on both sides). */
    int jr_tame_all$getMountedAttackCooldown();

    /** Total cooldown ticks of the current cycle (0 = no cooldown running). */
    int jr_tame_all$getMountedAttackCooldownTotal();
}
