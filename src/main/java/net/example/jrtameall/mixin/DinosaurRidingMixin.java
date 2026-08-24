package net.example.jrtameall.mixin;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.example.jrtameall.SeatOffsets;
import net.example.jrtameall.client.JRKeys;
import net.example.jrtameall.item.RidingStickItem;
import net.vit.jurassicreborn.common.entities.CrocodileDinosaurEntity;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;
import net.vit.jurassicreborn.common.entities.FlyingDinosaurEntity;
import net.vit.jurassicreborn.common.entities.PenguinDinosaurEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pig-like riding for tamed dinosaurs (M1: core land riding).
 *
 * The five declared methods below are merged INTO DinosaurEntity by Mixin as
 * overrides of inherited vanilla hooks (getControllingPassenger etc.). Mixin
 * cannot @Inject into inherited methods, but it CAN add overrides of them
 * (none of the five is final). This is what activates vanilla's
 * travelRidden branch, the >=1.0 ridden step-up (auto-climb) and the
 * MOVE/JUMP/LOOK goal suppression.
 *
 * Server-side state (wake, order fix, nav stop) lives in tickRidden because
 * it runs on both sides; movement itself runs on the rider's client via
 * vanilla travelRidden -> travel (server receives positions via
 * ServerboundMoveVehiclePacket).
 */
@Mixin(DinosaurEntity.class)
public abstract class DinosaurRidingMixin extends PathfinderMob {

    /** Mixin classes extending the target's superclass still need an explicit constructor. */
    protected DinosaurRidingMixin(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Shadow
    public abstract void setFieldOrder(DinosaurEntity.Order order);

    @Shadow
    public abstract void setSleeping(boolean sleeping);

    @Shadow
    public abstract boolean isSleeping();

    @Shadow
    public abstract DinosaurEntity.Order getOrder();

    @Shadow
    public abstract boolean isOwner(Player player);

    @Shadow
    public abstract boolean isCarcass();

    @Shadow
    public abstract int getAgePercentage();

    @Shadow
    public abstract boolean isMarineCreature();

    // --- Declared overrides of inherited vanilla riding hooks ---

    /** Returning the Player passenger activates travelRidden + auto-climb. */
    public LivingEntity getControllingPassenger() {
        return this.getFirstPassenger() instanceof Player player ? player : null;
    }

    /**
     * ver-1.3.2-beta: vanilla gate for the double-tap-W sprint while riding.
     * LocalPlayer.canStartSprinting() requires vehicleCanSprint(vehicle) =
     * vehicle.canSprint() && vehicle.isControlledByLocalInstance(), and
     * Entity.canSprint() defaults to false - without this the player can never
     * start sprinting on a dinosaur. javap-verified: no canSprint declaration
     * exists anywhere in the JR hierarchy, so the merge is conflict-free.
     * No stick check: without the stick the RiddenInput is ZERO, so a
     * sprinting rider moves nothing.
     */
    public boolean canSprint() {
        return this.getControllingPassenger() instanceof Player;
    }

    /**
     * ver-1.3.2-beta horse-style input (no strafe): W walks forward, S backs
     * up slowly (0.25x, like the vanilla horse), turning is the player's yaw
     * (tickRidden syncs the rotation). No key = stationary (no more pig-style
     * constant forward). Zero input when not holding a diet-matching riding
     * stick = uncontrollable.
     *
     * Water and flight get vertical control instead of the old pitch control:
     * space climbs, left ctrl descends (y = +/-6.25, the M3/M4 tuning value).
     * The client reads these keys; the server (and the unridden side) keeps
     * y = 0.
     */
    protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
        if (!jr_tame_all$isHoldingRidingStick(player)) {
            return Vec3.ZERO;
        }
        float z = player.zza;
        if (z <= 0.0F) {
            z *= 0.25F;
        }
        double y = 0.0D;
        boolean inWater = this.isInWater();
        boolean flying = (Object) this instanceof FlyingDinosaurEntity;
        // Vertical input applies to: anything aquatic (marine + penguin + croc,
        // fliers swimming included) and fliers airborne. Land dinos never get
        // vertical (kept from 1.3.0).
        boolean vertEnabled = (inWater && (this.isMarineCreature()
                || (Object) this instanceof PenguinDinosaurEntity
                || (Object) this instanceof CrocodileDinosaurEntity
                || flying))
                || (flying && !((FlyingDinosaurEntity) (Object) this).isTouchingGround() && !inWater);
        if (vertEnabled && this.level().isClientSide
                && player instanceof net.minecraft.client.player.LocalPlayer local) {
            if (local.input.jumping) {
                y = 6.25D;                       // space = climb (water & flight)
            } else if (JRKeys.DESCEND.isDown()) {
                y = -6.25D;                      // left ctrl = descend/dive
            }
        }
        return new Vec3(0.0D, y, (double) z);
    }

