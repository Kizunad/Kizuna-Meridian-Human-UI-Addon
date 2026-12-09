package dev.kizuna.meridian.human.ui;

import java.util.Arrays;

/** 真实客户端验收读要害图标的口子：和正式类放同一个包，只进 smoke 源集，不进发布 JAR。 */
public final class VitalHudProbe {
    /** 屏幕上最近一帧画的四处读数、用的图标套和表示法、图标一排的左上角。 */
    public record Frame(double head, double neck, double chest, double heart, String art, String style, int left,
                        int top) { }

    private VitalHudProbe() {
        // 只转述。
    }

    public static String armorFrame() {
        // 护甲一排最近一帧画的读数和位置；没画过是空。
        var shown = ArmorHud.shown();
        return shown == null ? null : shown.readings() + " at " + shown.left() + "," + shown.top();
    }

    public static String armor() {
        // 五处按头、身、臂、腿、脚排，每处写「类别:档」，加了零件再带「+」；没画过是空。
        var shown = ArmorHud.shown();
        if (shown == null) {
            return null;
        }
        var line = new StringBuilder();
        for (ArmorSlot slot : ArmorSlot.values()) {
            ArmorReading reading = shown.readings().get(slot);
            if (!line.isEmpty()) {
                line.append(' ');
            }
            line.append(reading.look()).append(':').append(reading.stage()).append(reading.pieces() ? "+" : "");
        }
        return line.toString();
    }

    public static Frame frame() {
        // 还没画过就是空。
        var shown = VitalHud.shown();
        if (shown == null) {
            return null;
        }
        var signs = shown.signs();
        return new Frame(signs.head(), signs.neck(), signs.chest(), signs.heart(), shown.choice().art().id,
                shown.choice().style().id, shown.left(), shown.top());
    }

    public static void choose(String art, String style) {
        // 走设置页按钮落盘的同一个入口：存下去，下一帧就换。
        var chosenArt = Arrays.stream(VitalSettings.Art.values()).filter(value -> value.id.equals(art)).findFirst()
                .orElseThrow();
        var chosenStyle = Arrays.stream(VitalIconPaint.Style.values()).filter(value -> value.id.equals(style))
                .findFirst().orElseThrow();
        VitalSettings.set(new VitalSettings.Choice(chosenArt, chosenStyle));
    }

    public static int heartHalves(float health, float maximum) {
        // 红心一排此刻该画几个半颗。
        return Math.round(VitalHearts.shown(health, maximum) * 20 / maximum);
    }

    public static String artLine() {
        return VitalSettingsPage.artLine(VitalSettings.current()).getString();
    }

    public static String styleLine() {
        return VitalSettingsPage.styleLine(VitalSettings.current()).getString();
    }
}
