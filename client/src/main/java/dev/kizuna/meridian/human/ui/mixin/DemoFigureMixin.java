package dev.kizuna.meridian.human.ui.mixin;

import dev.kizuna.meridian.human.ui.DemoFigures;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 示范里「现在」的那个小人画成灰影；世界里的实体不在名单上，照原样画。 */
@Mixin(LivingEntityRenderer.class)
abstract class DemoFigureMixin {
    @Unique private static final RenderStateDataKey<Boolean> MERIDIAN_FADED = RenderStateDataKey.create();

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;"
            + "Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void meridianHumanUi$fade(LivingEntity entity, LivingEntityRenderState state, float partialTick,
                                      CallbackInfo ci) {
        if (DemoFigures.faded(entity)) {
            state.setData(MERIDIAN_FADED, true);
        }
    }

    @Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
    private void meridianHumanUi$tint(LivingEntityRenderState state, CallbackInfoReturnable<Integer> result) {
        if (Boolean.TRUE.equals(state.getData(MERIDIAN_FADED))) {
            result.setReturnValue(ARGB.multiply(result.getReturnValue(), DemoFigures.TINT));
        }
    }
}
