package net.example.jrtameall.mixin;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;
import org.spongepowered.asm.mixin.Mixin;

/**
 * ver-1.4.0: all dinosaurs take fall damage only above 6 blocks (vanilla 3).
 *
 * LivingEntity.calculateFallDamage subtracts the SAFE_FALL_DISTANCE
 * attribute (base 3.0) from the fall distance; this override shifts the
 * distance by -3, so vanilla's 3-block safe fall applies to a 6-block
 * trigger on every dinosaur. Above the threshold the damage stays the
 * vanilla per-block curve (1 dmg per block over 6, subject to
 * FALL_DAMAGE_MULTIPLIER), and the FALL_DAMAGE_IMMUNE entity-tag check
 * still short-circuits inside the super call. A negative shift (falls
 * under 3 blocks) yields a non-positive damage and is ignored by the
 * caller, so it is harmless.
 *
 * Declared override of an inherited protected method (the same pattern as
 * the riding hook overrides - Mixin cannot @Inject inherited methods, but
 * CAN add overrides; none of the involved methods is final). javap-verified
 * that neither DinosaurEntity nor SearchPathfinderMob declares
 * calculateFallDamage/causeFallDamage/handleFallDamage, so no JR logic is
 * shadowed.
 */
@Mixin(DinosaurEntity.class)
public abstract class DinosaurFallDamageMixin extends PathfinderMob {

    protected DinosaurFallDamageMixin(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Override
    protected int calculateFallDamage(float fallDistance, float damageMultiplier) {
        // 6-block threshold: shift so vanilla's 3.0 safe-fall starts at 6.0
        return super.calculateFallDamage(fallDistance - 3.0F, damageMultiplier);
    }
}
