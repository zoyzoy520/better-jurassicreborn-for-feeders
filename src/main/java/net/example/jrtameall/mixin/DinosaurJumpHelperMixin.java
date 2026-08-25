package net.example.jrtameall.mixin;

import net.minecraft.world.entity.player.Player;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;
import net.vit.jurassicreborn.common.entities.ai.navigation.DinosaurJumpHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ver-1.4.0: while a dinosaur is ridden, JR's own navigational jump
 * (DinosaurMoveHelper -> DinosaurJumpHelper.jump() when a path step is
 * higher than the dino's step height) must not fire - it sets PREPARE_LEAP
 * on the server and fights the horse-style charge jump from
 * DinosaurRidingMixin. Ride mode is the only jump authority; the helper
 * also drives setJumping(true) -> jumpFromGround(), which would hop the
 * dino under the rider mid-charge.
 */
@Mixin(DinosaurJumpHelper.class)
public abstract class DinosaurJumpHelperMixin {

    @Shadow @Final private DinosaurEntity entity;

    private boolean jr_tame_all$ridden() {
        return this.entity.getControllingPassenger() instanceof Player;
    }

    @Inject(method = "jump()V", at = @At("HEAD"), cancellable = true)
    private void jr_tame_all$suppressJumpVoid(CallbackInfo ci) {
        if (jr_tame_all$ridden()) {
            ci.cancel();
        }
    }

    @Inject(method = "jump(I)V", at = @At("HEAD"), cancellable = true)
    private void jr_tame_all$suppressJump(int height, CallbackInfo ci) {
        if (jr_tame_all$ridden()) {
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void jr_tame_all$suppressTick(CallbackInfo ci) {
        if (jr_tame_all$ridden()) {
            ci.cancel();
        }
    }
}
