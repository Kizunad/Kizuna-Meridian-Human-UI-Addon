package dev.kizuna.meridian.human.ui.smoke;

import dev.kizuna.inventoryui.client.ClientModule;
import dev.kizuna.inventoryui.client.InventoryUiClient;
import dev.kizuna.inventoryui.workspace.UiVersion;
import dev.kizuna.meridian.progression.client.ClientProgression;
import dev.kizuna.meridian.ui.client.BodyUiModule;
import dev.kizuna.meridian.ui.client.OpeningInformation;
import io.wispforest.owo.ui.component.LabelComponent;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.core.UIComponent;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWCursorPosCallback;

/**
 * 只验经脉窗口下面的「开脉」：没读内观卷、真元不够、真元够了三种情形各截一张，按钮每次都在；
 * 灰着时点开能看到差多少、不能凝聚；补够以后点一次「凝聚真元」就开始开脉、再点一次就停；
 * 被服务端拒绝时红字直接写出原因。新版里操作窗口自己打开的位置不能压住经脉窗口里能点的东西，条件清单不露半行。
 * 缺省在新版界面里验；{@code meridian.openingEntryClassic} 为真时切到旧版界面验。
 */
final class OpeningEntryJourney {
    private static final String OK_MARKER = "HUMAN_UI_SMOKE_OK opening-entry";
    private static final int TIMEOUT_TICKS = 6000;
    private static final int SETTLE_TICKS = 40;
    private static final int REASON_TICKS = 20;
    private static final int GUI_SCALE = 2;
    private static final long SEED = 5;
    private static final String MERIDIANS = "meridian_ui:meridians";
    private static final String ENTRY = "meridian-rail-meridian_ui-meridian_operation";
    private static final String ACTION = "opening-action";
    private static final String ACTIONS = "meridian-actions";
    private static final String FEEDBACK_TEXT = "feedback-text";
    private static final String UNLOCK = "meridian progression unlock";
    private static final String LOCK_INNER_VISION = "meridian progression reset inner_vision";
    private static final String FILL = "meridian qi set @s 18 all lumen 0.01";
    private static final String DRAIN = "meridian qi set @s 1 all lumen 0.01";
    private static final String CLASSIC_PROPERTY = "meridian.openingEntryClassic";
    private static final String CHINESE = "zh_cn";

    private enum Stage { CREATE, SETUP, OPEN, UNREAD, SHORT, DETAILS, FILLED, RUNNING, PAUSED, REJECTED, DONE }

    private final String world = "opening-entry-" + System.currentTimeMillis();
    private final UiVersion version = Boolean.getBoolean(CLASSIC_PROPERTY) ? UiVersion.CLASSIC : UiVersion.MODERN;
    private final String prefix = "opening-entry-" + version.name().toLowerCase(java.util.Locale.ROOT) + "-";
    private Stage stage = Stage.CREATE;
    private BodyUiModule module;
    private CompletableFuture<Void> serverWork;
    private int ticks;
    private int totalTicks;
    private int failedTicks;
    private int activeTicks;
    private int attempts;
    private long clickedAt;

