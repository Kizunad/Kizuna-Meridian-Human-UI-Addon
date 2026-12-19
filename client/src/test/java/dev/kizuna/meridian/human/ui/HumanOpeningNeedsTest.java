package dev.kizuna.meridian.human.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import dev.kizuna.meridian.human.server.HumanBirth;
import dev.kizuna.meridian.human.server.HumanContent;
import dev.kizuna.meridian.human.server.HumanOpening;
import dev.kizuna.meridian.human.server.HumanOpeningViews;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import dev.kizuna.meridian.protocol.pb.BodyMessages.Qi;
import dev.kizuna.meridian.protocol.pb.BodyMessages.QiInventory;
import dev.kizuna.meridian.protocol.pb.BodyMessages.TimeCursor;
import dev.kizuna.meridian.ui.api.OpeningNeed;
import java.util.List;
import org.junit.Test;

/** 「还差多少」要和服务端的开脉裁定对得上：服务端说能开时一项都不差，说储量不足时至少写一项。 */
public class HumanOpeningNeedsTest {
    private static final String WHOLE = "全身真元";
    private static final String TARGET = "left_lung_meridian";
    private static final double FREE_DENSITY = 0.01;

    private static BodySnapshot body(double whole, double target) throws Exception {
        // 用正式出生模板，各条经脉按给定占比装游离真元。
        var time = TimeCursor.newBuilder().setDomain("test:needs").setEpoch("one").setElapsedMillis(0).build();
        var body = BodySnapshot.parseFrom(HumanBirth.candidate(
                HumanContent.bundle().getTemplates(0), "needs", time)).toBuilder();
        for (var state : body.getMeridianStatesBuilderList()) {
            double volume = body.getStructure().getMeridiansList().stream()
                    .filter(item -> item.getId().equals(state.getId())).findFirst().orElseThrow().getLumenVolume();
            double share = state.getId().equals(TARGET) ? target : whole;
            state.setLumenQi(QiInventory.newBuilder().addEntries(Qi.newBuilder().setAttribute("meridian:none")
                    .setDensity(FREE_DENSITY).setAmount(volume * share * FREE_DENSITY)));
        }
        return body.build();
    }

    private static List<OpeningNeed> needs(BodySnapshot body) {
        var rule = HumanOpening.definitions(body.getStructure()).stream()
                .filter(item -> item.getTargetMeridianId().equals(TARGET)).findFirst().orElseThrow();
        return HumanOpeningNeeds.of(body, rule, WHOLE);
    }

    private static boolean enabled(BodySnapshot body) {
        return HumanOpeningViews.update(body, HumanOpening.definitions(body.getStructure())).getOperationsList()
                .stream().filter(view -> view.getMeridianId().equals(TARGET)).findFirst().orElseThrow().getEnabled();
    }

    @Test
    public void lowStorageNamesBothShortfalls() throws Exception {
        var body = body(0.02, 0.10);
        assertFalse(enabled(body));
        var needs = needs(body);
        assertEquals(2, needs.size());
        assertEquals(HumanOpeningNeeds.BODY_METER, needs.get(0).meterId());
        assertEquals(WHOLE, needs.get(0).subject());
        assertEquals(80, needs.get(0).required());
        assertEquals(HumanOpeningNeeds.TARGET_METER, needs.get(1).meterId());
        assertEquals(10, needs.get(1).percent());
        assertEquals(70, needs.get(1).missing());
    }

    @Test
    public void meterIdsExistOnTheServerCard() throws Exception {
        var body = body(0.02, 0.10);
        var card = HumanOpeningViews.update(body, HumanOpening.definitions(body.getStructure())).getOperations(0);
        for (String id : List.of(HumanOpeningNeeds.BODY_METER, HumanOpeningNeeds.TARGET_METER)) {
            assertTrue(id, card.getMetersList().stream().anyMatch(meter -> meter.getId().equals(id)));
        }
    }

    @Test
    public void justShortStillSaysOnePercentAndReachedSaysNothing() throws Exception {
        var almost = body(0.9, 0.7999);
        assertFalse(enabled(almost));
        assertEquals(List.of(1), needs(almost).stream().map(OpeningNeed::missing).toList());
        var enough = body(0.81, 0.80);
        assertTrue(enabled(enough));
        assertEquals(List.of(), needs(enough));
    }
}
