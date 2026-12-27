package dev.kizuna.meridian.human.ui;

import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import dev.kizuna.meridian.protocol.pb.BodyMessages.MeridianOpeningRule;
import dev.kizuna.meridian.ui.api.OpeningNeed;
import dev.kizuna.meridian.ui.client.WindowText;
import dev.kizuna.meridian.ui.api.MeridianSceneExtension;
import dev.kizuna.meridian.ui.api.InspectionSection;
import dev.kizuna.meridian.ui.api.SurfaceReadout;
import dev.kizuna.inventoryui.client.CompactProvider;
import java.util.function.Supplier;
import dev.kizuna.meridian.ui.api.MeridianAction;
import dev.kizuna.meridian.human.pb.CultivationMessages.CultivationInput.Operation;
import dev.kizuna.meridian.progression.client.ClientProgression;
import dev.kizuna.meridian.burden.fabric.BurdenReadout;
import dev.kizuna.meridian.burden.fabric.BurdenView;
import dev.kizuna.meridian.burden.fabric.client.BurdenClient;
import dev.kizuna.meridian.ui.client.CompactNumbers;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import dev.kizuna.meridian.ui.client.BodyCanvas;
import dev.kizuna.meridian.ui.client.BodyScene;

/** 人体中焦周天入口；场景和图像控件共用服务端身体快照。 */
public final class HumanCultivationPanel implements MeridianSceneExtension {
    private static final double GRAMS_PER_KG = 1000;
    private static final Identifier OPENING_DEMO = Identifier.fromNamespaceAndPath("meridian_human_ui", "opening");
    @Override
    public String title() {
        // 生物玩法名称由人体附属提供。
        return "中焦";
    }

    @Override
    public String lockedReason() {
        // 提示说明解锁方式，实际权限仍由服务端验证。
        if (dev.kizuna.meridian.progression.client.ClientProgression.canUseMiddleJiao()) {
            return "";
        }
        return "还没使用过「中焦残卷」。它在沙漠神殿和丛林神庙的箱子里；找到后右键一次，即可开始中焦周天与自动修炼，不用看完。";
    }

    @Override
    public String bodySummary(BodySnapshot body) {
        // 身体检视与修炼继续使用相同寿元摘要。
        return HumanVitalityPresentation.summary(body);
    }

    @Override
    public List<String> inspectionLayers(InspectionSection section) {
        // 图层名属于人体模型，通用检视页按返回的顺序生成开关。
        return switch (section) {
            // 体表初始只开体表，保留旧检视的叠层勾选，用于观察骨架及内部的相对位置。
            case SURFACE -> List.of("surface", "skeleton", "muscles", "organs", "meridians");
            case MUSCLES -> List.of("muscles");
            case ORGANS -> List.of("organs");
        };
    }

    @Override
    public List<String> inspectionRows(InspectionSection section, BodySnapshot body) {
        // 展开页从同一身体快照按构型列出所有部位。
        if (section == InspectionSection.SURFACE) {
            var parts = HumanInspection.parts(body);
            var rows = new ArrayList<>(parts.stream().filter(HumanInspection.Part::wounded)
                    .map(p -> p.name() + " " + HumanInspection.number(p.hp()) + "/"
                            + HumanInspection.number(p.limit())).toList());
            long healthy = parts.stream().filter(p -> !p.wounded()).count();
            rows.add("其余" + healthy + "处无伤");
            return List.copyOf(rows);
        }
        return HumanInspection.rows(section, body);
    }

    @Override
    public String overviewLine(BodySnapshot body) {
        return HumanVitalityPresentation.compact(body) + " · " + burdenReading(BurdenClient.reading());
    }

    static String burdenReading(Optional<BurdenView> reading) {
        // 负重独立同步：第一份读数到达前写「待同步」，算不出时写「未知」，都不显示成 0。
        if (reading.isEmpty()) {
            return "负重 待同步";
        }
        if (!reading.get().available()) {
            return "负重 未知";
        }
        String load = CompactNumbers.whole(reading.get().effectiveGrams() / GRAMS_PER_KG);
        return "负重 " + load + "/" + CompactNumbers.whole(BurdenReadout.limitKilograms(reading.get()));
    }

