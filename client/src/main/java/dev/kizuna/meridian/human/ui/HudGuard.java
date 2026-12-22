package dev.kizuna.meridian.human.ui;

import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import net.fabricmc.loader.api.FabricLoader;

/**
 * HUD 那两排图标直接挂在原版渲染上，没有窗口框架替它们兜底；画错不能连累游戏：
 * 正式包这一帧不画、警告一次，开发和测试环境照抛。
 */
final class HudGuard {
    private final boolean strict;
    private final BiConsumer<String, RuntimeException> warning;
    private final Set<String> warned = new HashSet<>();

    HudGuard(boolean strict, BiConsumer<String, RuntimeException> warning) {
        this.strict = strict;
        this.warning = warning;
    }

    static HudGuard standard() {
        // 严不严按运行环境定，警告写进游戏日志。
        return new HudGuard(development(), (row, failure) -> System.getLogger(HudGuard.class.getName())
                .log(System.Logger.Level.WARNING, HumanUiErrors.HUD_DRAW_FAILED + row, failure));
    }

    void run(String row, Runnable draw) {
        // 每帧都会再试，读数恢复正常后这一排自己回来。
        try {
            draw.run();
        } catch (RuntimeException failure) {
            if (strict) {
                throw failure;
            }
            // 渲染每秒几十帧，同一处错误只记一次日志。
            var trace = failure.getStackTrace();
            String origin = trace.length == 0 ? "" : trace[0].toString();
            if (warned.add(row + '|' + failure.getClass().getName() + '|' + origin)) {
                warning.accept(row, failure);
            }
        }
    }

    private static boolean development() {
        // 单元测试没有加载器，按开发环境处理。
        try {
            return FabricLoader.getInstance().isDevelopmentEnvironment();
        } catch (RuntimeException | LinkageError noLoader) {
            return true;
        }
    }
}
