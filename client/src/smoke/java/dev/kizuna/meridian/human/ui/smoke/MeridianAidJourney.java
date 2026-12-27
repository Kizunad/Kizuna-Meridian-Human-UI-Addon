package dev.kizuna.meridian.human.ui.smoke;

import dev.kizuna.inventoryui.client.scene.SceneScreen;
import dev.kizuna.meridian.ui.client.BodyCanvas;
import dev.kizuna.meridian.ui.client.BodyUiModule;
import io.wispforest.owo.ui.core.UIComponent;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * 「开通以后」：在经脉窗口里依次点四条没开的脉，点底下的入口，把示范从头放到尾，每刻留一张图
 * （{@code aid-<脉>-0001.png} 起）；核对场景里是两个小人、亮的比灰的做得强，关掉回到经脉窗口。
 */
final class MeridianAidJourney {
    private static final List<String> MERIDIANS = List.of("left_stomach_meridian", "left_large_intestine_meridian",
            "left_spleen_meridian", "left_lung_meridian");
    private static final String ACTION = "meridian-after-opening";
    private static final int PATIENCE = 200;
    private static final int TIMEOUT = 1200;

    private enum Stage { SELECT, OPEN, FILM, CLOSE }

    private Stage stage = Stage.SELECT;
    private int index;
    private int ticks;
    private int frames;

    /** 每个客户端刻调一次；四段都放完返回真。 */
    boolean tick(Minecraft client, BodyUiModule module) {
        if (index == MERIDIANS.size()) {
            return true;
        }
        String meridian = MERIDIANS.get(index);
        UiChecks.require(++ticks < TIMEOUT, "「开通以后」超时：" + meridian + " " + stage);
        switch (stage) {
            case SELECT -> {
                pick(client, module, meridian);
                next(Stage.OPEN);
            }
            case OPEN -> {
                var action = module.meridianPanel().root().childById(UIComponent.class, ACTION);
                if (action == null || action.width() == 0 || ticks < 10) {
                    UiChecks.require(ticks < PATIENCE, "点了没开的脉，底下没有「开通以后」：" + meridian);
                    return false;
                }
                UiChecks.capture(client, "aid-window-" + meridian + ".png");
                UiChecks.click(client, action, 0);
                UiChecks.require(client.gui.screen() instanceof SceneScreen, "没放出示范：" + meridian);
                frames = 0;
                next(Stage.FILM);
            }
            case FILM -> film(client, meridian);
            case CLOSE -> {
                if (!UiChecks.framesRead()) {
                    return false;
                }
                Screen scene = client.gui.screen();
                scene.onClose();
                UiChecks.require(client.gui.screen() != scene && module.meridianPanel() != null, "关掉示范没回到经脉窗口");
                index++;
                next(Stage.SELECT);
            }
        }
        return index == MERIDIANS.size();
    }

    private void film(Minecraft client, String meridian) {
        var view = ((SceneScreen) client.gui.screen()).pane().view();
        var frame = view.lastFrame();
        if (frame.isEmpty()) {
            return;
        }
        String name = String.format(Locale.ROOT, "aid-%s-%04d.png", meridian, ++frames);
        UiChecks.readFrame(client, image -> UiChecks.save(client, image, name));
        if (!view.timeline().finished()) {
            return;
        }
        var now = frame.get().actors().get("now").at();
        var opened = frame.get().actors().get("opened").at();
        UiChecks.require(frame.get().actors().size() == 2 && opened.x() + opened.y() >= now.x() + now.y(),
                "开了以后反而不如现在：" + meridian + " " + now + " " + opened);
        System.out.println("MERIDIAN_AID_DEMO " + meridian + " now=" + now + " opened=" + opened);
        next(Stage.CLOSE);
    }

    private static void pick(Minecraft client, BodyUiModule module, String meridian) {
        // 逐点找这条脉画在哪，再从真实界面点下去。
        BodyCanvas canvas = module.meridianPanel().canvas();
        for (int y = 2; y < canvas.height() - 2; y++) {
            for (int x = 2; x < canvas.width() - 2; x++) {
                var hit = canvas.pick(x, y);
                if (hit != null && hit.getTargetId().equals(meridian)) {
                    client.gui.screen().mouseClicked(UiChecks.mouse(canvas.x() + x, canvas.y() + y, 0), false);
                    client.gui.screen().mouseReleased(UiChecks.mouse(canvas.x() + x, canvas.y() + y, 0));
                    return;
                }
            }
        }
        throw new IllegalStateException("经脉窗口里点不到：" + meridian);
    }

    private void next(Stage target) {
        stage = target;
        ticks = 0;
    }
}
