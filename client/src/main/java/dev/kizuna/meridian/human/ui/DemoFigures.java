package dev.kizuna.meridian.human.ui;

import dev.kizuna.inventoryui.client.scene.SceneActors;
import dev.kizuna.playeranimation.client.PlayerAnimations;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

/**
 * 「开通以后」示范里的两个小人：亮的照原样画，灰的整个人压暗。动作都由 PA 摆；
 * 动作名写 {@link #STAND} 是不摆动作、照原版站着。
 */
public final class DemoFigures implements ClientModInitializer {
    /** 示范数据里 pose 的 driver 写这两个名字。 */
    static final String BRIGHT = "meridian_human_ui:bright";
    static final String FADED = "meridian_human_ui:faded";
    static final String STAND = "";
    /** 这段剪辑是竖着摆的，真游的时候由原版把整个人放平；小人不过原版那一步，要另外记着。 */
    static final String SWIM = "swim";
    /** 灰的那个乘在皮肤上的颜色。 */
    public static final int TINT = 0xFF6E7076;
    private static final Set<LivingEntity> DIMMED = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<LivingEntity> PRONE = Collections.newSetFromMap(new WeakHashMap<>());

    @Override
    public void onInitializeClient() {
        SceneActors.registerDriver(BRIGHT, new Figure(false));
        SceneActors.registerDriver(FADED, new Figure(true));
    }

    /** 画人的那一步问：这个小人要不要压暗。 */
    public static boolean faded(LivingEntity actor) {
        return DIMMED.contains(actor);
    }

    /** 画人的那一步问：这个小人是不是正在水里平着游。 */
    public static boolean swimming(LivingEntity actor) {
        return PRONE.contains(actor);
    }

    private static void prone(LivingEntity actor, boolean swims) {
        if (swims ? PRONE.add(actor) : PRONE.remove(actor)) {
            actor.setPose(swims ? Pose.SWIMMING : Pose.STANDING);
        }
    }

    private record Figure(boolean dim) implements SceneActors.Driver {
        @Override
        public void pose(LivingEntity actor, String animation, float progress) {
            if (dim) {
                DIMMED.add(actor);
            }
            prone(actor, animation.equals(SWIM));
            if (actor instanceof AbstractClientPlayer player) {
                if (animation.equals(STAND)) {
                    PlayerAnimations.releasePuppet(player);
                } else {
                    PlayerAnimations.scrubPuppet(player, animation, progress);
                }
            }
        }

        @Override
        public void release(LivingEntity actor) {
            DIMMED.remove(actor);
            prone(actor, false);
            if (actor instanceof AbstractClientPlayer player) {
                PlayerAnimations.releasePuppet(player);
            }
        }
    }
}
