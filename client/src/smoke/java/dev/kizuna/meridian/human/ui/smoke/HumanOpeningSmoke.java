package dev.kizuna.meridian.human.ui.smoke;

import com.mojang.blaze3d.platform.NativeImage;
import dev.kizuna.inventoryui.client.ClientModule;
import dev.kizuna.inventoryui.client.InventoryUiClient;
import dev.kizuna.meridian.human.server.HumanBirth;
import dev.kizuna.meridian.human.server.HumanContent;
import dev.kizuna.meridian.human.ui.HumanMeridianRoutes;
import dev.kizuna.meridian.protocol.pb.BodyMessages.*;
import dev.kizuna.meridian.ui.api.MeridianRouteProvider;
import dev.kizuna.meridian.ui.client.BodyCanvas;
import dev.kizuna.meridian.ui.client.BodyUiModule;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import java.nio.file.Files;
import java.util.List;
import java.util.function.BiConsumer;

/** 真实客户端回归：正式扩展发现、人体资源、内观窗口和 GPU 光迹。 */
public final class HumanOpeningSmoke implements ClientModInitializer {
    /** 第一遍光迹的在途时间：六秒，帧率正常时逐帧看得到交汇。 */
    private static final int CROSSING_MILLIS = 6000;
    /** 第一遍判定交汇的那一刻；前一刻先等回读完成，没看到交汇也在前一刻放慢重放。 */
    private static final int CROSSING_JUDGE_TICK = 180;
    /** 没看到交汇时最多放慢重放几遍，每遍在途时间翻倍（12、24、48 秒）；到这里还没有就是光迹真没画到人中。 */
    private static final int CROSSING_REPLAY_LIMIT = 3;
    /** 交汇至少要比肩部经脉高出画布高度的这个比例。 */
    private static final double CROSSING_RISE_FRACTION = .06;
    /** 采到的帧里至少要有这么多亮光尾像素，才算光尾真画出来了。 */
    private static final int BRIGHT_PIXELS_FLOOR = 4;
    /** 检查光迹已撤下的那一刻；前一刻先等撤下后的画面画出来。 */
    private static final int REMOVAL_CHECK_TICK = 185;
    /** 等光迹撤下的上限（十秒）：撤下只要画出一帧就看得到，到这里还亮着就是真有残留。 */
    private static final int REMOVAL_DEADLINE_TICKS = 200;
    private static final long NANOS_PER_MILLI = 1_000_000;
    /** 还没回读过撤下后的画面。 */
    private static final int TRAIL_UNREAD = -1;
    private BodyUiModule module;
    private BodySnapshot initial;
    private int age;
    private int ticks;
    private int upperMeridianPixel;
    private int upperTrailPixel = Integer.MAX_VALUE;
    private int brightestFrame;
    private int revision;
    private int crossingReplays;
    private long replayEndNanos;
    private int trailPixels = TRAIL_UNREAD;
    private int removalWaited;
    private int removalLitReads;
    private final ProgressionJourney journey = new ProgressionJourney();
    private final OpeningDemoJourney openingDemo = new OpeningDemoJourney("opening-demo");
    private boolean journeyComplete;

