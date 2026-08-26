package net.example.jrtameall;

/**
 * ver-1.4.0: riding sprint stamina bridge.
 *
 * The stamina value lives on the dinosaur entity as @Unique fields
 * (DinosaurRidingMixin implements this interface), because the riding
 * canSprint() override - which is the vanilla start gate for sprinting
 * (LocalPlayer.canStartSprinting -> vehicleCanSprint -> vehicle.canSprint())
 * - must read it. MountAttackHud updates the value client-side each tick
 * (sprint drains 1/tick, 160 ticks = 8s to empty at 20 tps; walking refills
 * at the same rate) and renders the yellow lightning bar. The server keeps
 * the field full, so canSprint() there behaves exactly as before 1.4.0.
 *
 * Rule: sprinting may only START at full stamina (canSprint returns false
 * below full, so "refill to full before you can run again"); a sprint that
 * drains to 0 is force-stopped by the HUD ("exhausted = forced walk").
 */
public interface RidingStaminaAccess {

    int jr_tame_all$getRidingStamina();

    void jr_tame_all$setRidingStamina(int ticks);

    int jr_tame_all$getRidingStaminaMax();
}