    /**
     * ver-1.3.2-beta: walk at 0.5x of the dino's max speed, sprint (vanilla
     * double-tap W / keySprint) at 1.25x (the old space-hold boost value).
     * Fliers cruise at full base speed while off the ground (M4 parity: the
     * old air speed never went through a sprint check); fliers on the ground
     * get the same land formula. getRiddenSpeed is only evaluated on the
     * rider's client (isControlledByLocalInstance), and player.isSprinting()
     * is synced to the server anyway.
     *
     * NOTE: the water sprint does NOT go through this value - vanilla derives
     * water acceleration from WATER_MOVEMENT_EFFICIENCY, which JR zeroes on
     * marine dinosaurs; the water sprint drive lives in tickRidden.
     */
    protected float getRiddenSpeed(Player player) {
        float base = (float) this.getAttributeValue(Attributes.MOVEMENT_SPEED);
        boolean sprinting = player.isSprinting();
        if ((Object) this instanceof FlyingDinosaurEntity flying && !flying.isTouchingGround()) {
            return base * (sprinting ? 1.25F : 1.0F);
        }
        return base * (sprinting ? 1.25F : 0.5F);
    }

    /** Steering sync (pig pattern) + server-side state corrections. */
    protected void tickRidden(Player player, Vec3 travelVector) {
        this.setRot(player.getYRot(), player.getXRot() * 0.5F);
        this.yRotO = this.yBodyRot = this.yHeadRot = this.getYRot();
        // M3 aquatic riding: extra forward drive. In water the speed attribute
        // is ignored entirely (WATER_MOVEMENT_EFFICIENCY is 0.0 on JR marine
        // dinosaurs), so horizontal motion comes from this accel plus the
        // vanilla water-branch moveRelative. Baseline 0.025, sprint (double-tap
        // W) 4x that (0.10) - the old space-hold boost, re-keyed. Requires the
        // stick so a rider without it does not drift. The air drive is NOT here
        // any more (1.3.2-beta): it lives in the FlyingRidingMixin takeover via
        // the same travelVector, so driving twice would double the air speed.
        // travelVector is getRiddenInput's result: x is always 0 (no strafe),
        // z carries forward/backpedal; server-side this is wiped by
        // travelRidden's non-local branch, so it is harmless there.
        boolean aquaticRide = this.isInWater() && (this.isMarineCreature()
                || (Object) this instanceof PenguinDinosaurEntity
                || (Object) this instanceof CrocodileDinosaurEntity);
        if (aquaticRide && jr_tame_all$isHoldingRidingStick(player)) {
            double accel = player.isSprinting() ? 0.10D : 0.025D;
            this.moveRelative((float) accel, new Vec3(0.0D, 0.0D, travelVector.z));
        }
        // M4: takeoff hop - while riding a ground-standing flier, jump lifts
        // it off. Once airborne noGravity takes over (tick() sets it because
        // shouldLand stays false while ridden), so the hop is enough to leave
        // the ground; the pitch-controlled air branch then takes over.
        if (this.level().isClientSide
                && player instanceof net.minecraft.client.player.LocalPlayer local
                && local.input.jumping
                && jr_tame_all$isHoldingRidingStick(player)) {
            if ((Object) this instanceof FlyingDinosaurEntity flying
                    && flying.isTouchingGround() && !this.isInWater()) {
                this.setDeltaMovement(this.getDeltaMovement().add(0.0D, 0.5D, 0.0D));
            }
        }
        if (!this.level().isClientSide) {
            // Force stand/wake: ride mode overrides SIT order and sleep.
            if (this.getOrder() == DinosaurEntity.Order.SIT) {
                this.setFieldOrder(DinosaurEntity.Order.WANDER);
            }
            if (this.isSleeping()) {
                this.setSleeping(false);
            }
            // M3: aquatic riding - keep the rider's air bar full.
            if (this.isMarineCreature()) {
                player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 300, 0, false, false));
            }
            // DinosaurMoveHelper would fight the rider's steering.
            this.getNavigation().stop();
            // M2: pure mount mode - clear any pre-ride target every tick.
            this.setTarget(null);
        }
        // M2/M4: flying dinosaurs never try to land while ridden. Runs on BOTH
        // sides - the client also reads shouldLand in tick() (idle hover builds
        // shouldLand after 60 idle ticks, which would re-enable gravity), and
        // the client's own tickRidden is the one that must suppress it.
        if ((Object) this instanceof FlyingDinosaurEntity flying) {
            flying.shouldLand = false;
        }
    }

    /**
     * Seat height: 60% of the hitbox height (the back) plus a raise plus a
     * per-species manual offset from SeatOffsets. Large dinosaurs (big
     * carnivores like rex/giga/indoraptor/spinosaurus and sauropods, plus
     * other bulky species like triceratops) keep the full raise; everything
     * smaller gets a reduced raise. Classified by hitbox height so no
     * species list has to be maintained. positionRider computes: this return
     * value MINUS the passenger's VEHICLE attachment (0, 0.6, 0), so we add
     * it back into every formula.
     */
    private static final double SEAT_SMALL_RAISE = 1.5D;
    private static final double SEAT_LARGE_RAISE = 3.0D;
    private static final double LARGE_HEIGHT_THRESHOLD = 3.4D;
    /** Unlisted small dinosaurs (bbHeight below this) also get the -1 small-type adjustment. */
    private static final double SMALL_EXTRA_THRESHOLD = 2.2D;

    public Vec3 getPassengerRidingPosition(Entity passenger) {
        double h = this.getBbHeight();
        double raise = h >= LARGE_HEIGHT_THRESHOLD ? SEAT_LARGE_RAISE : SEAT_SMALL_RAISE;
        String species = this.getType().builtInRegistryHolder().key().location().toString();
        // Explicitly listed species use their table value (0 included); unlisted
        // small dinosaurs follow the same -1 adjustment as the listed ones.
        double adj;
        if (SeatOffsets.contains(species)) {
            adj = SeatOffsets.get(species);
        } else if (h < LARGE_HEIGHT_THRESHOLD && h < SMALL_EXTRA_THRESHOLD) {
            adj = -1.0D;
        } else {
            adj = 0.0D;
        }
        double seatY = Math.max(h * 0.6D, 0.45D) + raise + adj;
        return this.position().add(0.0D, seatY, 0.0D);
    }

    // --- Mount gate: diet-matching riding stick right click ---

    /**
     * True while the player holds any stick accepted by this dinosaur's diet
     * (main or off hand) - keeps the vanilla isHolding semantics used by the
     * movement hooks.
     */
    private boolean jr_tame_all$isHoldingRidingStick(Player player) {
        DinosaurEntity self = (DinosaurEntity) (Object) this;
        return RidingStickItem.isRidingStickFor(player.getMainHandItem(), self)
                || RidingStickItem.isRidingStickFor(player.getOffhandItem(), self);
    }

    @Inject(method = "mobInteract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void jr_tame_all$mountGate(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (!RidingStickItem.isRidingStickFor(player.getItemInHand(hand), (DinosaurEntity) (Object) this)) {
            return;
        }
        if (hand != InteractionHand.MAIN_HAND || player.isCrouching() || this.isVehicle() || this.isCarcass()) {
            return;
        }
        if (this.level().isClientSide) {
            // Lenient client gate (age is synced) so the interact packet is always sent;
            // the server below is the real gate.
            if (this.getAgePercentage() > 75) {
                cir.setReturnValue(InteractionResult.sidedSuccess(true));
            }
        } else if (this.isOwner(player) && this.getAgePercentage() > 75
                // M5: penguins are a requested ride exception - they are too
                // narrow for the pig-width gate but the user rides them.
                && ((Object) this instanceof PenguinDinosaurEntity
                    || this.getBbWidth() >= EntityType.PIG.getWidth())) {
            // M3: marine creatures can only be ridden in water.
            if (this.isMarineCreature() && !this.isInWater()) {
                return;
            }
            player.startRiding(this);
            cir.setReturnValue(InteractionResult.sidedSuccess(false));
        }
    }

    // --- Death: seed the passenger's fall distance (spec: death dismount = fall damage).
    // Vanilla already delivers fall damage from the ejection height; this is belt-and-braces.

    @Inject(method = "die(Lnet/minecraft/world/damagesource/DamageSource;)V", at = @At("HEAD"))
    private void jr_tame_all$seedPassengerFallDistance(DamageSource source, CallbackInfo ci) {
        if (!this.level().isClientSide) {
            for (Entity passenger : this.getPassengers()) {
                passenger.fallDistance = Math.max(passenger.fallDistance, this.fallDistance);
            }
        }
    }
}
