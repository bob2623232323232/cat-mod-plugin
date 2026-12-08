package dev.cat.mixin;

import dev.cat.Poses;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the render state of any player (you, or another Cat user) who is in a pose, so the model mixin can bend the model. */
@Mixin(LivingEntityRenderer.class)
public abstract class RenderStateMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("HEAD"))
    private void obey$mark(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
        Poses.Active a = Poses.of(entity);
        if (a != null && !a.def().lay) {
            Poses.mark(state, a);
        }
    }
}