    @Override
    public void onInitializeClient() {
        // 验收只在 smoke 源集中运行，失败退出游戏并保留 Gradle 堆栈。
        if (Boolean.getBoolean("meridian.revivalSmoke")) {
            new RevivalJourney().register();
            return;
        }
        if (Boolean.getBoolean("meridian.openingEffectsSmoke")) {
            new OpeningEffectsJourney().register();
            return;
        }
        if (Boolean.getBoolean("meridian.dataPageSmoke")) {
            new DataPageJourney().register();
            return;
        }
        if (Boolean.getBoolean("meridian.burdenSmoke")) {
            new BurdenJourney().register();
            return;
        }
        if (Boolean.getBoolean("meridian.vitalsSmoke")) {
            new VitalsJourney().register();
            return;
        }
        if (Boolean.getBoolean("meridian.advancementSmoke")) {
            new AdvancementJourney().register();
            return;
        }
        if (Boolean.getBoolean("meridian.growthSmoke")) {
            new GrowthJourney().register();
            return;
        }
        if (Boolean.getBoolean("meridian.openingEntrySmoke")) {
            new OpeningEntryJourney().register();
            return;
        }
        if (Boolean.getBoolean("meridian.openingDemoSmoke")) {
            new OpeningDemoSoloJourney().register();
            return;
        }
        // 验收按新玩家配置开始：删除上次运行留下的吐纳指引已读偏好，首次开始必须先显示指引。
        try {
            Files.deleteIfExists(FabricLoader.getInstance().getConfigDir().resolve("meridian-breathing-tutorial.txt"));
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("无法重置吐纳指引偏好", failure);
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                tick(client);
            } catch (Exception failure) {
                throw new IllegalStateException("人体内观 smoke 失败", failure);
            }
        });
    }

    private void tick(Minecraft client) throws Exception {
        // 等资源和工作台注册完成后装配只读样例，不依赖外部服务器或玩家存档。
        if (++age > 48_000) {
            throw new IllegalStateException("人体内观 smoke 超时");
        }
        if (client.gui.screen() instanceof AccessibilityOnboardingScreen) {
            client.gui.setScreen(new TitleScreen());
        }
        if (module == null && client.gui.overlay() == null) {
            List<MeridianRouteProvider> providers = FabricLoader.getInstance()
                    .getEntrypoints(MeridianRouteProvider.ENTRYPOINT, MeridianRouteProvider.class);
            if (providers.stream().filter(HumanMeridianRoutes.class::isInstance).count() != 1) {
                throw new IllegalStateException("正式 Human-UI 光迹扩展未加载或重复加载");
            }
            module = FabricLoader.getInstance().getEntrypoints("kizuna_inventory_ui", ClientModule.class).stream()
                    .filter(BodyUiModule.class::isInstance).map(BodyUiModule.class::cast).findFirst().orElseThrow();
            // 这套冒烟验的是旧版界面：缺省是新版，一开始就切过去，后面每一段流程都在旧版里跑。
            InventoryUiClient.runtime().uiVersion(dev.kizuna.inventoryui.workspace.UiVersion.CLASSIC);
        }
        if (module == null) {
            return;
        }
        if (!journeyComplete) {
            journeyComplete = journey.tick(client, module);
            return;
        }
        if (initial == null) {
            var time = TimeCursor.newBuilder().setDomain("smoke:human_ui").setEpoch("preview")
                    .setElapsedMillis(0).build();
            initial = BodySnapshot.parseFrom(HumanBirth.candidate(HumanContent.bundle().getTemplates(0), "preview", time));
            client.options.guiScale().set(2);
            client.resizeGui();
            module.present(initial, Identifier.fromNamespaceAndPath("meridian_human", "meridian/adult.pb"));
            InventoryUiClient.runtime().openWorkspace();
            InventoryUiClient.runtime().open("meridian_ui:meridians", null);
        }
        if ((ticks == CROSSING_JUDGE_TICK - 1 || ticks == REMOVAL_CHECK_TICK) && !UiChecks.framesRead()) {
            // 下一步要比较此前提交的像素回读；回读未完成时不推进时间轴。
            return;
        }
        if (replayingCrossing(client) || awaitingTrailRemoval(client)) {
            return;
        }
        ticks++;
        if (ticks == 20) {
            pixels(client, false, (sample, image) -> upperMeridianPixel = sample[0]);
            capture(client, "middle-jiao-before.png");

            startCrossing(CROSSING_MILLIS);
        }
        if (ticks > 20 && ticks < 175 && ticks % 3 == 0) {
            sampleCrossing(client);
        }
        if (ticks == CROSSING_JUDGE_TICK) {
            // 交汇必须明显高于肩部经脉，截图保留最接近人中的一帧，而非刚离开原网格的瞬间。
            if (!crossingSeen(client)) {
                throw new IllegalStateException("GPU 未显示人中交叉光迹：" + upperMeridianPixel + "/" + upperTrailPixel);
            }
            // 留下重放了几遍和当时的帧率，以后再红可以分清是画得慢还是光迹没画到人中。
            System.out.println("CROSSING_SEEN replays=" + crossingReplays + " rise="
                    + (upperMeridianPixel - upperTrailPixel) + " fps=" + client.getFps());
            // 快照移除在途后应立即撤下光迹，改用同一身体继续保持镜头与窗口。
            module.update(initial.toBuilder().setRevision(++revision).build());
        }
        if (ticks == REMOVAL_CHECK_TICK) {
            pixels(client, true, (bright, image) -> {
                if (bright[1] != 0) {
                    throw new IllegalStateException("在途移除后残留光迹");
                }
                UiChecks.save(client, image, "middle-jiao-stopped.png");
            });
        }
        if (ticks > REMOVAL_CHECK_TICK) {
            // 最后在同一个经脉窗口里把开脉示范放一遍；它放完收起了才写成功标记。
            if (!openingDemo.tick(client, module.meridianPanel().canvas())) {
                return;
            }
            Files.writeString(client.gameDirectory.toPath().resolve("human-ui-smoke-ok.txt"),
                    "Human-UI entrypoint; Human model; opening canvas; moving philtrum light; transit removal;"
                            + " opening demo");
            System.out.println("HUMAN_UI_SMOKE_OK");
            client.stop();
        }
    }

    private void startCrossing(int travelMillis) {
        // 在真实拓扑上构造展示夹具，固定在途时间便于逐帧检查交汇；不向服务器提交。
        var moving = initial.toBuilder().setRevision(++revision);
        for (String id : List.of("left_large_intestine_meridian.to.right_stomach_meridian",
                "right_large_intestine_meridian.to.left_stomach_meridian",
                "left_spleen_meridian.to.left_lung_meridian", "right_spleen_meridian.to.right_lung_meridian")) {
            initial.getStructure().getConnectionsList().stream().filter(edge -> edge.getId().equals(id))
                    .findFirst().orElseThrow();
            moving.addTransits(QiTransit.newBuilder().setId(id).setConnectionId(id)
                    .setStatus(TransitStatus.MOVING).setArrivalMillis(travelMillis)
                    .setCargo(QiInventory.newBuilder().addEntries(Qi.newBuilder()
                            .setDensity(.01).setAttribute("meridian:none").setAmount(.1))));
        }
        module.update(moving.build());
    }

    private void sampleCrossing(Minecraft client) {
        // 人中高于游炁八脉的原模型；只有扩展正确进入绘制才能在该处看到明亮光尾。
        pixels(client, true, (bright, image) -> {
            if (bright[1] > brightestFrame) {
                brightestFrame = bright[1];
            }
            if (bright[0] < upperTrailPixel) {
                upperTrailPixel = bright[0];
                UiChecks.save(client, image, "middle-jiao-crossing.png");
            }
        });
    }

    private boolean crossingSeen(Minecraft client) {
        // 采到过明显高于肩部经脉的亮光尾才算数；第一遍和放慢重放用的是同一条判定。
        double minimumRise = module.meridianPanel().canvas().height() * client.getWindow().getGuiScale()
                * CROSSING_RISE_FRACTION;
        return upperTrailPixel < upperMeridianPixel - minimumRise && brightestFrame >= BRIGHT_PIXELS_FLOOR;
    }

    private boolean replayingCrossing(Minecraft client) {
        // 光迹按真实时间走，亮头翻过人中只有零点几秒；软件渲染一秒画不出几帧时，这一段可能一帧都没画到，采样就漏掉了。
        // 六秒那遍没看到，就把在途时间翻倍重放，读完一帧接着读下一帧；看到了就接着走，放慢到上限还没有才交给判定照旧报错。
        if (ticks != CROSSING_JUDGE_TICK - 1 || crossingSeen(client)) {
            return false;
        }
        long now = System.nanoTime();
        if (now < replayEndNanos) {
            sampleCrossing(client);
            return true;
        }
        if (crossingReplays == CROSSING_REPLAY_LIMIT) {
            return false;
        }
        crossingReplays++;
        int travelMillis = CROSSING_MILLIS << crossingReplays;
        // 同名在途重发不会让光迹从头走，所以先发一份不带在途的快照撤掉上一遍，再发放慢的这一遍。
        module.update(initial.toBuilder().setRevision(++revision).build());
        startCrossing(travelMillis);
        replayEndNanos = now + travelMillis * NANOS_PER_MILLI;
        System.out.println("CROSSING_REPLAY " + crossingReplays + " travelMillis=" + travelMillis
                + " fps=" + client.getFps());
        return true;
    }

    private boolean awaitingTrailRemoval(Minecraft client) {
        // 撤下光迹要等画出下一帧才看得到，回读拿到的是已画好的上一帧；软件渲染五刻内可能一帧都没画，旧画面会被当成残留。
        // 所以在检查前一刻停下，读完一帧接着读下一帧，读到光迹没了再放行；等到上限还亮着，就交给后面的检查照旧报错。
        if (ticks != REMOVAL_CHECK_TICK - 1) {
            return false;
        }
        if (!UiChecks.framesRead()) {
            removalWaited++;
            return true;
        }
        if (trailPixels != 0 && removalWaited < REMOVAL_DEADLINE_TICKS) {
            removalWaited++;
            pixels(client, true, (bright, image) -> {
                trailPixels = bright[1];
                if (bright[1] != 0) {
                    removalLitReads++;
                }
            });
            return true;
        }
        // 留下等了多久、读到几回旧画面（光迹还亮着）和当时的帧率，以后再红可以分清是画得慢还是光迹真没撤下。
        System.out.println("TRAIL_REMOVAL_WAIT ticks=" + removalWaited + " litReads=" + removalLitReads
                + " fps=" + client.getFps());
        return false;
    }

    private void pixels(Minecraft client, boolean brightOnly, BiConsumer<int[], NativeImage> result) {
        // 只检查三维画布内部，排除顶栏文字；低亮度模型和亮光尾使用不同阈值。
        // 画布范围在提交回读时取定，与回读到的那一帧一致；最高光点与计数在回读完成后连同该帧交给调用方。
        BodyCanvas canvas = module.meridianPanel().canvas();
        double scale = client.getWindow().getGuiScale();
        int top = (int) (canvas.y() * scale) + 4;
        double bottom = (canvas.y() + canvas.height() - 110) * scale - 4;
        int left = (int) (canvas.x() * scale) + 4;
        double right = (canvas.x() + canvas.width()) * scale - 4;
        // 画布右上角「示范」两个字也是暖色亮字，不是模型也不是光尾，把它占的那一块让开。
        ScreenRectangle toggle = canvas.demoToggleArea();
        int toggleLeft = (int) (toggle.left() * scale);
        int toggleTop = (int) (toggle.top() * scale);
        int toggleRight = (int) Math.ceil(toggle.right() * scale);
        int toggleBottom = (int) Math.ceil(toggle.bottom() * scale);
        UiChecks.readFrame(client, image -> {
            int upper = Integer.MAX_VALUE;
            int count = 0;
            for (int y = top; y < bottom; y++) {
                for (int x = left; x < right; x++) {
                    if (x >= toggleLeft && x < toggleRight && y >= toggleTop && y < toggleBottom) {
                        continue;
                    }
                    int color = image.getPixel(x, y);
                    int red = ARGB.red(color);
                    int green = ARGB.green(color);
                    int blue = ARGB.blue(color);
                    int threshold = brightOnly ? 170 : 30;
                    if (red > threshold && red > green && green > blue + 8) {
                        upper = Math.min(upper, y);
                        count++;
                    }
                }
            }
            if (!brightOnly && count < 30) {
                throw new IllegalStateException("人体经脉模型未绘制");
            }
            result.accept(new int[]{upper, count}, image);
        });
    }

    private void capture(Minecraft client, String name) {
        // 截图保存在忽略的独立运行目录，供复核实际画面。
        Screenshot.grab(client.gameDirectory, name, client.gameRenderer.mainRenderTarget(), 1, message -> {});
    }
}
