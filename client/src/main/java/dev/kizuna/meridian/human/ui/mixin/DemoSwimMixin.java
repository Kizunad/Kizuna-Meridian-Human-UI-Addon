package dev.kizuna.meridian.human.ui.mixin;

import dev.kizuna.meridian.human.ui.DemoFigures;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 示范里潜水的小人不在世界里，原版量不出它在水中、在游；照真游时的样子补上，整个人就放平了。 */
@Mixin(AvatarRenderer.class)
abstract class DemoSwimMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;"
            + "Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void meridianHumanUi$swim(Avatar entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        if (DemoFigures.swimming(entity)) {
            state.swimAmount = 1;
            state.isInWater = true;
            state.isVisuallySwimming = true;
            state.xRot = 0;
        }
    }
}
