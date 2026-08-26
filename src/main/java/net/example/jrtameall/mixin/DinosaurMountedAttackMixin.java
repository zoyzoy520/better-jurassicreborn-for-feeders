package net.example.jrtameall.mixin;

import com.github.alexthe666.citadel.animation.Animation;
import java.util.List;
import net.example.jrtameall.MountedAttackAccess;
import net.example.jrtameall.MountedAttackTargeting;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.vit.jurassicreborn.client.render.entity.animation.EntityAnimation;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ver-1.4.0: mounted attack (middle mouse) for ridden dinosaurs.
 *
 * The server is authoritative: MountedAttackPayload.handle calls
 * jr_tame_all$mountedAttack(rider). That method replays JR's own attack
 * pipeline - doHurtTarget(Entity) sets the ATTACKING animation (Citadel
 * syncs it to clients) and applies the per-species ATTACK_DAMAGE attribute.
 * Targeting: the rider's CLIENT view vector (the crosshair) is shipped in
 * MountedAttackPayload; the server anchors a forward cone at the dino and
 * sweeps EVERY living entity inside it (MountedAttackTargeting.coneTargets).
 * Each target takes JR's own per-species attack damage (same source/value
 * JR's doHurtTarget applies, bytecode-verified); a whiff (empty cone) still
 * plays the animation, the sound and starts the cooldown.
 *
 * NOTE why the direction comes from the client: the server's copy of a
 * passenger's rotation diverges from the client camera (vehicle position
 * sync + rotation packet timing) by roughly a tick of movement; the client
 * view vector IS the crosshair by construction.
 *
 * NOTE why JR's melee body-gate (isWithinMeleeAttackRange: attack box
 * intersection) is not the hit gate: it only passes when the target already
 * touches the dino's bounding box (JR's AI closes the distance before
 * biting; the mounted player is the one closing it). Reach is defined by
 * the cone (MountedAttackTargeting.RADIUS / HALF_ANGLE_DEG).
 *
 * NOTE JR's isNaturalSpawnProtected() guard (private, so unshadowable) is
 * deliberately not replicated: the mounted attack requires a tamed adult
 * dino, and tamed dinos are never in the natural-spawn protection state.
 *
 * Cooldown = the ATTACKING animation length for the current growth stage,
 * the same formula JR's setAnimation uses internally. It is stored in
 * @Unique fields decremented in aiStep - which runs on BOTH sides - so the
 * client-simulated mount itself carries the HUD's source of truth and no
 * server->client sync packet is needed. The client also starts the cooldown
 * predictively on the press (same guards as the server) so the bar appears
 * without a round trip.
 */
@Mixin(DinosaurEntity.class)
public abstract class DinosaurMountedAttackMixin extends PathfinderMob implements MountedAttackAccess {

    protected DinosaurMountedAttackMixin(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Unique
    private int jr_tame_all$mountedAttackCooldown;

    @Unique
    private int jr_tame_all$mountedAttackCooldownTotal;

    @Shadow
    public abstract net.vit.jurassicreborn.common.entities.Dinosaurs.Dinosaur getDinosaur();

    @Shadow
    public abstract DinosaurEntity.Order getOrder();

    @Shadow
    public abstract boolean isSleeping();

    @Shadow
    public abstract boolean isCarcass();

    @Shadow
    public abstract net.vit.jurassicreborn.common.entities.EntityUtils.GrowthStage getGrowthStage();

    @Shadow
    public abstract net.minecraft.sounds.SoundEvent getSoundForAnimation(Animation animation);

    @Shadow
    public abstract void setAnimation(Animation animation);

    /** JR's own damage entry point - the (Entity) overload, NOT vanilla's (LivingEntity). */
    @Shadow
    public abstract boolean doHurtTarget(Entity target);

    // --- Cooldown ticking (both sides; aiStep is declared in DinosaurEntity) ---

    @Inject(method = "aiStep()V", at = @At("HEAD"))
    private void jr_tame_all$tickMountedAttackCooldown(CallbackInfo ci) {
        if (this.jr_tame_all$mountedAttackCooldown > 0) {
            this.jr_tame_all$mountedAttackCooldown--;
        }
    }

    // --- MountedAttackAccess implementation ---

    @Override
    public void jr_tame_all$mountedAttack(Player rider, Vec3 lookDir) {
        if (this.level().isClientSide) {
            return;
        }
        if (this.jr_tame_all$mountedAttackCooldown > 0) {
            return;
        }
        if (this.getControllingPassenger() != rider) {
            return;
        }
        if (this.isSleeping() || this.getOrder() == DinosaurEntity.Order.SIT || this.isCarcass()) {
            return;
        }

        // Start the cooldown BEFORE resolving the hit so a whiff cools down too.
        this.jr_tame_all$startMountedAttackCooldown();

        List<LivingEntity> targets =
                MountedAttackTargeting.coneTargets((DinosaurEntity) (Object) this, rider, lookDir);
        if (!targets.isEmpty()) {
            // One ATTACKING animation (Citadel syncs it to clients), then JR's own
            // damage per target: the same source and value JR's doHurtTarget
            // applies internally (bytecode-verified), applied to the whole cone.
            this.setAnimation(EntityAnimation.ATTACKING.get());
            float damage = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE);
            DamageSource source = this.damageSources().mobAttack(this);
            for (LivingEntity target : targets) {
                target.hurt(source, damage);
            }
        } else {
            // Whiff: still play the attack animation and start the cooldown.
            this.setAnimation(EntityAnimation.ATTACKING.get());
        }
        this.playSound(this.getSoundForAnimation(EntityAnimation.ATTACKING.get()),
                this.getSoundVolume(), this.getVoicePitch());
    }

    @Override
    public void jr_tame_all$startMountedAttackCooldown() {
        // Same formula JR's setAnimation uses: pose handler animation length for
        // the current growth stage (f2i). Recomputed each attack - the growth
        // stage can change between attacks.
        this.jr_tame_all$mountedAttackCooldownTotal = Math.max(1,
                (int) this.getDinosaur().getPoseHandler()
                        .getAnimationLength(EntityAnimation.ATTACKING.get(), this.getGrowthStage()));
        this.jr_tame_all$mountedAttackCooldown = this.jr_tame_all$mountedAttackCooldownTotal;
    }

    @Override
    public int jr_tame_all$getMountedAttackCooldown() {
        return this.jr_tame_all$mountedAttackCooldown;
    }

    @Override
    public int jr_tame_all$getMountedAttackCooldownTotal() {
        return this.jr_tame_all$mountedAttackCooldownTotal;
    }
}
