package net.example.jrtameall.mixin;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;
import net.vit.jurassicreborn.common.entities.FlyingDinosaurEntity;
import net.example.jrtameall.item.RidingStickItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * M4 flight riding + ver-1.3.2-beta space/ctrl vertical: FlyingDinosaurEntity
 * .travel ignores ridden input while airborne (the air branch just moves
 * deltaMovement and damps by 0.91, with no moveRelative), so the air branch is
 * taken over entirely while a player rides. Ground and water keep their
 * original behavior: ground falls through to DinosaurEntity.travel (horse-style
 * walking, driven by the DinosaurRidingMixin overrides), water uses the flier's
 * own 0.02 moveRelative branch which also consumes input.y.
 *
 * 1.3.2-beta: the takeover drives moveRelative with the travelVector received
 * from travel() directly - that vector IS getRiddenInput's result (x=0 no
 * strafe, y = ±6.25 on space/ctrl, z = forward/backpedal), so there is exactly
 * one input source and no pitch control any more. The vertical clamps at
 * +-0.8 b/t; multiplied by 0.91 first because riding disables gravity (the
 * noGravity formula is !isTouchingGround && !takingOff && !shouldLand and
 * shouldLand stays false while ridden), so without the decay a released climb
 * would keep its vertical speed forever. No stick: fall through to the
 * original air branch, which damps to a hover - the mount stays uncontrollable.
 */
@Mixin(FlyingDinosaurEntity.class)
public abstract class FlyingRidingMixin extends PathfinderMob {

    /** Max vertical speed in b/t while ridden (M5 tuning target, unchanged). */
    private static final double MAX_RIDE_CLIMB_SPEED = 0.8D;

    protected FlyingRidingMixin(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Shadow
    protected abstract void updateCustomFlightAnimation();

    /** Declared only on FlyingDinosaurEntity itself (not on PathfinderMob). */
    @Shadow
    public abstract boolean isTouchingGround();

    /**
     * M5: no flight animation while sitting. updateCustomFlightAnimation
     * advances walkAnimation (the wing-flap driver) from horizontal movement;
     * it is called at the end of every travel() branch, including when a
     * sitting flier idles. Cancelling it while SIT keeps the flier's wing
     * animation frozen instead of flapping in a seated pose.
     *
     * getOrder is inherited from DinosaurEntity and @Shadow would fail (shadow
     * methods must be declared on the target class itself), so call it through
     * a direct cast instead - the runtime instance is always a DinosaurEntity.
     */
    @Inject(method = "updateCustomFlightAnimation()V", at = @At("HEAD"), cancellable = true)
    private void jr_tame_all$noFlightAnimWhileSitting(CallbackInfo ci) {
        if (((DinosaurEntity) (Object) this).getOrder() == DinosaurEntity.Order.SIT) {
            ci.cancel();
        }
    }

    /**
     * M5: a sitting flier must never take off. JR's AIStartFlying goal
     * (random takeoff after ~11s on the ground) does not check the SIT order,
     * so a commanded-sitting flier would fly up and hover. startTakeOff is the
     * single entry point for every takeoff (AI goal and otherwise), so
     * cancelling it while SIT keeps the flier seated. (Ride takeoff uses the
     * jump hop in tickRidden, not this method.)
     */
    @Inject(method = "startTakeOff()V", at = @At("HEAD"), cancellable = true)
    private void jr_tame_all$noTakeoffWhileSitting(CallbackInfo ci) {
        if (((DinosaurEntity) (Object) this).getOrder() == DinosaurEntity.Order.SIT) {
            ci.cancel();
        }
    }

    @Inject(method = "travel(Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
    private void jr_tame_all$rideAirTravel(Vec3 travelVector, CallbackInfo ci) {
        // Only take over while actually ridden and airborne. Unridden flight,
        // ground walking and water swimming keep the original branches.
        if (!(this.getControllingPassenger() instanceof Player player)) {
            return;
        }
        if (this.isTouchingGround() || this.isInWater()) {
            return;
        }
        // 1.3.2-beta: no stick = uncontrollable - fall through to the original
        // air branch (move + 0.91 damp = glide to a hover in ~1s). It cannot
        // gain speed, so it is a stationary hover, just with momentum decay.
        if (!jr_tame_all$holdStick(player)) {
            return;
        }
        // Air branch takeover: travelVector IS getRiddenInput's result (it was
        // computed in travelRidden immediately before this travel call), so
        // this is the single input source: x=0 (no strafe), y = +-6.25 on
        // space/ctrl, z = forward (or 0.25x backpedal). getSpeed() holds
        // getRiddenSpeed(player), set by travelRidden (sprint = 1.25x).
        this.moveRelative(this.getSpeed(), travelVector);
        this.move(MoverType.SELF, this.getDeltaMovement());
        Vec3 d = this.getDeltaMovement();
        // Clamp so space/ctrl settle at the tuned ceiling; the 0.91 decay makes
        // a released vertical input settle to a hover instead of holding its
        // last vertical speed (no gravity while ridden, see class javadoc).
        this.setDeltaMovement(new Vec3(d.x, Mth.clamp(d.y * 0.91F, -MAX_RIDE_CLIMB_SPEED, MAX_RIDE_CLIMB_SPEED), d.z));
        // Flap animation (the original travel calls this at the end of every
        // branch, including the air branch we just replaced).
        this.updateCustomFlightAnimation();
        ci.cancel();
    }

    /**
     * Diet-stick check, mirrored from DinosaurRidingMixin's helper. Deliberately
     * named differently: this mixin targets FlyingDinosaurEntity (not
     * DinosaurEntity), so a same-signature duplicate would not collide, but
     * keeping the names distinct avoids any confusion with the merge mechanics.
     */
    private boolean jr_tame_all$holdStick(Player player) {
        DinosaurEntity self = (DinosaurEntity) (Object) this;
        return RidingStickItem.isRidingStickFor(player.getMainHandItem(), self)
                || RidingStickItem.isRidingStickFor(player.getOffhandItem(), self);
    }
}
