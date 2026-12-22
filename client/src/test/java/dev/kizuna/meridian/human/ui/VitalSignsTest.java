package dev.kizuna.meridian.human.ui;

import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodyStructure;
import dev.kizuna.meridian.protocol.pb.BodyMessages.OrganDefinition;
import dev.kizuna.meridian.protocol.pb.BodyMessages.OrganState;
import dev.kizuna.meridian.protocol.pb.BodyMessages.PartDefinition;
import dev.kizuna.meridian.protocol.pb.BodyMessages.PartState;
import dev.kizuna.meridian.ui.client.BodyUiModule;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

/** 四处要害的读数：头、颈、胸按部位，心按所有心脏合计；读不全就不画。 */
public class VitalSignsTest {
    private static final double EXACT = 1e-9;

    @Test
    public void readsEachVitalSpotAsAShareOfItsOwnMaximum() {
        // 各处上限不同，都折成「还剩几成」；别的部位和别的器官不掺进来。
        var signs = VitalSigns.read(body(30, 5, 45, 20).build()).orElseThrow();
        assertEquals(0.75, signs.head(), EXACT);
        assertEquals(0.25, signs.neck(), EXACT);
        assertEquals(0.5, signs.chest(), EXACT);
        assertEquals(1.0, signs.heart(), EXACT);
        assertEquals(0.25, signs.of(VitalSigns.Spot.NECK), EXACT);
    }

    @Test
    public void severalHeartsCountAsOneSpot() {
        // 伤害结算是「所有心脏都归零才死」，所以第二颗心还在时这一处不算空。
        var body = body(40, 20, 90, 0);
        body.getStructureBuilder().addOrgans(OrganDefinition.newBuilder().setId("second_heart")
                .setKind("human:heart").setMaxHp(20));
        body.addOrganStates(OrganState.newBuilder().setId("second_heart").setHp(10));
        assertEquals(0.25, VitalSigns.read(body.build()).orElseThrow().heart(), EXACT);
    }

    @Test
    public void anIncompleteSnapshotShowsNothing() {
        // 身体快照没到，或者状态里缺了哪一处：不画，不拿满血充数。
        assertFalse(VitalSigns.read(BodySnapshot.getDefaultInstance()).isPresent());
        var body = body(40, 20, 90, 20);
        body.removePartStates(1);
        assertFalse(VitalSigns.read(body.build()).isPresent());
    }

    @Test
    public void justJoinedBeforeTheFirstSnapshotShowsNothing() {
        // 刚进世界，身体入口还没收到任何快照：渲染帧照样来问，读数为空而不是报错。
        assertFalse(VitalSigns.read(new BodyUiModule().snapshot()).isPresent());
    }

    @Test
    public void disconnectedShowsNothing() {
        // 断线（含服务端关服）时身体入口清掉快照，而人还在画面里：这一帧同样要读出空。
        var bodies = new BodyUiModule();
        bodies.disconnected(null);
        assertFalse(VitalSigns.read(bodies.snapshot()).isPresent());
    }

    private static BodySnapshot.Builder body(double head, double neck, double chest, double heart) {
        // 上限照人体构型的量级给：头四十、颈二十、胸九十、心二十，另带一处无关的腹和肝。
        var structure = BodyStructure.newBuilder()
                .addParts(PartDefinition.newBuilder().setId("head").setMaxHp(40))
                .addParts(PartDefinition.newBuilder().setId("neck").setMaxHp(20))
                .addParts(PartDefinition.newBuilder().setId("chest").setMaxHp(90))
                .addParts(PartDefinition.newBuilder().setId("abdomen").setMaxHp(80))
                .addOrgans(OrganDefinition.newBuilder().setId("heart").setKind("human:heart").setMaxHp(20))
                .addOrgans(OrganDefinition.newBuilder().setId("liver").setKind("human:liver").setMaxHp(20));
        return BodySnapshot.newBuilder().setStructure(structure)
                .addPartStates(PartState.newBuilder().setId("head").setHp(head))
                .addPartStates(PartState.newBuilder().setId("neck").setHp(neck))
                .addPartStates(PartState.newBuilder().setId("chest").setHp(chest))
                .addPartStates(PartState.newBuilder().setId("abdomen").setHp(1))
                .addOrganStates(OrganState.newBuilder().setId("heart").setHp(heart))
                .addOrganStates(OrganState.newBuilder().setId("liver").setHp(3));
    }
}
