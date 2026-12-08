package dev.cat.mixin;

import dev.cat.Poses;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lay down: you (and other Cat users) lie flat, like sleeping without a bed. */
@Mixin(Player.class)
public abstract class PlayerPoseMixin {
    @Inject(method = "updatePlayerPose", at = @At("TAIL"))
    private void obey$lay(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        Poses.Active a = Poses.of(self);
        if (a != null && a.def().lay) {
            self.setPose(Pose.SLEEPING);
        }
    }
}
