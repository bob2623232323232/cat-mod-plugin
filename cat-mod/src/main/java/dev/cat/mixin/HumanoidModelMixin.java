package dev.cat.mixin;

import dev.cat.Poses;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bends the model into the pose of whoever is being drawn (you, or another Cat user). Client side only. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void obey$pose(HumanoidRenderState state, CallbackInfo ci) {
        Poses.Active a = Poses.marked(state);
        if (a == null) return;
        a.def().apply((HumanoidModel<?>) (Object) this, a.mounted());
    }
}
