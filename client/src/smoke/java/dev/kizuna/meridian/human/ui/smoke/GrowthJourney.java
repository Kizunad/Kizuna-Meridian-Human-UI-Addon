package dev.kizuna.meridian.human.ui.smoke;

import com.mojang.blaze3d.platform.NativeImage;
import dev.kizuna.inventoryui.client.ClientModule;
import dev.kizuna.inventoryui.client.InventoryUiClient;
import dev.kizuna.inventoryui.workspace.UiVersion;
import dev.kizuna.meridian.progression.client.ClientProgression;
import dev.kizuna.meridian.technique.fabric.TechniqueFabric;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.CastEntry;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.CastRequest;
import dev.kizuna.meridian.technique.protocol.pb.TechniqueMessages.TechniqueReference;
import dev.kizuna.meridian.ui.api.MeridianSceneExtension;
import dev.kizuna.meridian.ui.client.BodyUiModule;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import static com.google.common.base.Preconditions.checkState;

/**
 * 真实整合服里练身体：先截一张没练过的体表窗口，再真起「蹲马步」「打木桩」两门功法（走正式功法服务，
 * 由 Human 的训练宿主在功法练完时记账），每门练完打开新版体表窗口，用原版 /tick sprint 快进让练过的劲长成，
 * 看着成长数字在窗口里变出来。全程按帧存图，事后拼成两段录像；另截没练过、练过两张对比。
 */
public final class GrowthJourney {
    private static final int TIMEOUT_TICKS = 12_000;
    private static final long WORLD_SEED = 5;
    private static final int GUI_SCALE = 2;
    /** 世界建好、服务端推完第一份身体后再动手。 */
    private static final int SETTLE_TICKS = 60;
    /** 开着窗口停留多久（录像里看得清数字）。 */
    private static final int HOLD_TICKS = 50;
    /** 两门功法都是 31 秒起式加 1 秒收势；多等两秒等结束事件和身体推送。 */
    private static final int CAST_TICKS = 32 * 20 + 40;
    /** 练完到窗口里出现「没长成」那一行，最多等这么久。 */
    private static final int PENDING_LIMIT_TICKS = 200;
    /** 快进的游戏刻数：巩固半衰期 600 秒 = 12000 刻，快进一个半衰期长成一半。 */
    private static final int SPRINT_TICKS = 12_000;
    /** 快进期间等数字出来的上限（真实客户端刻）。 */
    private static final int SPRINT_LIMIT_TICKS = 4_000;
    /**
     * 录像机位，由 smoke 里的相机混入（GrowthRecordingCamera）读：镜头实体仍是本人（盔甲架当镜头时原版不画本地玩家），
     * 只把相机摆到固定位置。angle 是相机偏离人物正前方的角度（度），distance 离取景中心多远，lift 比取景中心高多少，
     * ahead 取景中心在人物前方多远，height 取景中心离脚多高。
     */
    public record Shot(float angle, double distance, double lift, double ahead, double height) { }
    /** 蹲马步：斜前方，看得见整个扎马。 */
    private static final Shot STANCE_SHOT = new Shot(30, 3.6, 0.8, 0.3, 0.8);
    /** 打木桩：正侧面，取景中心在人和桩之间，人、桩、拳的落点同框。 */
    private static final Shot DRILL_SHOT = new Shot(90, 3.8, 0.5, 1.0, 1.1);
    /** 快进：前方略偏、平视，人站着，天色在背后变。 */
    private static final Shot SPRINT_SHOT = new Shot(20, 4.5, 0.1, 0.3, 1.0);
    /** 打木桩的快进：仍取正侧面（桩在人正前方，前方机位会被桩挡住人），离远一点、平视，看得见天色。 */
    private static final Shot DRILL_SPRINT_SHOT = new Shot(90, 4.5, 0.2, 1.0, 1.0);
    /** 当前机位；null 表示不在拍，相机照原版。客户端渲染线程读写。 */
    private static volatile Shot shot;
    /** 起式时人物平视：拳打在桩的中段，镜头由机位决定，不再靠人物俯仰。 */
    private static final float PLAYER_PITCH = 0;
    /** 练功时的减速会把视野收窄（growth5 里人只剩半身），拍摄期间把视野特效关掉。 */
    /** 拍摄前玩家自己的视野特效比例，练完还原。 */
    private double fovEffect = 1;
    private static final String HORSE_STANCE = "meridian_peddler:horse_stance";
    private static final String DUMMY_DRILL = "meridian_villager:dummy_drill";
    private static final String GROWTH = "meridian_human_ui.growth.";
    private static final String MUSCLE = GROWTH + "muscle";
    private static final String PENDING = GROWTH + "pending";
    private static final String HARDNESS = GROWTH + "hardness";