    @Override
    public CompactProvider compactBody(InspectionSection section, Supplier<BodySnapshot> snapshot) {
        // 读取活动连接的身体提供者，绘制时不发送意图。
        return HumanCompactViews.body(section, snapshot);
    }

    @Override
    public CompactProvider compactPractice(Supplier<BodySnapshot> snapshot) {
        // 后台观察中焦时不创建带输入的练习场景。
        return HumanCompactViews.practice(snapshot);
    }

    @Override
    public SurfaceReadout surfaceReadout(BodySnapshot body) {
        // 新版体表窗口的正文和体表小窗读同一份部位表。
        return HumanSurfaceReadout.of(body);
    }

    @Override
    public String meridianGuide() {
        // 开脉规则是人体的，通用经脉窗口只负责显示。
        return HumanOpeningGuide.TEXT;
    }

    @Override
    public List<OpeningNeed> openingNeeds(BodySnapshot body, MeridianOpeningRule rule) {
        // 几成才能开是人体规则；「全身真元」这几个字和通用窗口的其它文案放在同一张语言表里。
        return HumanOpeningNeeds.of(body, rule, WindowText.get("action.whole_body", "全身真元"));
    }

    @Override
    public Optional<Identifier> meridianDemo() {
        // 同一套规则的立体示范：步骤在 scene_demos/opening.json，字在语言文件的 demo.meridian_human_ui.opening.*，
        // 里面的刻度线和数字由单元测试对着规则核对。
        return Optional.of(OPENING_DEMO);
    }

    @Override
    public List<net.minecraft.network.chat.Component> surfaceSummaryLines(BodySnapshot body) {
        // 新版体表窗口：境界、年龄、寿元各一行，后面接的负重和伤势两行和宽版相同。
        var lines = new ArrayList<>(HumanVitalityPresentation.narrowLines(body));
        var wide = bodySummaryLines(body);
        lines.addAll(wide.subList(HumanVitalityPresentation.lines(body).size(), wide.size()));
        // 永久成长（练成的力量、脏腑、部位上限、硬度）只在新版体表窗口写；旧版宽检视摘要不加行，逐像素不变。
        lines.addAll(HumanGrowthLines.of(body));
        return List.copyOf(lines);
    }

    @Override
    public List<net.minecraft.network.chat.Component> bodySummaryLines(BodySnapshot body) {
        // 检视摘要：当前境界、年龄和寿元，再接一行服务端发来的负重读数；身上有伤势时再接一行伤势，出身给了体质再接一行。
        var lines = new ArrayList<>(HumanVitalityPresentation.lines(body));
        lines.add(HumanBurdenLine.of(BurdenClient.reading()));
        var player = Minecraft.getInstance().player;
        if (player != null) {
            HumanInjuryLine.of(HumanInjuryLine.carried(player.getActiveEffects())).ifPresent(lines::add);
        }
        // 出身给的体质（如天煞孤星的四肢耐力）也写一行。
        HumanPhysiqueLine.of(body).ifPresent(lines::add);
        return List.copyOf(lines);
    }

    @Override
    public List<MeridianAction> actions(BodySnapshot body) {
        // 突破入口只读取服务端资格；执行中的入口保留进度，完成后自然移除。
        var state = CultivationActions.state(body);
        if (!ClientProgression.canUseMiddleJiao() || body.getVitality().getDead()
                || !state.getBreakthroughAvailable() && !state.getBreakthrough()) {
            return List.of();
        }
        String label = "突破至真炁境";
        if (state.getBreakthrough()) {
            label = "正在突破";
        }
        var icon = Identifier.fromNamespaceAndPath("meridian_ui", "textures/gui/actions/breakthrough.png");
        var action = new MeridianAction("meridian-breakthrough", label, icon,
                "真元密度与外壁储备已满足突破条件。保持周天运转，突破会持续消耗外壁真元。",
                () -> CultivationActions.send(body, Operation.START_BREAKTHROUGH));
        return List.of(action);
    }

    @Override
    public Optional<MeridianAction> meridianAction(BodySnapshot body, String meridianId) {
        // 点一条没开的脉，就能看开了以后自己有什么不同。
        return MeridianAidDemos.action(body, meridianId);
    }

    @Override
    public Session create(BodyScene scene, BodyCanvas canvas) {
        // 每个窗口持有独立输入状态，关窗时释放服务端运转会话。
        return new CultivationControls(scene, canvas);
    }
}
