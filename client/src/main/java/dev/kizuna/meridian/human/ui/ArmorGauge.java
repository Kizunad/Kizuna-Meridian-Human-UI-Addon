package dev.kizuna.meridian.human.ui;

/**
 * 一处护甲在屏幕上的样子随时间怎么变。读数一变不硬切，都走一小段过渡：
 * 换甲（穿上、脱下、换一类）由上往下抹过去，像盔落下、甲片合上；耐久换档时新裂纹渐渐显出来（修好则渐渐褪掉）；
 * 加上零件时描边渐渐染成铜色。另记挡下一击的闪和抖、磨到头碎掉的那一闪，第五档一直红白闪动。时间一律用秒。
 */
final class ArmorGauge {
    static final double WIPE_TIME = 0.35;
    static final double CRACK_TIME = 0.30;
    static final double COPPER_TIME = 0.25;
    static final double BLOCK_TIME = 0.14;
    static final double BREAK_TIME = 0.25;
    /** 第五档描边闪动，每秒两下，和要害图标见底时一样快。 */
    private static final double PULSE_RATE = 2;
    private static final double NEVER = -10;

    private ArmorReading reading;
    private String fromLook;
    private int fromStage;
    private double lookAt = NEVER;
    private int previousStage;
    private double stageAt = NEVER;
    private boolean copperFrom;
    private double copperAt = NEVER;
    private double blockStart = NEVER;
    private double breakUntil = NEVER;
    private double now;

    ArmorGauge(ArmorReading reading, double now) {
        // 第一次读到时直接落在当前读数上，不放过渡。
        this.reading = reading;
        this.fromLook = reading.look();
        this.fromStage = reading.stage();
        this.previousStage = reading.stage();
        this.copperFrom = reading.pieces();
        this.now = now;
    }

    void set(double time, ArmorReading next) {
        // 先看换没换甲，再看同一件甲的耐久和零件。
        now = time;
        ArmorReading before = reading;
        // 换档过渡走到一半又换档：从眼下更接近的那一档接着走。
        int shown = cracking() < 0.5 ? previousStage : before.stage();
        reading = next;
        if (!before.look().equals(next.look())) {
            if (before.worn() && !next.worn() && before.stage() == ArmorStage.LAST) {
                // 磨到最后一档的甲没了：算碎掉，先闪一下白。
                breakUntil = time + BREAK_TIME;
            }
            fromLook = before.look();
            fromStage = before.stage();
            lookAt = time;
            previousStage = next.stage();
            stageAt = NEVER;
        } else {
            if (next.worn() && next.durability().orElse(1) < before.durability().orElse(1) - 1e-9) {
                // 耐久少了：这一处刚替人挡了一下。
                blockStart = time;
            }
            if (next.stage() != before.stage()) {
                previousStage = shown;
                stageAt = time;
            }
        }
        if (next.pieces() != before.pieces()) {
            copperFrom = before.pieces();
            copperAt = time;
        }
    }

    void tick(double time) {
        // 每帧推进一次。
        now = time;
    }

    ArmorReading reading() {
        return reading;
    }

    String fromLook() {
        return fromLook;
    }

    int fromStage() {
        return fromStage;
    }

    double wipe() {
        // 换甲抹到哪了，零是刚开始，一是抹完。
        return progress(lookAt, WIPE_TIME);
    }

    int previousStage() {
        return previousStage;
    }

    double cracking() {
        // 换档的裂纹显出（或褪掉）到哪了，零到一。
        return progress(stageAt, CRACK_TIME);
    }

    double copper() {
        // 描边有几成是铜色：零件加上时从零涨到一，取下时从一落到零。
        double done = progress(copperAt, COPPER_TIME);
        double from = copperFrom ? 1 : 0;
        double to = reading.pieces() ? 1 : 0;
        return from + (to - from) * done;
    }

    boolean blocking() {
        // 挡下一击的那一下：描边闪白。
        return now - blockStart < BLOCK_TIME;
    }

    boolean breaking() {
        // 碎掉的那一下：整枚闪白。
        return now < breakUntil;
    }

    boolean critical() {
        // 第五档：描边一直红白闪动，任何界面缩放下都看得出这件甲要碎了。
        return reading.worn() && reading.stage() == ArmorStage.LAST;
    }

    double pulse() {
        return 0.5 + 0.5 * Math.sin(now * 2 * Math.PI * PULSE_RATE);
    }

    int[] offset() {
        // 挡击后的几步小位移，和要害图标挨打时同一套步子。
        return VitalGauge.shakeAt(now - blockStart);
    }

    private double progress(double start, double length) {
        double done = (now - start) / length;
        return Math.max(0, Math.min(1, done));
    }
}
