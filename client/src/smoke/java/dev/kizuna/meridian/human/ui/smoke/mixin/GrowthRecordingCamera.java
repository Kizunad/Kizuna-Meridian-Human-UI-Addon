package dev.kizuna.meridian.human.ui.smoke.mixin;

import dev.kizuna.meridian.human.ui.smoke.GrowthJourney;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 练身体录像的固定机位：镜头实体仍是本人（原版才会画出本地玩家），只改相机的位置和朝向。
 * 蹲马步从斜前方看全身；打木桩从正侧面看，人、桩、拳的落点同框；快进时从前方平视，人站着、天色在背后变。
 * 只在 smoke 源集里装，发布 JAR 没有。
 */
@Mixin(Camera.class)
abstract class GrowthRecordingCamera {
    private static final float HALF_TURN = 180;

    @Shadow private boolean detached;
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("HEAD"), cancellable = true)
    private void recordGrowth(CallbackInfo callback) {
        // 没在拍就照原版走；在拍时按当前这段的机位摆相机，取景中心在人物前方一点（打木桩时落在人和桩之间）。
        var shot = GrowthJourney.shot();
        var player = Minecraft.getInstance().player;
        if (shot == null || player == null) {
            return;
        }
        float yaw = player.getYRot();
        Vec3 focus = player.position().add(Vec3.directionFromRotation(0, yaw).scale(shot.ahead()))
                .add(0, shot.height(), 0);
        Vec3 eye = focus.add(Vec3.directionFromRotation(0, yaw + shot.angle()).scale(shot.distance()))
                .add(0, shot.lift(), 0);
        float pitch = (float) Math.toDegrees(Math.atan2(shot.lift(), shot.distance()));
        setRotation(yaw + shot.angle() + HALF_TURN, pitch);
        setPosition(eye);
        detached = true;
        callback.cancel();
    }
}
