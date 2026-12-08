package dev.kizuna.meridian.human.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kizuna.meridian.human.protocol.pb.HumanOpeningMessages.HumanOpeningConditions;
import dev.kizuna.meridian.human.server.HumanOpening;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodyStructure;
import dev.kizuna.meridian.protocol.pb.BodyMessages.MeridianDefinition;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** 开脉示范里画的刻度线和写的数字要和人体开脉规则一致，每一处字两种语言都有：规则改了，这里先红。 */
public class HumanOpeningDemoTest {
    private static final String SCENE = "/assets/meridian_human_ui/scene_demos/opening.json";
    private static final String PREFIX = "demo.meridian_human_ui.opening.";
    private static final List<String> LANGUAGES = List.of("zh_cn", "en_us");
    private static final double MILLIS_PER_SECOND = 1000;
    /** 横条上的刻度线：起手那条线在凝聚真元以前，维持那条线在凝聚真元以后。 */
    private static final String BODY_LINE = "gauge.1_body.line";
    private static final String TARGET_LINE = "gauge.2_target.line";

    @Test
    public void gaugeLinesFollowTheOpeningRule() throws Exception {
        HumanOpeningConditions conditions = conditions();
        List<Double> body = lines(BODY_LINE);
        List<Double> target = lines(TARGET_LINE);

        // 每条横条先后两条线：先是起手要补到的，再是计时期间不能跌破的。
        assertEquals(List.of(conditions.getBodyStartFraction(), conditions.getBodyHoldFraction()), body);
        assertEquals(List.of(conditions.getTargetStartFraction(), conditions.getTargetHoldFraction()), target);
    }

    @Test
    public void wordsCarryTheRuleNumbers() throws Exception {
        var rule = HumanOpening.definitions(structure()).get(0);
        HumanOpeningConditions conditions = conditions();
        JsonObject words = read(lang("zh_cn"));

        // 数字都写在各步的「详细」里，一行说明只写动作。
        assertEquals(0.8, conditions.getBodyStartFraction(), 0);
        assertTrue(detail(words, "breathe").contains("补到八成满"));
        assertEquals(0.6, conditions.getBodyHoldFraction(), 0);
        assertTrue(detail(words, "drop").contains("跌破六成"));
        assertTrue(detail(words, "hold")
                .contains("开第一条经脉要 " + seconds(conditions.getBaseDurationMillis()) + " 秒"));
        assertTrue(detail(words, "hold")
                .contains("每多开一条多 " + seconds(conditions.getAdditionalMillisPerOpened()) + " 秒"));
        assertTrue(detail(words, "drop")
                .contains(seconds(conditions.getIntakes(0).getWindowMillis()) + " 秒没纳入新的灵气"));
        assertTrue(rule.getContinuousHold());
        assertTrue(detail(words, "notes").contains("得从头再来"));
        assertTrue(detail(words, "notes").contains("每秒会耗掉 " + rule.getHoldQiPerSecond() + " 元真元"));
    }

    @Test
    public void everyTextExistsInBothLanguages() throws Exception {
        // 标题、每步的字、按键下面的字，还有每条横条的名字。
        JsonObject scene = read(SCENE);
        List<String> keys = new ArrayList<>();
        keys.add(scene.get("title").getAsString());
        for (JsonElement step : scene.getAsJsonArray("steps")) {
            keys.add(step.getAsJsonObject().get("text").getAsString());
            for (JsonElement action : step.getAsJsonObject().getAsJsonArray("actions")) {
                JsonObject fields = action.getAsJsonObject();
                if (fields.has("label")) {
                    keys.add(fields.get("label").getAsString());
                }
                String name = fields.has("name") ? fields.get("name").getAsString() : "";
                if (name.startsWith("gauge.") && !name.endsWith(".line")) {
                    keys.add(PREFIX + name);
                }
            }
        }
        for (String language : LANGUAGES) {
            JsonObject words = read(lang(language));
            for (String key : keys) {
                assertTrue(language + " 缺 " + key, words.has(key));
                assertFalse(language + " 的 " + key + " 是空的", words.get(key).getAsString().isBlank());
            }
        }
    }

    private static List<Double> lines(String name) throws IOException {
        // 这条刻度线先后停在哪几个位置，相邻重复的只算一次。
        List<Double> lines = new ArrayList<>();
        for (JsonElement step : read(SCENE).getAsJsonArray("steps")) {
            for (JsonElement action : step.getAsJsonObject().getAsJsonArray("actions")) {
                JsonObject fields = action.getAsJsonObject();
                if (!fields.has("name") || !fields.get("name").getAsString().equals(name)) {
                    continue;
                }
                JsonArray value = fields.getAsJsonArray("value");
                assertEquals("刻度线不该在一步里滑动", value.get(0).getAsDouble(), value.get(1).getAsDouble(), 0);
                double line = value.get(1).getAsDouble();
                if (lines.isEmpty() || lines.getLast() != line) {
                    lines.add(line);
                }
            }
        }
        return lines;
    }

    private static HumanOpeningConditions conditions() throws Exception {
        return HumanOpening.definitions(structure()).get(0).getPolicyConfig().unpack(HumanOpeningConditions.class);
    }

    private static BodyStructure structure() {
        return BodyStructure.newBuilder()
                .addMeridians(MeridianDefinition.newBuilder().setId("left_lung_meridian").setDisplayName("手太阴肺经"))
                .build();
    }

    private static String detail(JsonObject words, String step) {
        return words.get(PREFIX + step + ".detail").getAsString();
    }

    private static String lang(String language) {
        return "/assets/meridian_human_ui/lang/" + language + ".json";
    }

    private static String seconds(long millis) {
        // 规则里都是整秒。
        return String.valueOf(Math.round(millis / MILLIS_PER_SECOND));
    }

    private static JsonObject read(String resource) throws IOException {
        try (InputStream stream = HumanOpeningDemoTest.class.getResourceAsStream(resource)) {
            assertNotNull("找不到 " + resource, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
