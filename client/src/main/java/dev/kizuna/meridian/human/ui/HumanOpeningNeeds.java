package dev.kizuna.meridian.human.ui;

import com.google.protobuf.InvalidProtocolBufferException;
import dev.kizuna.meridian.human.protocol.pb.HumanOpeningMessages.HumanOpeningConditions;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import dev.kizuna.meridian.protocol.pb.BodyMessages.MeridianDefinition;
import dev.kizuna.meridian.protocol.pb.BodyMessages.MeridianOpeningRule;
import dev.kizuna.meridian.ui.api.OpeningNeed;
import dev.kizuna.meridian.ui.client.QiDisplay;
import java.util.ArrayList;
import java.util.List;

/** 开一条人体经脉还差多少真元；门槛读服务端发来的规则，和服务端裁定用同一种体积占比。 */
final class HumanOpeningNeeds {
    /** 服务端开脉卡片里「全身」「目标经脉」两项条件的 ID（HumanOpeningViews）。 */
    static final String BODY_METER = "preparation";
    static final String TARGET_METER = "target";
    private static final int FULL = 100;
    /** 和服务端一样给浮点留一点余量，正好到线不写成还差 1%。 */
    private static final double TOLERANCE = 1e-9;

    private HumanOpeningNeeds() {
        // 只有静态入口。
    }

    static List<OpeningNeed> of(BodySnapshot body, MeridianOpeningRule rule, String wholeBody) {
        // 先写全身，再写目标经脉；够了的不写。
        var conditions = conditions(rule);
        String targetId = rule.getTargetMeridianId();
        MeridianDefinition target = body.getStructure().getMeridiansList().stream()
                .filter(item -> item.getId().equals(targetId)).findFirst().orElseThrow();
        var state = body.getMeridianStatesList().stream()
                .filter(item -> item.getId().equals(targetId)).findFirst().orElseThrow();
        double capacity = body.getStructure().getMeridiansList().stream()
                .mapToDouble(MeridianDefinition::getLumenVolume).sum();
        double whole = QiDisplay.ratio(QiDisplay.lumenVolume(body), capacity);
        double local = QiDisplay.storageFraction(state.getLumenQi(), target.getLumenVolume());

        var needs = new ArrayList<OpeningNeed>();
        if (whole + TOLERANCE < conditions.getBodyStartFraction()) {
            needs.add(need(BODY_METER, wholeBody, whole, conditions.getBodyStartFraction()));
        }
        if (local + TOLERANCE < conditions.getTargetStartFraction()) {
            needs.add(need(TARGET_METER, target.getDisplayName(), local, conditions.getTargetStartFraction()));
        }
        return List.copyOf(needs);
    }

    private static OpeningNeed need(String meter, String subject, double current, double required) {
        // 门槛向上取整、现有向下取整：差一点也至少写还差 1%。
        int line = (int) Math.ceil(required * FULL - TOLERANCE);
        int percent = Math.min(line - 1, (int) Math.floor(current * FULL + TOLERANCE));
        return new OpeningNeed(meter, subject, percent, line);
    }

    private static HumanOpeningConditions conditions(MeridianOpeningRule rule) {
        // 规则内容由本包的服务端生成；读不出来说明两端装的不是同一版。
        try {
            return rule.getPolicyConfig().unpack(HumanOpeningConditions.class);
        } catch (InvalidProtocolBufferException invalid) {
            throw new IllegalArgumentException(HumanUiErrors.INVALID_OPENING_EFFECTS, invalid);
        }
    }
}