    private enum Stage {
        CREATE, SETUP, UNTRAINED, STANCE_OPEN, STANCE_CAST, STANCE_PENDING, STANCE_SPRINT, STANCE_HOLD,
        DRILL_OPEN, DRILL_CAST, DRILL_PENDING, DRILL_SPRINT, DRILL_HOLD, PROPS, DONE
    }

    private final Film film = new Film();
    private Stage stage = Stage.CREATE;
    private int totalTicks;
    private int ticks;
    private boolean sprinted;
    /** 本轮快进已经叫停过：停止命令要过几刻才生效，只发一次，免得刷屏。 */
    private boolean stopSent;
    /**
     * 本轮快进已经真的跑起来过。快进命令在服务端线程上执行，头几刻客户端还看不到在快进；
     * 打木桩的硬度那一行快进前就可能已经有了，不等快进真跑起来会误判「快进完了」，提前撤机位开窗（growth-film 第三版的毛病）。
     */
    private boolean sprintSeen;
    /** 等快进真跑起来的上限（客户端刻）；机器再快也够服务端执行命令，超了就当快进已经跑完。 */
    private static final int SPRINT_START_TICKS = 100;
    /**
     * 快进前把天拨到日出：快进 12000 刻从日出走到日落，人一直看得清，天色在背后由早到晚。
     * 从正午起会走到半夜，第三版后一半整段黑。
     */
    private static final String SPRINT_START_TIME = "time set 0";
    /** 练身器械（Human 里的石锁、铁砂盆）实拍：摆好后等几刻让方块和手里的物品画出来，再依次换机位截图。 */
    private static final int PROPS_SETTLE_TICKS = 40;
    /** 器械全景：斜前方稍高，看得见人手里提着石锁、地上的石锁和摆着的砂盆。 */
    private static final Shot PROPS_WIDE_SHOT = new Shot(35, 4.2, 1.4, 1.0, 0.7);
    /** 器械近景：取景中心落在两件器械之间的地面。 */
    private static final Shot PROPS_CLOSE_SHOT = new Shot(25, 2.4, 0.9, 1.3, 0.3);
    /** 第一人称往下看的角度：手里的石锁和面前地上的两件器械同框。 */
    private static final int PROPS_FIRST_PERSON_PITCH = 40;
    private static final String STONE_LOCK = "meridian_human_host:stone_lock";
    private static final String SAND_BASIN = "meridian_human_host:sand_basin";
    private BodyUiModule module;

    public static Shot shot() {
        // 给相机混入读当前机位。
        return shot;
    }

    void register() {
        // 验收入口仅进入 smoke 源集，发布 JAR 不识别此流程。
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        // 每个客户端刻推进一步；录着的时候每刻都交一帧。
        checkState(++totalTicks < TIMEOUT_TICKS, "练身体验收超时：" + stage);
        if (client.gui.screen() instanceof AccessibilityOnboardingScreen) {
            client.gui.setScreen(new TitleScreen());
        }
        if (stage == Stage.CREATE && client.gui.screen() instanceof TitleScreen && client.gui.overlay() == null) {
            createWorld(client);
            return;
        }
        if (stage == Stage.DONE) {
            if (film.idle()) {
                client.stop();
            }
            return;
        }
        if (client.player == null || !ClientProgression.synchronizedWithServer()) {
            return;
        }
        if (module == null) {
            module = FabricLoader.getInstance().getEntrypoints("kizuna_inventory_ui", ClientModule.class).stream()
                    .filter(BodyUiModule.class::isInstance).map(BodyUiModule.class::cast).findFirst().orElseThrow();
        }
        ticks++;
        film.frame(client);
        advance(client);
    }

