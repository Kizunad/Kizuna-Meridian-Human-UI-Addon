package dev.kizuna.meridian.human.ui;

import java.util.Properties;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/** 要害图标的两项显示偏好：缺省、读写、设置页上点一下换到哪一个。 */
public class VitalSettingsTest {
    @Test
    public void defaultsToFleshIconsFilledFromTheBottom() {
        // 用户定的缺省；配置文件里没写的项也落到缺省上。
        var choice = VitalSettings.Choice.parse(new Properties());
        assertEquals(VitalSettings.Art.FLESH, choice.art());
        assertEquals(VitalIconPaint.Style.FILL, choice.style());
        Properties partial = new Properties();
        partial.setProperty("wounds", "crack");
        assertEquals(new VitalSettings.Choice(VitalSettings.Art.FLESH, VitalIconPaint.Style.CRACK),
                VitalSettings.Choice.parse(partial));
    }

    @Test
    public void everyCombinationSurvivesBeingWrittenAndReadBack() {
        // 两套图标乘三种表示法，六种组合存下去再读回来都不变。
        for (var art : VitalSettings.Art.values()) {
            for (var style : VitalIconPaint.Style.values()) {
                var choice = new VitalSettings.Choice(art, style);
                assertEquals(choice, VitalSettings.Choice.parse(choice.store()));
            }
        }
    }

    @Test
    public void clickingCyclesOneOptionAndLeavesTheOtherAlone() {
        // 两项互不牵连：换图标套不动表示法，换表示法不动图标套；点到头回到第一个。
        var start = VitalSettings.Choice.DEFAULT;
        assertEquals(new VitalSettings.Choice(VitalSettings.Art.JADE, VitalIconPaint.Style.FILL), start.nextArt());
        assertEquals(start, start.nextArt().nextArt());
        assertEquals(new VitalSettings.Choice(VitalSettings.Art.FLESH, VitalIconPaint.Style.FADE), start.nextStyle());
        assertEquals(VitalIconPaint.Style.CRACK, start.nextStyle().nextStyle().style());
        assertEquals(start, start.nextStyle().nextStyle().nextStyle());
    }

    @Test
    public void anUnknownValueIsRejectedInsteadOfSilentlyReplaced() {
        // 手改配置写错了要报出来，不能悄悄换成另一套。
        Properties wrong = new Properties();
        wrong.setProperty("icons", "bone");
        assertThrows(IllegalArgumentException.class, () -> VitalSettings.Choice.parse(wrong));
    }
}
