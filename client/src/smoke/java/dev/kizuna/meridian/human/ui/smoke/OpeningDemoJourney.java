package dev.kizuna.meridian.human.ui.smoke;

import dev.kizuna.inventoryui.client.scene.ScenePane;
import dev.kizuna.meridian.ui.client.BodyCanvas;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;

/**
 * 经脉窗口右上角的「示范」：点开，把开脉示范从头放到尾，隔几刻留一张图（{@code <前缀>-0001.png} 起）；
 * 核对按键提示出现过、三条横条都画过、计时走满过、经脉开成了，再点一下收起。
 */
final class OpeningDemoJourney {
    private static final int FILM_INTERVAL = 4;
    private static final int TIMEOUT = 2400;
    private static final int OPEN_PATIENCE_TICKS = 200;
    private static final int GAUGES = 3;
    private static final double ON = 0.5;
    private static final String HOLD = "hold";
    private static final String OPENED = "opened";
    private static final String GAUGE = "gauge.";
    private static final String LINE = ".line";

    private enum Stage { OPEN, FILM, CLOSE, DONE }

    private final String framePrefix;
    private Stage stage = Stage.OPEN;
    private int ticks;
    private int frames;
    private int gauges;
    private boolean prompted;
    private boolean held;
    private boolean opened;

    /** @param framePrefix 留图的文件名前缀；同一个运行目录里跑几种界面时靠它分开 */
    OpeningDemoJourney(String framePrefix) {
        this.framePrefix = java.util.Objects.requireNonNull(framePrefix);
    }

    /**
     * 每个客户端刻调一次。
     *
     * @return 示范放完并且收起了
     */
    boolean tick(Minecraft client, BodyCanvas canvas) {
        // 示范按自己的钟走，这里跟着它的进度，不数刻。
        if (++ticks > TIMEOUT) {
            throw new IllegalStateException("开脉示范超时，停在 " + stage);
        }
        switch (stage) {
            case OPEN -> {
                // 身体还没摆上画布时点了不放、也不改什么；隔一刻再点，等过了头才算失败。
                canvas.toggleDemo();
                if (canvas.demoPane().isEmpty()) {
                    UiChecks.require(ticks < OPEN_PATIENCE_TICKS, "点「示范」没有放出开脉示范");
                    return false;
                }
                stage = Stage.FILM;
            }
            case FILM -> film(client, canvas);
            case CLOSE -> {
                if (!UiChecks.framesRead()) {
                    return false;
                }
                UiChecks.require(prompted, "开脉示范里没出现过按键提示");
                UiChecks.require(gauges == GAUGES, "开脉示范应画三条横条，实际 " + gauges);
                UiChecks.require(held && opened, "开脉示范没演到计时走满、经脉开成：走满 " + held + "，开成 " + opened);
                canvas.toggleDemo();
                UiChecks.require(canvas.demoPane().isEmpty(), "再点一下「示范」没有收起");
                stage = Stage.DONE;
            }
            case DONE -> { }
        }
        return stage == Stage.DONE;
    }

    private void film(Minecraft client, BodyCanvas canvas) {
        ScenePane pane = canvas.demoPane()
                .orElseThrow(() -> new IllegalStateException("开脉示范放到一半不见了"));
        var frame = pane.view().lastFrame();
        if (frame.isEmpty()) {
            return;
        }
        Map<String, Double> values = frame.get().values();
        prompted |= !frame.get().prompts().isEmpty();
        held |= values.getOrDefault(HOLD, 0.0) >= 1;
        opened |= values.getOrDefault(OPENED, 0.0) >= ON;
        int shown = (int) values.keySet().stream()
                .filter(name -> name.startsWith(GAUGE) && !name.endsWith(LINE))
                .count();
        gauges = Math.max(gauges, shown);
        if (ticks % FILM_INTERVAL == 0) {
            String name = String.format(Locale.ROOT, "%s-%04d.png", framePrefix, ++frames);
            UiChecks.readFrame(client, image -> UiChecks.save(client, image, name));
        }
        if (pane.view().timeline().finished()) {
            stage = Stage.CLOSE;
        }
    }
}