    private void advance(Minecraft client) {
        // 每一步等真实的服务端结果（身体推送里的成长账）到了窗口里再往下走。
        switch (stage) {
            case SETUP -> {
                if (ticks == 1) {
                    setup(client);
                }
                if (ticks >= SETTLE_TICKS) {
                    // 开拍前不许有任何界面开着（例如进世界弹出的选出身界面会盖住画面）：有就立刻失败，不白跑整段。
                    // 出身选择由 kz 在 build/smoke 运行目录的配置里关掉，所以本流程不要另指 smokeRunDir。
                    checkState(client.gui.screen() == null, "开拍前还开着界面："
                            + (client.gui.screen() == null ? "" : client.gui.screen().getClass().getName()));
                    open(client);
                    next(Stage.UNTRAINED);
                }
            }
            case UNTRAINED -> {
                if (ticks < HOLD_TICKS) {
                    return;
                }
                checkState(growthKeys().isEmpty(), "还没练，体表窗口就有成长行：" + growthKeys());
                UiChecks.capture(client, "growth-untrained.png");
                film.start(client, "horse-stance");
                next(Stage.STANCE_OPEN);
            }
            case STANCE_OPEN -> hold(client, Stage.STANCE_CAST, HORSE_STANCE);
            case STANCE_CAST -> waitCast(client, Stage.STANCE_PENDING);
            case STANCE_PENDING -> pending(client, Stage.STANCE_SPRINT, "growth-stance-pending.png");
            case STANCE_SPRINT -> sprint(client, MUSCLE, Stage.STANCE_HOLD, "growth-after-stance.png");
            case STANCE_HOLD -> {
                if (ticks < HOLD_TICKS) {
                    return;
                }
                film.stop();
                film.start(client, "dummy-drill");
                next(Stage.DRILL_OPEN);
            }
            case DRILL_OPEN -> hold(client, Stage.DRILL_CAST, DUMMY_DRILL);
            case DRILL_CAST -> waitCast(client, Stage.DRILL_PENDING);
            case DRILL_PENDING -> pending(client, Stage.DRILL_SPRINT, "growth-drill-pending.png");
            case DRILL_SPRINT -> sprint(client, HARDNESS, Stage.DRILL_HOLD, "growth-trained.png");
            case DRILL_HOLD -> {
                if (ticks < HOLD_TICKS) {
                    return;
                }
                film.stop();
                next(Stage.PROPS);
            }
            case PROPS -> props(client);
            default -> { /* 建世界和退出由 tick 处理。 */ }
        }
    }

    private void hold(Minecraft client, Stage after, String technique) {
        // 先开着窗口停一会儿（练之前的数字），再关窗、换上这门功法的机位、关视野特效、藏界面、真起功法。
        // 快进会把天跳到夜里，起式前拨回正午；打木桩前才在面前立桩，免得蹲马步时桩挡住人。
        if (ticks < HOLD_TICKS) {
            return;
        }
        boolean drill = technique.equals(DUMMY_DRILL);
        client.gui.setScreen(null);
        shot = drill ? DRILL_SHOT : STANCE_SHOT;
        client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        fovEffect = client.options.fovEffectScale().get();
        client.options.fovEffectScale().set(0.0);
        hud(client, false);
        server(client, player -> {
            UiChecks.runCommand(player, "time set noon");
            UiChecks.runCommand(player, "weather clear");
            // 背景里别有游荡的生物（上回有着火的怪闯进画面）；没有可杀的时命令回 0，不核。
            UiChecks.runCommand(player, "kill @e[type=!player]");
            if (drill) {
                checkState(UiChecks.runCommand(player, "fill 0 -60 1 0 -59 1 oak_log") > 0, "立桩失败");
            }
            checkState(UiChecks.runCommand(player, "tp @a 0.5 -60 -0.5 0 " + PLAYER_PITCH) > 0, "站位失败");
            String outcome = cast(player, technique);
            System.out.println("GROWTH_CAST " + technique + " " + outcome);
            checkState(outcome.startsWith("WARMUP"), technique + " 没起成：" + outcome);
        });
        next(after);
    }

