package net.example.jrtameall.mixin;

import net.minecraft.client.Minecraft;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ver-1.4.0: in creative mode the middle mouse picks the block/item under
 * the crosshair (Minecraft.pickBlock); while riding a dinosaur that same
 * button is the mounted attack key (JRKeys.ATTACK). Cancel pickBlock while
 * riding a dinosaur in creative mode - survival-mode pick (startPickBlock)
 * is explicitly left untouched (creative only was requested).
 *
 * Client-only mixin (registered in the "client" array of
 * jr_tame_all.mixins.json): Minecraft does not exist on a dedicated server.
 */
@Mixin(Minecraft.class)
public class MinecraftPickBlockMixin {

    @Inject(method = "pickBlock()V", at = @At("HEAD"), cancellable = true)
    private void jr_tame_all$blockCreativePickWhileRiding(CallbackInfo ci) {
        Minecraft self = (Minecraft) (Object) this;
        if (self.player != null && self.gameMode != null
                && self.gameMode.getPlayerMode().isCreative()
                && self.player.getVehicle() instanceof DinosaurEntity) {
            ci.cancel();
        }
    }
}