    void register() {
        // 这个入口只在验收源集里；失败退出游戏并留下 Gradle 堆栈。
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                tick(client);
            } catch (Exception failure) {
                throw new IllegalStateException("开脉按钮验收失败：" + stage, failure);
            }
        });
    }

    private void tick(Minecraft client) throws Exception {
        if (++totalTicks > TIMEOUT_TICKS) {
            throw new IllegalStateException("开脉按钮验收超时：" + stage);
        }
        if (client.gui.screen() instanceof AccessibilityOnboardingScreen) {
            client.gui.setScreen(new TitleScreen());
        }
        if (module == null && client.gui.overlay() == null) {
            module = FabricLoader.getInstance().getEntrypoints("kizuna_inventory_ui", ClientModule.class).stream()
                    .filter(BodyUiModule.class::isInstance).map(BodyUiModule.class::cast).findFirst().orElseThrow();
            // 进世界之前就定下用哪一版界面，后面窗口都按这一版开。
            InventoryUiClient.runtime().uiVersion(version);
        }
        if (stage == Stage.CREATE && client.gui.screen() instanceof TitleScreen && client.gui.overlay() == null) {
            // 新运行目录默认英文：先切到中文并等重载结束，再建世界；只改本次运行，不写进选项文件。
            if (!CHINESE.equals(client.getLanguageManager().getSelected())) {
                client.getLanguageManager().setSelected(CHINESE);
                client.reloadResourcePacks();
                return;
            }
            createWorld(client);
            return;
        }
        // 进了世界、进度和服务端对上了才往下走，和玩家看到载入画面结束是同一个时刻。
        if (client.player == null || !ClientProgression.synchronizedWithServer()) {
            return;
        }
        if (serverWork != null) {
            if (!serverWork.isDone()) {
                return;
            }
            serverWork.join();
            serverWork = null;
        }
        ticks++;
        switch (stage) {
            case SETUP -> {
                // 先只缺内观卷：札记已读，服务端还不发开脉卡片。
                run(client, UNLOCK, LOCK_INNER_VISION);
                next(Stage.OPEN);
            }
            case OPEN -> {
                // 等解锁传回客户端、身体快照到了再开窗口。
                if (!ClientProgression.canCultivate() || ClientProgression.canInspect()
                        || module.snapshot() == null || ticks < SETTLE_TICKS) {
                    return;
                }
                client.options.guiScale().set(GUI_SCALE);
                client.resizeGui();
                InventoryUiClient.runtime().openWorkspace();
                InventoryUiClient.runtime().open(MERIDIANS, null);
                next(Stage.UNREAD);
            }
            case UNREAD -> {
                if (!hovered(client, "1-unread")) {
                    return;
                }
                UiChecks.click(client, entry(), 0);
                UiChecks.require(module.openingOperationRoot() == null, "没有目标时点灰按钮打开了空窗口");
                run(client, UNLOCK);
                next(Stage.SHORT);
            }
            case SHORT -> {
                // 新号只有出生带的那点真元。
                if (!ClientProgression.canInspect() || !hovered(client, "2-short")) {
                    return;
                }
                UiChecks.click(client, entry(), 0);
                next(Stage.DETAILS);
            }
            case DETAILS -> {
                if (ticks < SETTLE_TICKS) {
                    return;
                }
                UiChecks.require(module.openingOperationRoot() != null, "真元不够时点不开操作窗口");
                if (version == UiVersion.MODERN) {
                    checkModernLayout();
                }
                UiChecks.capture(client, prefix + "3-details.png");
                UiChecks.click(client, action(), 0);
                run(client, FILL);
                next(Stage.FILLED);
            }
            case FILLED -> {
                if (ticks < SETTLE_TICKS) {
                    return;
                }
                UiChecks.require(!module.snapshot().hasOpeningTask(), "真元不够时点灰的凝聚真元也开始了");
                UiChecks.capture(client, prefix + "4-ready.png");
                gather(client);
                next(Stage.RUNNING);
            }
            case RUNNING -> running(client);
            case PAUSED -> paused(client);
            case REJECTED -> rejected(client);
            case DONE -> {
                // 截图在后台线程写盘，留一会儿再退。
                if (ticks == SETTLE_TICKS) {
                    client.stop();
                }
            }
            default -> { /* 建世界由上面的条件处理。 */ }
        }
    }

    private void checkModernLayout() {
        // 提示叫玩家去吐纳：刚打开的操作窗口不能压住按钮、页签、说明图标和「示范」，条件要一条不缺地露出来。
        var operation = (FlowLayout) module.openingOperationRoot();
        var meridians = module.meridianPanel().root();
        for (String id : List.of(ACTIONS, "info", "meridian-tab-scene", "meridian-tab-data")) {
            UiChecks.requireSeparate(operation, meridians.childById(UIComponent.class, id));
        }
        var demo = module.meridianPanel().canvas().demoToggleArea();
        UiChecks.require(demo.left() >= operation.x() + operation.width() || demo.right() <= operation.x()
                || demo.top() >= operation.y() + operation.height() || demo.bottom() <= operation.y(),
                "操作窗口盖住了「示范」：" + demo);
        var details = operation.childById(UIComponent.class, "details");
        for (UIComponent row : operation.childById(FlowLayout.class, "meters").children()) {
            UiChecks.requireInside(details, row);
        }
    }

    private void gather(Minecraft client) {
        // 点一次「凝聚真元」并记下时刻、服务端走到第几刻、手里的身体版本；没成时靠这三样分清是卡顿作废还是被拒。
        attempts++;
        failedTicks = 0;
        clickedAt = System.nanoTime();
        report(client, "CLICK");
        UiChecks.click(client, action(), 0);
    }

    private void running(Minecraft client) {
        // 以服务端推来的任务为准：在进行中连续留够时间才算开始，刚点下去的等待确认不算。
        if (OpeningInformation.active(module.snapshot())) {
            if (activeTicks++ == 0) {
                report(client, "ACTIVE");
            }
            if (activeTicks == SETTLE_TICKS) {
                report(client, "HELD");
                UiChecks.capture(client, prefix + "5-running.png");
                UiChecks.click(client, action(), 0);
                next(Stage.PAUSED);
            }
            return;
        }
        if (activeTicks > 0) {
            report(client, "STOPPED");
            throw new IllegalStateException("开脉开始以后又自己停了");
        }
        var reason = failure();
        if (reason == null) {
            return;
        }
        // 条件够了点一次就得成；红字出来留一张图再判失败。
        if (failedTicks++ == 0) {
            report(client, "FAILED");
            UiChecks.capture(client, prefix + "5-failed.png");
        }
        if (failedTicks > REASON_TICKS) {
            throw new IllegalStateException("条件够了，点一次「凝聚真元」没成：" + reason.text().getString());
        }
    }

    private void paused(Minecraft client) {
        // 点一次就得停；停稳以后先在服务端抽掉真元、画面还没跟上时再点，服务端必然按真元不足拒绝。
        UiChecks.require(failure() == null, "点一次「暂停凝聚」没成");
        if (OpeningInformation.active(module.snapshot())) {
            ticks = 0;
            return;
        }
        if (ticks < SETTLE_TICKS) {
            return;
        }
        report(client, "PAUSED");
        run(client, DRAIN);
        gather(client);
        next(Stage.REJECTED);
    }

    private void rejected(Minecraft client) {
        // 光标不碰红字，原因要直接读得到，而且整行都在窗口里。
        var reason = failure();
        if (reason == null) {
            ticks = 0;
            return;
        }
        if (ticks < REASON_TICKS) {
            return;
        }
        report(client, "REJECTED");
        UiChecks.require(reason.text().getString().contains("真元不足"),
                "红字没有写出被拒的原因：" + reason.text().getString());
        UiChecks.requireInside(module.openingOperationRoot(), reason);
        UiChecks.capture(client, prefix + "6-rejected.png");
        System.out.println(OK_MARKER + " " + version + " unread/short/details/ready/running/paused/rejected");
        next(Stage.DONE);
    }

    private LabelComponent failure() {
        // 操作窗口按钮上方的红字；没出错时这个控件不在。
        var root = (FlowLayout) module.openingOperationRoot();
        return root.childById(LabelComponent.class, FEEDBACK_TEXT);
    }

    private void report(Minecraft client, String event) {
        // 日志里一行写全，不用对着别的模组的输出猜当时发生了什么。
        var body = module.snapshot();
        System.out.println("OPENING_ENTRY_" + event + " attempt=" + attempts
                + " elapsedMillis=" + (System.nanoTime() - clickedAt) / 1_000_000
                + " serverTick=" + client.getSingleplayerServer().getTickCount()
                + " revision=" + body.getRevision()
                + " task=" + body.getOpeningTask().getStatus()
                + " heldMillis=" + body.getOpeningTask().getHeldMillis());
    }

    private void createWorld(Minecraft client) {
        var info = new LevelSettings(world, GameType.SURVIVAL,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false /* hardcore */, false /* locked */),
                true /* allowCommands */, WorldDataConfiguration.DEFAULT);
        next(Stage.SETUP);
        client.createWorldOpenFlows().createFreshLevel(world, info,
                new WorldOptions(SEED, false /* generateStructures */, false /* generateBonusChest */),
                registry -> registry.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private boolean hovered(Minecraft client, String shot) {
        // 光标停在按钮上等悬停说明出来再截；按钮不在就是这次要修的毛病。
        if (ticks < SETTLE_TICKS || module.meridianPanel() == null) {
            return false;
        }
        var button = entry();
        if (ticks < SETTLE_TICKS * 2) {
            cursor(client, button.x() + button.width() / 2.0, button.y() + button.height() / 2.0);
            return false;
        }
        UiChecks.require(button.tooltip() != null && !button.tooltip().isEmpty(), "灰按钮没有说差什么");
        UiChecks.requireInside(module.meridianPanel().root(), button);
        UiChecks.capture(client, prefix + shot + ".png");
        return true;
    }

    private UIComponent entry() {
        var found = module.meridianPanel().root().childById(UIComponent.class, ENTRY);
        UiChecks.require(found != null, "经脉窗口里没有「开脉」：" + stage);
        return found;
    }

    private UIComponent action() {
        // 操作窗口底部的「凝聚真元」。
        var root = (FlowLayout) module.openingOperationRoot();
        return root.childById(UIComponent.class, ACTION);
    }

    private static void cursor(Minecraft client, double guiX, double guiY) {
        // 把界面坐标换成窗口像素交给窗口的光标回调，不受桌面上系统光标的位置影响。
        long handle = client.getWindow().handle();
        double scale = client.getWindow().getGuiScale();
        GLFWCursorPosCallback callback = GLFW.glfwSetCursorPosCallback(handle, null);
        GLFW.glfwSetCursorPosCallback(handle, callback);
        UiChecks.require(callback != null, "窗口没有光标回调");
        callback.invoke(handle, guiX * scale, guiY * scale);
    }

    private void run(Minecraft client, String... commands) {
        // 走管理员用的同一条命令，在真正的服务器线程上执行；没执行完不进下一步。
        UUID id = client.player.getUUID();
        var server = client.getSingleplayerServer();
        serverWork = CompletableFuture.runAsync(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            for (String command : commands) {
                UiChecks.require(UiChecks.runCommand(player, command) > 0, "命令失败：" + command);
            }
        }, server);
    }

    private void next(Stage target) {
        stage = target;
        ticks = 0;
        System.out.println("OPENING_ENTRY_STAGE " + target);
    }
}
