package dev.kizuna.meridian.human.ui;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

/** HUD 画错时：正式包收住并只警告一次，开发和测试环境照抛。 */
public class HudGuardTest {
    @Test
    public void releaseBuildSkipsTheFrameAndWarnsOnce() {
        // 连着几帧同一处报错：游戏不受影响，日志只记一条；之后能画了照常画。
        List<String> warnings = new ArrayList<>();
        var guard = new HudGuard(false, (row, failure) -> warnings.add(row));
        var failure = new IllegalStateException("broken");
        for (int frame = 0; frame < 3; frame++) {
            guard.run("vitals", () -> {
                throw failure;
            });
        }
        int[] drawn = {0};
        guard.run("vitals", () -> drawn[0]++);
        assertEquals(List.of("vitals"), warnings);
        assertEquals(1, drawn[0]);
    }

    @Test
    public void developmentRethrows() {
        // 开发环境不吞错，免得问题被藏起来。
        var guard = new HudGuard(true, (row, failure) -> { });
        var failure = new IllegalStateException("broken");
        assertSame(failure, assertThrows(IllegalStateException.class, () -> guard.run("armor", () -> {
            throw failure;
        })));
    }
}
