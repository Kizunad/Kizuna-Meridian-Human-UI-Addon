package dev.kizuna.meridian.human.ui;

/**
 * 一处要害在屏幕上的样子：数值之外还记着刚掉的那截、刚回的那截、闪白和抖动。
 * 时间一律用秒；只管表现，不改数值。
 */
final class VitalGauge {
    /** 掉的那截先白着停这么久。 */
    static final double GHOST_HOLD = 0.35;
    /** 再按每秒这么多退下去。 */
    static final double GHOST_FALL = 1.6;
    /** 回血时屏幕上的数值走这么久。 */
    static final double HEAL_TIME = 0.6;
    /** 刚回的那截亮这么久。 */
    static final double GLOW_TIME = 1.1;
    static final double FLASH_TIME = 0.12;
    static final double SHAKE_TIME = 0.32;
    private static final int[][] SHAKE = {{-1, 0}, {1, 0}, {-1, 1}, {1, 0}, {0, 0}};
    private static final double CHANGED = 1e-9;
    private static final double NEVER = -10;

    private double value;
    private double shown;
    private double ghost;
    private double ghostHold = NEVER;
    private double healFrom;
    private double healStart = NEVER;
    private double glowFrom;
    private double glowUntil = NEVER;
    private double flashUntil = NEVER;
    private double shakeStart = NEVER;
    private double now;

    VitalGauge(double value, double now) {
        // 第一次读到、或者换了一副身体（复活）时直接落在当前数值上，不放掉血的动效。
        this.value = value;
        this.shown = value;
        this.ghost = value;
        this.healFrom = value;
        this.glowFrom = value;
        this.now = now;
    }

    void set(double time, double next) {
        // 掉血：数值立刻到位，掉的那截留白、闪一下、抖一下；回血：数值慢慢走上去，走过的那截发亮。
        if (next < value - CHANGED) {
            flashUntil = time + FLASH_TIME;
            shakeStart = time;
        }
        follow(time, next);
    }

    void follow(double time, double next) {
        // 只跟数值、不闪不抖：护甲的保护值掉了不是人挨了打，它的闪和抖由挡击那一下另给。
        if (next < value - CHANGED) {
            ghost = Math.max(ghost, shown);
            ghostHold = time + GHOST_HOLD;
            shown = next;
            healStart = NEVER;
        } else if (next > value + CHANGED) {
            healFrom = shown;
            healStart = time;
            glowFrom = shown;
            glowUntil = time + HEAL_TIME + GLOW_TIME;
        }
        value = next;
    }

    void tick(double time) {
        // 每帧推进一次；帧间隔按实际流逝的时间算，掉帧时留白照样按时退完。
        double step = Math.max(0, time - now);
        now = time;
        if (time - healStart < HEAL_TIME && value > healFrom) {
            double progress = (time - healStart) / HEAL_TIME;
            double eased = 1 - (1 - progress) * (1 - progress);
            shown = healFrom + (value - healFrom) * eased;
        } else {
            shown = value;
        }
        if (time >= ghostHold) {
            ghost = Math.max(shown, ghost - GHOST_FALL * step);
        }
        ghost = Math.max(ghost, shown);
    }

    double value() {
        // 权威数值：归零与否只看它，不看还在走的屏幕数值。
        return value;
    }

    double shown() {
        return shown;
    }

    double ghost() {
        return ghost;
    }

    double glowFrom() {
        return glowFrom;
    }

    boolean flash() {
        // 挨打那一下整枚闪白。
        return now < flashUntil;
    }

    int[] offset() {
        // 挨打后的几步小位移，走完回到原位。
        return shakeAt(now - shakeStart);
    }

    static int[] shakeAt(double elapsed) {
        // 从挨那一下算起过了这么久时的位移；没开始或走完了就在原位。
        int index = (int) Math.floor(elapsed / (SHAKE_TIME / SHAKE.length));
        if (index >= 0 && index < SHAKE.length) {
            return SHAKE[index];
        }
        return SHAKE[SHAKE.length - 1];
    }

    double glow() {
        // 刚回的那截还有多亮，零到一。
        double left = glowUntil - now;
        if (left <= 0) {
            return 0;
        }
        return Math.min(1, left / GLOW_TIME);
    }

    double pulse() {
        // 见底时描边的脉动，零到一，每秒两下。
        return 0.5 + 0.5 * Math.sin(now * 2 * Math.PI * 2);
    }
}
