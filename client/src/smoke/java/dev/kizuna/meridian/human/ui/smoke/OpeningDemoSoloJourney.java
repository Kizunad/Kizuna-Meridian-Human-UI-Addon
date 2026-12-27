package dev.kizuna.meridian.human.ui.smoke;

import dev.kizuna.inventoryui.client.ClientModule;
import dev.kizuna.inventoryui.client.InventoryUiClient;
import dev.kizuna.inventoryui.workspace.UiVersion;
import dev.kizuna.meridian.progression.client.ClientProgression;
import dev.kizuna.meridian.ui.client.BodyUiModule;
import java.nio.file.Files;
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

/**
 * 只验经脉窗口里的示范：新开一个世界、解锁内观、打开经脉窗口，把「示范」放一遍，再把四条脉的「开通以后」各放一遍。
 * 整套冒烟里示范排在残卷闭环之后，前面任何一步挂了都走不到它；这个入口不走那一长串。
 * 缺省在新版界面里验（玩家缺省看到的）；{@code meridian.openingDemoClassic} 为真时切到旧版界面验。
 * 用中文录：留下的图要给人看示范里的字排得对不对。
 */
final class OpeningDemoSoloJourney {
    static final String OK_MARKER = "OPENING_DEMO_JOURNEY_OK";
    private static final int TIMEOUT_TICKS = 9000;
    private static final int SETTLE_TICKS = 20;
    private static final int GUI_SCALE = 2;
    private static final long SEED = 5;
    private static final String MERIDIANS = "meridian_ui:meridians";
    private static final String UNLOCK = "meridian progression unlock";
    private static final String OK_FILE = "opening-demo-ok.txt";
    private static final String CLASSIC_PROPERTY = "meridian.openingDemoClassic";
    private static final String CHINESE = "zh_cn";

    private enum Stage { CREATE, SETUP, OPEN, FILM, AID, DONE }

    private final String world = "opening-demo-" + System.currentTimeMillis();
    private final UiVersion version = Boolean.getBoolean(CLASSIC_PROPERTY) ? UiVersion.CLASSIC : UiVersion.MODERN;
    private final OpeningDemoJourney openingDemo =
            new OpeningDemoJourney("opening-demo-" + version.name().toLowerCase(java.util.Locale.ROOT));
    private final MeridianAidJourney aidDemos = new MeridianAidJourney();
    private Stage stage = Stage.CREATE;
    private BodyUiModule module;
    private CompletableFuture<Void> serverWork;
    private int ticks;
    private int totalTicks;

    void register() {
        // 这个入口只在验收源集里；失败退出游戏并留下 Gradle 堆栈。
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                tick(client);
            } catch (Exception failure) {
                throw new IllegalStateException("开脉示范单独验收失败：" + stage, failure);
            }
        });
    }

    private void tick(Minecraft client) throws Exception {
        if (++totalTicks > TIMEOUT_TICKS) {
            throw new IllegalStateException("开脉示范单独验收超时：" + stage);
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
                unlock(client);
                next(Stage.OPEN);
            }
            case OPEN -> {
                // 等解锁传回客户端、身体快照到了再开窗口。
                if (!ClientProgression.canCultivate() || module.snapshot() == null || ticks < SETTLE_TICKS) {
                    return;
                }
                client.options.guiScale().set(GUI_SCALE);
                client.resizeGui();
                InventoryUiClient.runtime().openWorkspace();
                InventoryUiClient.runtime().open(MERIDIANS, null);
                next(Stage.FILM);
            }
            case FILM -> {
                if (ticks < SETTLE_TICKS || module.meridianPanel() == null) {
                    return;
                }
                if (openingDemo.tick(client, module.meridianPanel().canvas())) {
                    next(Stage.AID);
                }
            }
            case AID -> {
                // 同一个窗口里接着验：点没开的脉，看「开通以后」的四段示范。
                if (ticks < SETTLE_TICKS || !aidDemos.tick(client, module)) {
                    return;
                }
                Files.writeString(client.gameDirectory.toPath().resolve(OK_FILE),
                        "opening demo played to the end in the meridian window and folded");
                System.out.println(OK_MARKER + " " + version + " prompt/gauges/hold/opened/fold");
                next(Stage.DONE);
                client.stop();
            }
            default -> { /* 建世界和结束两个阶段由上面的条件处理。 */ }
        }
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

    private void unlock(Minecraft client) {
        // 走管理员用的同一条命令，在真正的服务器线程上执行；没执行完不进下一步。
        UUID id = client.player.getUUID();
        var server = client.getSingleplayerServer();
        serverWork = CompletableFuture.runAsync(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            UiChecks.require(UiChecks.runCommand(player, UNLOCK) == 1, "命令失败：" + UNLOCK);
        }, server);
    }

    private void next(Stage target) {
        stage = target;
        ticks = 0;
        System.out.println("OPENING_DEMO_STAGE " + target);
    }
}
