package dev.kizuna.meridian.human.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kizuna.inventoryui.scene.SceneDocument;
import dev.kizuna.inventoryui.scene.SceneFrame;
import dev.kizuna.meridian.human.server.HumanMeridianAid;
import dev.kizuna.meridian.human.ui.MeridianAidDemos.Kind;
import dev.kizuna.meridian.human.ui.MeridianAidDemos.Pair;
import dev.kizuna.meridian.qinggong.flow.FlowFeats;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.Test;

/** 「开通以后」的示范：两个小人的远近高低就是给进来的那具身体的数，亮的比灰的强；字两种语言都有。 */
public class MeridianAidDemosTest {
    private static final Pair PLAIN = new Pair(feats(5.94, 2.85, 7), feats(6.93, 3.0, 8));
    private static final Pair STRONG = new Pair(feats(9, 3.65, 9), feats(10.5, 3.88, 10.5));

    private static FlowFeats feats(double slide, double ledge, double drop) {
        return new FlowFeats(IntStream.rangeClosed(1, 20).mapToObj(tick -> slide * tick / 20).toList(), 2.9, ledge, 0.3,
                drop);
    }

    @Test
    public void onlyTheFourMeridiansHaveADemo() {
        assertEquals(Optional.of(Kind.LUNG), MeridianAidDemos.kind("left_lung_meridian"));
        assertEquals(Optional.of(Kind.LARGE_INTESTINE), MeridianAidDemos.kind("right_large_intestine_meridian"));
        assertEquals(Optional.of(Kind.STOMACH), MeridianAidDemos.kind("right_stomach_meridian"));
        assertEquals(Optional.of(Kind.SPLEEN), MeridianAidDemos.kind("left_spleen_meridian"));
        assertEquals(Optional.empty(), MeridianAidDemos.kind("left_heart_meridian"));
        assertEquals("小肠经不是大肠经", Optional.empty(), MeridianAidDemos.kind("left_small_intestine_meridian"));
    }

    @Test
    public void slideDistanceIsThePlayersOwn() {
        for (Pair pair : List.of(PLAIN, STRONG)) {
            double gain = pair.opened().slide().getLast() - pair.now().slide().getLast();
            assertEquals(gain, end(Kind.STOMACH, pair, "opened").x() - end(Kind.STOMACH, pair, "now").x(), 1e-6);
        }
    }

    @Test
    public void wallStandsBetweenNowAndLater() {
        // 基准身体：三格墙，现在抓不住，开了抓得住，灰的落回地上。
        assertEquals(3, MeridianAidDemos.wallHeight(2.85, 3.0), 0);
        assertEquals(1, end(Kind.LARGE_INTESTINE, PLAIN, "now").y(), 1e-6);
        assertEquals(4, end(Kind.LARGE_INTESTINE, PLAIN, "opened").y(), 1e-6);
        // 半格一档夹不进去时两个人都上得去，不演成现在上不去。
        assertEquals(3.5, MeridianAidDemos.wallHeight(3.65, 3.88), 0);
        assertEquals(4.5, end(Kind.LARGE_INTESTINE, STRONG, "now").y(), 1e-6);
    }

    @Test
    public void bothLandOnTheFloor() {
        for (Kind kind : List.of(Kind.STOMACH, Kind.SPLEEN)) {
            for (String actor : List.of("now", "opened")) {
                assertEquals(1, end(kind, STRONG, actor).y(), 1e-6);
            }
        }
        // 开了以后从更高处跳。
        var actors = MeridianAidDemos.script(Kind.SPLEEN, PLAIN, 1).document().actors();
        assertEquals(1, actors.get(1).at().y() - actors.get(0).at().y(), 1e-6);
    }

    @Test
    public void headsStayInsideTheFrame() {
        // 镜头按方块取框：最高的方块格要盖过两个人站得最高时的头顶，不然翻上墙头就只剩一双脚。
        for (Kind kind : Kind.values()) {
            for (Pair pair : List.of(PLAIN, STRONG)) {
                SceneDocument document = MeridianAidDemos.script(kind, pair, 1.25).document();
                int top = document.blocks().stream().mapToInt(block -> block.at().y()).max().orElseThrow() + 1;
                int ticks = document.steps().getFirst().ticks();
                for (int tick = 0; tick <= ticks; tick++) {
                    for (var performer : SceneFrame.at(document, 0, tick / (double) ticks, tick).actors().values()) {
                        assertTrue(kind + " 第 " + tick + " 刻头出框", performer.at().y() + 1.8 <= top);
                    }
                }
            }
        }
    }

    @Test
    public void breathFollowsTheSameRule() {
        assertEquals(HumanMeridianAid.BREATH_PER_LUNG, MeridianAidDemos.BREATH_PER_LUNG, 0);
        double now = end(Kind.LUNG, PLAIN, "now").x() - 1.5;
        assertEquals(1.25, (end(Kind.LUNG, PLAIN, "opened").x() - 1.5) / now, 0.01);
    }

    @Test
    public void diversStayUnderUntilTheirBreathRunsOut() {
        SceneDocument document = MeridianAidDemos.script(Kind.LUNG, PLAIN, 1.25).document();
        int ticks = document.steps().getFirst().ticks();
        for (String actor : List.of("now", "opened")) {
            int under = 0;
            for (int tick = 0; tick <= ticks; tick++) {
                var performer = SceneFrame.at(document, 0, tick / (double) ticks, tick).actors().get(actor);
                if (performer.at().y() == MeridianAidDemos.DEEP) {
                    under++;
                }
            }
            // 竖起来都够不着水面，才算真潜在水下；憋不住了口鼻露出水面。
            assertTrue(actor + " 潜着就露头", MeridianAidDemos.DEEP + 1.8 < MeridianAidDemos.SURFACE);
            assertTrue(actor + " 一开始就没潜下去", under > 100);
            assertTrue(actor + " 没浮上来换气",
                    end(Kind.LUNG, PLAIN, actor).y() + 1.5 > MeridianAidDemos.SURFACE);
        }
    }

    @Test
    public void actionsStayInsideTheStepAndWordsExist() throws IOException {
        for (Kind kind : Kind.values()) {
            SceneDocument document = MeridianAidDemos.script(kind, PLAIN, 1.25).document();
            assertEquals("底下只有一句话", 1, document.steps().size());
            for (SceneDocument.Action action : document.steps().getFirst().actions()) {
                assertTrue(kind + " " + action, action.span().from() >= 0 && action.span().to() <= 1);
            }
            for (String language : List.of("zh_cn", "en_us")) {
                JsonObject words = read(language);
                String key = MeridianAidDemos.PREFIX + kind.name().toLowerCase(java.util.Locale.ROOT);
                for (String word : List.of(key, key + ".title", key + ".detail", MeridianAidDemos.PREFIX + "action",
                        MeridianAidDemos.PREFIX + "action.hint")) {
                    assertTrue(language + " 缺 " + word, words.has(word));
                    assertFalse("文字里不出数值", words.get(word).getAsString().matches(".*[0-9%].*"));
                }
            }
        }
    }

    private static SceneDocument.Point end(Kind kind, Pair pair, String actor) {
        // 演完那一刻人在哪。
        SceneDocument document = MeridianAidDemos.script(kind, pair, 1.25).document();
        return SceneFrame.at(document, 0, 1, document.steps().getFirst().ticks()).actors().get(actor).at();
    }

    private static JsonObject read(String language) throws IOException {
        try (var stream = MeridianAidDemosTest.class.getResourceAsStream(
                "/assets/meridian_human_ui/lang/" + language + ".json")) {
            assertNotNull(stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