    private void waitCast(Minecraft client, Stage after) {
        // 功法自己练完（不打断）；练到一半记一次镜头离人多远，方便看片时对上机位；练完切回第一人称、还原视野特效和界面再开体表窗口。
        if (ticks == CAST_TICKS / 2) {
            var camera = client.gameRenderer.mainCamera();
            System.out.println("GROWTH_CAMERA " + client.options.getCameraType() + " detached=" + camera.isDetached()
                    + " distance=" + String.format("%.2f", camera.position().distanceTo(client.player.getEyePosition())));
        }
        if (ticks < CAST_TICKS) {
            return;
        }
        shot = null;
        client.options.setCameraType(CameraType.FIRST_PERSON);
        client.options.fovEffectScale().set(fovEffect);
        hud(client, true);
        open(client);
        next(after);
    }

    private static void hud(Minecraft client, boolean shown) {
        // 等同按 F1：练功镜头里不要快捷栏和手，练完再还原。
        if (client.gui.hud.isHidden() == shown) {
            client.gui.hud.toggle();
        }
    }

    private void pending(Minecraft client, Stage after, String screenshot) {
        // 训练宿主在功法练完时记下待巩固负荷：窗口里要出现「没长成」那一行；出现了截图、快进。
        // 快进期间关窗、换快进机位拍人站着，天色在背后变（打木桩用侧面机位，免得桩挡人）；快进完再开窗截图。
        boolean shown = growthKeys().contains(PENDING);
        checkState(shown || ticks < PENDING_LIMIT_TICKS, "练完 " + PENDING_LIMIT_TICKS + " 刻，体表窗口还没有待巩固那一行："
                + growthKeys());
        if (!shown || ticks < HOLD_TICKS) {
            return;
        }
        UiChecks.capture(client, screenshot);
        server(client, player -> {
            UiChecks.runCommand(player, SPRINT_START_TIME);
            checkState(UiChecks.runCommand(player, "tick sprint " + SPRINT_TICKS) > 0, "快进命令没执行");
        });
        client.gui.setScreen(null);
        client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        hud(client, false);
        shot = after == Stage.DRILL_SPRINT ? DRILL_SPRINT_SHOT : SPRINT_SHOT;
        sprinted = true;
        stopSent = false;
        sprintSeen = false;
        next(after);
    }

    private void sprint(Minecraft client, String expected, Stage after, String screenshot) {
        // 快进中服务端按正式周期结算成长、推身体；等到这类成长的那一行出现、快进也结束了再截图。
        // 机器忙时快进跑不完：到了上限而那一行已经出来，就自己停掉快进照常截图；那一行没出来才算失败。
        // 快进真跑起来之前不算结束（见 sprintSeen）。
        boolean sprinting = client.getSingleplayerServer().tickRateManager().isSprinting();
        if (sprinting) {
            sprintSeen = true;
        }
        if (sprinted && !sprintSeen && ticks < SPRINT_START_TICKS) {
            return;
        }
        if (ticks >= SPRINT_LIMIT_TICKS) {
            checkState(growthKeys().contains(expected), "快进 " + SPRINT_TICKS + " 刻后体表窗口还没有 " + expected
                    + "：" + growthKeys());
            if (sprinting) {
                if (stopSent) {
                    return;
                }
                stopSent = true;
                System.out.println("GROWTH_SPRINT_STOPPED 到上限还在快进，已出现 " + expected + "，停掉快进");
                server(client, player -> UiChecks.runCommand(player, "tick sprint stop"));
                return;
            }
        }
        if (sprinting || !growthKeys().contains(expected)) {
            return;
        }
        if (sprinted) {
            // 快进刚结束：撤掉机位、开回体表窗口，再等一会儿让最后一份身体推到、画出来；天拨回正午，截图别是黑夜雨天。
            sprinted = false;
            shot = null;
            client.options.setCameraType(CameraType.FIRST_PERSON);
            hud(client, true);
            open(client);
            server(client, player -> {
                UiChecks.runCommand(player, "time set noon");
                UiChecks.runCommand(player, "weather clear");
            });
            ticks = 0;
            return;
        }
        if (ticks < 20) {
            return;
        }
        UiChecks.capture(client, screenshot);
        System.out.println("GROWTH_SHOWN " + screenshot + " " + lines());
        next(after);
    }

