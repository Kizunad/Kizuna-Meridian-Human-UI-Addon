package dev.kizuna.meridian.human.ui.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kizuna.meridian.human.ui.VitalHearts;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 红心一排只画死线以上的那部分血量。
 * 只换掉原版排红心时读到的血量：抖动、掉血闪白、回血波浪、中毒凋零的颜色、极限模式的样子、吸收护盾，
 * 都还是原版自己画，跟着换算后的颗数走。玩家身上的血量和死亡判定不经过这里。
 */
@Mixin(Hud.class)
abstract class HudHeartsMixin {
    @WrapOperation(method = "extractPlayerHealth", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getHealth()F"))
    private float meridianHumanUi$heartsAboveDeathLine(Player player, Operation<Float> original) {
        // 原版血量是全身合计血量的投影：按它占上限的几成换成死线以上的颗数。
        return VitalHearts.shown(original.call(player), player.getMaxHealth());
    }
}
