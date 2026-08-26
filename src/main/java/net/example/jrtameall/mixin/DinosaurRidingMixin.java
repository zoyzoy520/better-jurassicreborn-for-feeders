package net.example.jrtameall.mixin;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import com.github.alexthe666.citadel.animation.Animation;
import net.example.jrtameall.RidingStaminaAccess;
import net.example.jrtameall.SeatOffsets;
import net.example.jrtameall.client.JRKeys;
import net.example.jrtameall.item.RidingStickItem;
import net.minecraft.sounds.SoundEvent;
import net.vit.jurassicreborn.client.render.entity.animation.EntityAnimation;
import net.vit.jurassicreborn.common.entities.CrocodileDinosaurEntity;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;
import net.vit.jurassicreborn.common.entities.FlyingDinosaurEntity;
import net.vit.jurassicreborn.common.entities.PenguinDinosaurEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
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
public abstract class DinosaurRidingMixin extends PathfinderMob
        implements PlayerRideableJumping, RidingStaminaAccess {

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

    @Shadow
    public abstract Animation getAnimation();

    @Shadow
    public abstract void setAnimation(Animation animation);

    @Shadow
    public abstract int getAnimationTick();

    @Shadow
    public abstract void setAnimationTick(int tick);

    @Shadow
    public abstract int getAnimationLength();

    @Shadow
    public abstract SoundEvent getSoundForAnimation(Animation animation);

    @Shadow
    public abstract net.vit.jurassicreborn.common.entities.Dinosaurs.Dinosaur getDinosaur();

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
     *
     * ver-1.4.0: canSprint is only the START gate - LocalPlayer.updateSprinting
     * re-evaluates it when ENTERING sprint, never while sprinting (an active
     * sprint is only dropped when forward input stops), so gating on FULL
     * stamina gives exactly the requested rule: "refill to full before you can
     * run again" without punching the rider out of an ongoing run. The HUD
     * force-toggles the sprint off when the bar hits 0 (forced walk). The
     * server never drains the field, so this remains true there.
     */
    public boolean canSprint() {
        return this.getControllingPassenger() instanceof Player
                && this.jr_tame_all$ridingStamina >= JR_TAME_ALL_RIDING_STAMINA_MAX;
    }

    // ver-1.4.0 riding sprint stamina. Full = 160 ticks (8 s at 20 tps) of
    // sprinting. MountAttackHud drains it 1/tick while the rider sprints and
    // refills it 1/tick otherwise (client-side simulation; the server entity
    // never touches it). The sprint must start at full (canSprint gate above);
    // the HUD stops the sprint when the last point drains (forced walk).
    @Unique private int jr_tame_all$ridingStamina = JR_TAME_ALL_RIDING_STAMINA_MAX;
    @Unique private static final int JR_TAME_ALL_RIDING_STAMINA_MAX = 160;

    @Override
    public int jr_tame_all$getRidingStamina() {
        return this.jr_tame_all$ridingStamina;
    }

    @Override
    public void jr_tame_all$setRidingStamina(int ticks) {
        this.jr_tame_all$ridingStamina = Mth.clamp(ticks, 0, JR_TAME_ALL_RIDING_STAMINA_MAX);
    }

    @Override
    public int jr_tame_all$getRidingStaminaMax() {
        return JR_TAME_ALL_RIDING_STAMINA_MAX;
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
        // M6: horse-style charge-jump. Runs on BOTH sides - the client fires
        // the actual physics hop (ServerboundMoveVehiclePacket carries it to
        // the server), the server mirrors it so JR's tick() animation state
        // machine (PREPARE_LEAP -> LEAP -> LEAP_LAND -> IDLE) drives the
        // animation packets every client sees.
        this.jr_tame_all$rideJumpTick(player);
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
    // --- ver-1.4.0 horse-style ride jump (M6) ---

    /** Charge as stored by onPlayerJump (client) / handleStartJump (server). */
    @Unique private float jr_tame_all$pendingJumpScale;
    /** Stage: 0 idle, 1 crouching (PREPARE_LEAP), 2 airborne (LEAP fired). */
    @Unique private int jr_tame_all$riderJumpStage;
    /** Jump height (blocks) derived from the charge. */
    @Unique private float jr_tame_all$leapHeight;
    /** Post-launch deltaMovement tracer, capped at 10 prints. */
    /** Stage-1 watchdog: ticks spent waiting for the server chain. */
    @Unique private int jr_tame_all$stage1Timer;
    /** Client: physics already fired for the current LEAP spell. */
    @Unique private boolean jr_tame_all$clientLaunched;
    /** Post-launch fall-damage grace: ticks left with fallDistance pinned to 0. */
    @Unique private int jr_tame_all$fallGrace;

    /**
     * PlayerRideableJumping. Returning true makes vanilla's LocalPlayer charge
     * loop (jumpRidingTicks / jumpRidingScale) run on the dinosaur exactly
     * like on a horse: hold space to charge, release to fire.
     */
    public boolean canJump() {
        return this.getControllingPassenger() instanceof Player player
                && jr_tame_all$canRideJump()
                && jr_tame_all$isHoldingRidingStick(player);
    }

    /**
     * ver-1.5.0: jump availability by species. JR gives each dino a jumpHeight
     * and only the small runners ever defined one (raptor 3, gallimimus 3,
     * compsognathus 2...); the big dinosaurs (rex, triceratops, sauropods) sit
     * at the 0 default, so jumpHeight >= 2 is the exact "small leaper" gate
     * with no species list to maintain. Marine (isMarineCreature) and flying
     * (FlyingDinosaurEntity) species never get the charge bar at all.
     */
    private boolean jr_tame_all$canRideJump() {
        if (this.getDinosaur().getJumpHeight() < 2) {
            return false;
        }
        if (this.isMarineCreature()) {
            return false;
        }
        return !((Object) this instanceof net.vit.jurassicreborn.common.entities.FlyingDinosaurEntity);
    }

    /** PlayerRideableJumping - LocalPlayer calls this on the CLIENT entity on release. */
    public void onPlayerJump(int power) {
        this.jr_tame_all$pendingJumpScale = jr_tame_all$canRideJump() ? jr_tame_all$jumpScale(power) : 0.0F;
    }

    /** PlayerRideableJumping - the server calls this via the START_RIDING_JUMP command packet. */
    public void handleStartJump(int power) {
        this.jr_tame_all$pendingJumpScale = jr_tame_all$canRideJump() ? jr_tame_all$jumpScale(power) : 0.0F;
    }

    /** PlayerRideableJumping - vanilla horses clear their stand state here; nothing to clear. */
    public void handleStopJump() {
    }

    /** Vanilla horse charge curve: 0.4F at tap ... 1.0F at and beyond 90 ticks. */
    private static float jr_tame_all$jumpScale(int power) {
        return power >= 90 ? 1.0F : 0.4F + 0.4F * (float) power / 90.0F;
    }

    /**
     * Jump height multiplier on top of the dino's own jumpHeight. Measured
     * in-game (massively non-linear: leapHeight 3.0 -> 3.7 block apex,
     * 4.6 -> 4.4): reaching the requested +2 blocks (~5.7) on a full charge
     * needs vy ~1.55, i.e. leapHeight ~8.7 = 3 * 2.9. The multiplier keeps
     * the charge gradient (light tap = 0.4x the height) along the way.
     */
    private static final float JR_TAME_ALL_JUMP_HEIGHT_MULTIPLIER = 2.9F;

    /** PREPARE_LEAP is a long pose; start it 6 ticks before its end so the
     * crouch is a quick flash instead of the launch delay the player felt. */
    private static final int JR_TAME_ALL_PREPARE_TAIL_TICKS = 6;

    /**
     * ver-1.4.0 ride-jump split by side, ticked at the top of tickRidden.
     *
     * SERVER (animation authority): stage 0 -> 1 on charge release while
     * grounded with a stick: set PREPARE_LEAP (JR's crouch) and let JR's
     * tick() auto-flip PREPARE_LEAP -> LEAP -> (server chain, LEAP+vy<0 ->
     * LEAP_LAND, grounded -> IDLE) carry the state. Stage 1 fires the sound
     * when the flip lands, stage 2 waits for the chain to return to IDLE
     * with a 60-tick watchdog so a stuck chain cannot deadlock later charges.
     *
     * CLIENT (physics owner): never sets the animation (the citadel message
     * carries the server's chain to us, and setting it locally would race
     * the sync clock). Instead it watches for the synced LEAP state while
     * still grounded and fires the impulse exactly once - vertical from the
     * same sqrt((h+0.2)*0.27) formula JR uses, horizontal lean by the
     * charge with the launch-time yaw. The ride dino is simulated on the
     * rider's client, so this is the only side the impulse can take effect.
     */
    private void jr_tame_all$rideJumpTick(Player player) {
        Animation cur = this.getAnimation();
        // Fall-damage grace: while it runs, the jump can't hurt the dino or
        // the rider. Lasts 60 ticks (a full boosted jump is ~30) and is
        // re-armed on every launch on both sides.
        if (this.jr_tame_all$fallGrace > 0) {
            // 1.21.1 has no setFallDistance - fallDistance is a public field.
            this.fallDistance = 0.0F;
            player.fallDistance = 0.0F;
            this.jr_tame_all$fallGrace--;
        }
        // Recycle the jump pose the moment the dino is grounded again. JR's
        // own flipped chain (LEAP+vy<0 -> LEAP_LAND, LEAP_LAND+onGround ->
        // IDLE) exists only server-side and hinges on a ridden dino's laggy
        // by-packet onGround - unmanaged, a completed jump left a held LEAP /
        // LEAP_LAND "pounce" that (a) reads as stuck and (b) kept the stage
        // machine busy, so the next charge was silently ignored for ~1s.
        // fallGrace<55 keeps the launch window (60 descending) excluded so a
        // still-walking first ground tick of the jump can't snap it to IDLE.
        if (this.level().isClientSide) {
            if ((cur == EntityAnimation.LEAP.get() || cur == EntityAnimation.LEAP_LAND.get())
                    && this.onGround() && this.jr_tame_all$clientLaunched
                    && this.jr_tame_all$fallGrace < 55) {
                this.setAnimation(EntityAnimation.IDLE.get());
            }
        } else if ((cur == EntityAnimation.LEAP.get() || cur == EntityAnimation.LEAP_LAND.get())
                && this.onGround() && this.jr_tame_all$riderJumpStage > 0
                && this.jr_tame_all$fallGrace < 55) {
            this.setAnimation(EntityAnimation.IDLE.get());
        }
        if (this.level().isClientSide) {
            if (cur == EntityAnimation.LEAP.get() && this.onGround() && !this.jr_tame_all$clientLaunched) {
                this.jr_tame_all$clientLaunched = true;
                int base = this.getDinosaur().getJumpHeight();   // velociraptor = 3
                this.jr_tame_all$leapHeight = Math.max(2.0F, this.jr_tame_all$pendingJumpScale * (float) base)
                        * JR_TAME_ALL_JUMP_HEIGHT_MULTIPLIER;
                this.jr_tame_all$pendingJumpScale = 0.0F;
                this.jr_tame_all$fallGrace = 60;
                this.jr_tame_all$launch(player);
            } else if (cur == EntityAnimation.PREPARE_LEAP.get()) {
                // New charge cycle: re-arm the one-shot so the next LEAP
                // fires its impulse again (it was not disarmed by LEAP_LAND
                // because the recycled pose stays inside the leap chain).
                this.jr_tame_all$clientLaunched = false;
            } else if (!jr_tame_all$isLeapChain(cur)) {
                this.jr_tame_all$clientLaunched = false;
            }
        } else if (this.jr_tame_all$riderJumpStage == 0) {
            if (this.jr_tame_all$pendingJumpScale > 0.0F) {
                // No leap-chain gate on purpose: a leftover LEAP/LEAP_LAND
                // pose (the recycle above) belongs to a finished jump, and
                // this machine only runs while the stage is 0 - the stage
                // machine itself guards against double-firing mid-chain.
                if (this.onGround()
                        && jr_tame_all$isHoldingRidingStick(player)) {
                    int base = this.getDinosaur().getJumpHeight();   // velociraptor = 3
                    this.jr_tame_all$leapHeight = Math.max(2.0F, this.jr_tame_all$pendingJumpScale * (float) base)
                            * JR_TAME_ALL_JUMP_HEIGHT_MULTIPLIER;
                    this.jr_tame_all$riderJumpStage = 1;
                    this.jr_tame_all$stage1Timer = 0;
                    this.jr_tame_all$fallGrace = 60;
                    this.setAnimation(EntityAnimation.PREPARE_LEAP.get());
                    // Start the crouch near its end: the pose IS the launch
                    // cue, and the previous default-length crouch sat for
                    // most of its duration waiting before the LEAP flip.
                    this.setAnimationTick(Math.max(0, this.getAnimationLength() - JR_TAME_ALL_PREPARE_TAIL_TICKS));
                }
            }
            this.jr_tame_all$pendingJumpScale = 0.0F;
        } else if (this.jr_tame_all$riderJumpStage == 1) {
            if (cur == EntityAnimation.LEAP.get()) {
                // JR's tick() auto-flipped PREPARE_LEAP -> LEAP.
                this.jr_tame_all$riderJumpStage = 2;
                this.jr_tame_all$stage1Timer = 0;
                this.jr_tame_all$fallGrace = 60;
                this.jr_tame_all$launch(player);
            } else if (cur != EntityAnimation.PREPARE_LEAP.get()) {
                // Interrupted (hostile animation etc.) - drop the hop.
                this.jr_tame_all$riderJumpStage = 0;
                this.jr_tame_all$pendingJumpScale = 0.0F;
            }
        } else if (this.jr_tame_all$riderJumpStage == 2) {
            if (cur == EntityAnimation.IDLE.get()) {
                // Jump over - nothing to clean up.
                this.jr_tame_all$riderJumpStage = 0;
                // A release during the flight (stage != 0 never drains it)
                // must not auto-fire a fresh jump when the chain ends.
                this.jr_tame_all$pendingJumpScale = 0.0F;
            } else if (this.jr_tame_all$stage1Timer++ > 60) {
                // Chain stall fallback: force the pose back to IDLE so the
                // grounded recycle above (or a fresh charge) can run again.
                if (cur == EntityAnimation.LEAP.get() || cur == EntityAnimation.LEAP_LAND.get()) {
                    this.setAnimation(EntityAnimation.IDLE.get());
                }
                this.jr_tame_all$riderJumpStage = 0;
                this.jr_tame_all$pendingJumpScale = 0.0F;
            }
        }
    }

    /** True while the leap animation chain is in progress (crouch / air / land). */
    private static boolean jr_tame_all$isLeapChain(Animation anim) {
        EntityAnimation e = EntityAnimation.getAnimation(anim);
        return e == EntityAnimation.PREPARE_LEAP || e == EntityAnimation.LEAP || e == EntityAnimation.LEAP_LAND;
    }

    /**
     * Fires the hop when PREPARE_LEAP flips into LEAP. The client owns the
     * physics (the ridden dino is simulated on the rider's client); the server
     * only mirrors with the jump sound so its own chain keeps progressing.
     */
    private void jr_tame_all$launch(Player player) {
        double vy = Math.sqrt((this.jr_tame_all$leapHeight + 0.2D) * 0.27D);
        if (this.level().isClientSide) {
            double angle = Math.toRadians(player.getYRot());
            // Flatter slope than 0.35+0.12*leapHeight: with the x2.9 height
            // multiplier that formula would fling ~14 blocks forward. 0.9 at
            // full charge keeps the +2 block distance gain the player asked
            // for (~10 blocks total including the longer airtime).
            float forward = 0.2F + 0.08F * this.jr_tame_all$leapHeight;
            Vec3 cur = this.getDeltaMovement();
            this.setDeltaMovement(cur.x - Math.sin(angle) * forward, vy, cur.z + Math.cos(angle) * forward);
            this.hasImpulse = true;
        } else {
            this.playSound(this.getSoundForAnimation(EntityAnimation.ATTACKING.get()),
                    this.getSoundVolume(), this.getVoicePitch());
        }
    }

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