    private void props(Minecraft client) {
        // 练完两门以后实拍练身器械：撤掉木桩，面前地上摆一个石锁、一个铁砂盆（正面朝人），主手再拿一个石锁。
        // 依次截全景、近景（固定机位，第三人称）和第一人称（带快捷栏，看手里石锁的高度挡不挡视线）；三张都截完才算整段通过。
        int wide = PROPS_SETTLE_TICKS;
        int close = wide + PROPS_SETTLE_TICKS;
        int first = close + PROPS_SETTLE_TICKS;
        if (ticks == 1) {
            client.gui.setScreen(null);
            server(client, player -> {
                UiChecks.runCommand(player, "time set noon");
                UiChecks.runCommand(player, "weather clear");
                UiChecks.runCommand(player, "fill 0 -60 1 0 -59 1 air");
                // 木桩压过的草方块已变成泥土，换回草方块，免得画面里留一块土。
                UiChecks.runCommand(player, "setblock 0 -61 1 grass_block");
                checkState(UiChecks.runCommand(player, "tp @a 0.5 -60 -0.5 0 " + PLAYER_PITCH) > 0, "站位失败");
                checkState(UiChecks.runCommand(player, "setblock 1 -60 1 " + STONE_LOCK + "[facing=north]") > 0,
                        "摆石锁失败");
                checkState(UiChecks.runCommand(player, "setblock -1 -60 1 " + SAND_BASIN + "[facing=north]") > 0,
                        "摆砂盆失败");
                checkState(UiChecks.runCommand(player, "item replace entity @a weapon.mainhand with " + STONE_LOCK) > 0,
                        "拿石锁失败");
            });
            shot = PROPS_WIDE_SHOT;
            client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            hud(client, false);
        } else if (ticks == wide) {
            UiChecks.capture(client, "props-wide.png");
            shot = PROPS_CLOSE_SHOT;
        } else if (ticks == close) {
            UiChecks.capture(client, "props-close.png");
            shot = null;
            client.options.setCameraType(CameraType.FIRST_PERSON);
            hud(client, true);
            server(client, player -> UiChecks.runCommand(player,
                    "tp @a 0.5 -60 -0.5 0 " + PROPS_FIRST_PERSON_PITCH));
        } else if (ticks == first) {
            UiChecks.capture(client, "props-first-person.png");
            System.out.println("GROWTH_PROPS_SHOT props-wide.png props-close.png props-first-person.png");
            System.out.println("GROWTH_JOURNEY_OK " + growthKeys());
            next(Stage.DONE);
        }
    }

    private List<String> growthKeys() {
        // 体表窗口摘要里属于成长的那几行（取键名，语言无关）；窗口用的就是这份快照和这个扩展。
        var body = module.snapshot();
        if (body == null) {
            return List.of();
        }
        return MeridianSceneExtension.required().surfaceSummaryLines(body).stream()
                .map(Component::getContents).filter(TranslatableContents.class::isInstance)
                .map(contents -> ((TranslatableContents) contents).getKey())
                .filter(key -> key.startsWith(GROWTH)).toList();
    }

    private List<String> lines() {
        // 日志里留一份中文原文，事后对录像。
        var body = module.snapshot();
        return MeridianSceneExtension.required().surfaceSummaryLines(body).stream().map(Component::getString)
                .filter(line -> !line.isBlank()).toList();
    }

    private void setup(Minecraft client) {
        // 解锁检视、学两卷、开全脉、升到游炁；站在原点朝南（桩到打木桩前才立）。
        // 换天气、时间这类命令成功也可能回 0，只核学功法、开脉、升境界、摆桩、站位这几条。
        server(client, player -> {
            UiChecks.runCommand(player, "time set noon");
            UiChecks.runCommand(player, "weather clear");
            for (String command : List.of(
                    "meridian progression unlock",
                    "meridian technique learn @a meridian_peddler:road",
                    "meridian technique learn @a meridian_villager:outer",
                    "meridian opening complete @a all",
                    "meridian body realm @a wandering_qi",
                    "tp @a 0.5 -60 -0.5 0 10")) {
                checkState(UiChecks.runCommand(player, command) > 0, "准备命令失败：" + command);
            }
        });
    }

