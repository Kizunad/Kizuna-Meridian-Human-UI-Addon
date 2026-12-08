package dev.kizuna.meridian.human.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;
import com.google.protobuf.Any;
import dev.kizuna.meridian.human.protocol.pb.HumanOpeningMessages.OriginPhysique;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.Test;

/** 走查 D17：出身给了四肢耐力，检视摘要写一行，倍率和 Human 算的一致；没给的不写。 */
public class HumanPhysiqueLineTest {
    @Test
    public void enduringLimbsGetALineOthersDoNot() {
        var line = HumanPhysiqueLine.of(body(OriginPhysique.newBuilder().setEnduringLimbs(true).build()));
        assertTrue("耐力出身没有体质行", line.isPresent());
        assertEquals(HumanPhysiqueLine.ENDURING, ((TranslatableContents) line.get().getContents()).getKey());
        assertEquals(Optional.empty(), HumanPhysiqueLine.of(body(OriginPhysique.newBuilder().setEnduringLimbs(false).build())));
        assertEquals(Optional.empty(), HumanPhysiqueLine.of(BodySnapshot.getDefaultInstance()));
    }

    @Test
    public void textUsesTheSameMultiplierAsHuman() throws Exception {
        var field = dev.kizuna.meridian.human.server.HumanPhysique.class.getDeclaredField("ENDURANCE");
        field.setAccessible(true);
        String multiplier = "×" + field.getDouble(null);
        for (String locale : new String[] {"zh_cn", "en_us"}) {
            try (var in = getClass().getResourceAsStream("/assets/meridian_human_ui/lang/" + locale + ".json")) {
                String text = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                        .getAsJsonObject().get(HumanPhysiqueLine.ENDURING).getAsString();
                assertTrue(locale + " 倍率和 Human 不一致：" + text + " 应含 " + multiplier,
                        text.replace(" ", "").contains(multiplier));
            }
        }
    }

    private static BodySnapshot body(OriginPhysique physique) {
        return BodySnapshot.newBuilder().putAddonProgress(HumanPhysiqueLine.KEY, Any.pack(physique)).build();
    }
}