    private static String cast(ServerPlayer caster, String technique) {
        // 走正式功法服务起式（和按键发上来的是同一个入口）；回报阶段和失败原因。
        var definition = TechniqueFabric.service().registry().findLatest(technique).orElseThrow();
        var request = CastRequest.newBuilder()
                .setCastId("growth_" + UUID.randomUUID())
                .setBodyId(caster.getStringUUID())
                .setTechnique(TechniqueReference.newBuilder().setId(definition.getId())
                        .setVersion(definition.getVersion()))
                .setEntry(CastEntry.AUTO)
                .build();
        var outcome = TechniqueFabric.service().cast(caster.getUUID(), request);
        return outcome.getPhase() + " 失败=" + outcome.getFailure() + " " + outcome.getReason();
    }

    private void open(Minecraft client) {
        // 新版界面的体表窗口，玩家点「检视」打开的同一个入口。
        client.options.guiScale().set(GUI_SCALE);
        client.resizeGui();
        InventoryUiClient.runtime().uiVersion(UiVersion.MODERN);
        InventoryUiClient.runtime().openWorkspace();
        InventoryUiClient.runtime().open("meridian_ui:body", null);
    }

    private static void server(Minecraft client, java.util.function.Consumer<ServerPlayer> action) {
        // 命令和起式都在服务端线程做，客户端只看结果。
        var server = client.getSingleplayerServer();
        var id = client.player.getUUID();
        server.execute(() -> action.accept(server.getPlayerList().getPlayer(id)));
    }

    private void createWorld(Minecraft client) {
        // 固定种子平坦世界：地面在 -61，玩家脚下 -60。
        String world = "growth-" + System.currentTimeMillis();
        var info = new LevelSettings(world, GameType.SURVIVAL,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false /* hardcore */, false /* locked */),
                true /* allowCommands */, WorldDataConfiguration.DEFAULT);
        var options = new WorldOptions(WORLD_SEED, false /* structures */, false /* bonusChest */);
        next(Stage.SETUP);
        client.createWorldOpenFlows().createFreshLevel(world, info, options,
                registry -> registry.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private void next(Stage next) {
        // 日志记录阶段，便于定位卡在哪一步。
        // 带上录像的帧号，事后按阶段切片、加快放和快进的字幕。
        stage = next;
        ticks = 0;
        System.out.println("GROWTH_STAGE " + stage + " frame=" + film.index());
    }

    /** 录像：每两刻把整屏缩成一半存一张，文件名带真实毫秒，拼片时按真实间隔排。 */
    private static final class Film {
        private final AtomicInteger pending = new AtomicInteger();
        private Path clip;
        private int index;
        private int count;

        void start(Minecraft client, String name) {
            // 每段一个目录；上一次留下的帧先清掉。
            try {
                clip = client.gameDirectory.toPath().resolve("growth-film").resolve(name);
                Files.createDirectories(clip);
                try (var old = Files.list(clip)) {
                    for (Path file : old.toList()) {
                        Files.delete(file);
                    }
                }
                index = 0;
                System.out.println("GROWTH_FILM start " + name);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }

        void stop() {
            System.out.println("GROWTH_FILM stop " + clip.getFileName() + " frames=" + index);
            clip = null;
        }

        void frame(Minecraft client) {
            // 隔一刻存一张，半尺寸，免得一段几百兆。
            if (clip == null || count++ % 2 != 0) {
                return;
            }
            Path file = clip.resolve(String.format("%05d-%d.png", index++, net.minecraft.util.Util.getMillis()));
            pending.incrementAndGet();
            Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
                try (image; NativeImage half = new NativeImage(image.getWidth() / 2, image.getHeight() / 2,
                        false /* useCalloc */)) {
                    image.resizeSubRectTo(0, 0, image.getWidth(), image.getHeight(), half);
                    half.writeToFile(file);
                } catch (IOException failure) {
                    throw new UncheckedIOException(failure);
                } finally {
                    pending.decrementAndGet();
                }
            });
        }

        int index() {
            return clip == null ? -1 : index;
        }

        boolean idle() {
            // 帧是读回显存后才落盘的；退出前要等它们都写完。
            return pending.get() == 0;
        }
    }
}
