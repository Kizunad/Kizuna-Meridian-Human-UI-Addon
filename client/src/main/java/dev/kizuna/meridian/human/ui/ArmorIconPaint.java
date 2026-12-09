package dev.kizuna.meridian.human.ui;

/**
 * 把一处护甲画成十六格图标。每类甲每处只有一张完好的画，耐久五档是叠上去的黑色裂纹（和要害图标的裂纹同一种取色）；
 * 换甲时新画由上往下抹过旧画，抹到的那一行亮一下；零件是描边染铜色；第五档描边红白闪动；
 * 挡下一击描边闪白；碎的那一下整枚闪白。像素是 0xAARRGGBB，按行排。
 */
final class ArmorIconPaint {
    /** 裂纹格压暗到原色的这么多，和要害图标的裂纹一样。 */
    static final double CRACK_DARK = 0.18;
    private static final int WHITE = 0xFFFFFF;
    /** 零件的铜色描边：亮处和暗处两个色，按原描边的明暗取中间。 */
    private static final int COPPER = 0xC4783A;
    private static final int COPPER_DARK = 0x7A421E;
    /** 抹过去的那一行亮多少。 */
    private static final double SEAM_LIGHT = 0.55;

    /** 这一帧要画的状态；全部来自 {@link ArmorGauge}。 */
    record Look(double wipe, int fromStage, int stage, int previousStage, double cracking, double copper,
                boolean critical, double pulse, boolean blocking, boolean breaking) {
        static Look of(ArmorGauge gauge, boolean still) {
            // 静态显示偏好下过渡直接到位，不闪、不抖、不脉动；第五档的描边定在红色，仍然看得出。
            ArmorReading reading = gauge.reading();
            if (still) {
                return new Look(1, gauge.fromStage(), reading.stage(), reading.stage(), 1, reading.pieces() ? 1 : 0,
                        gauge.critical(), 0, false, false);
            }
            return new Look(gauge.wipe(), gauge.fromStage(), reading.stage(), gauge.previousStage(),
                    gauge.cracking(), gauge.copper(), gauge.critical(), gauge.pulse(), gauge.blocking(),
                    gauge.breaking());
        }
    }

    private ArmorIconPaint() {
        // 只有像素计算，不保存状态。
    }

    static int[] paint(ArmorArt from, ArmorArt to, Look look) {
        // 抹线以上画新的，以下画旧的；各自叠裂纹，再画描边，碎掉的那一闪盖在最上面。
        int size = VitalIconPaint.SIZE;
        int[] result = new int[size * size];
        int front = look.wipe() >= 1 ? size : (int) Math.floor(look.wipe() * (size + 1));
        for (int index = 0; index < result.length; index++) {
            int row = index / size;
            boolean fresh = row < front;
            ArmorArt art = fresh ? to : from;
            VitalIconPaint.Art picture = art.picture();
            if (look.breaking() && (from.picture().mask()[index] || to.picture().mask()[index])) {
                result[index] = VitalIconPaint.pack(VitalIconPaint.channels(WHITE), 0xFF);
                continue;
            }
            if (!picture.mask()[index]) {
                continue;
            }
            double[] pixel = VitalIconPaint.channels(picture.argb()[index]);
            double crack = fresh ? crack(art.cracks()[index], look) : full(art.cracks()[index], look.fromStage());
            if (crack > 0) {
                pixel = VitalIconPaint.scale(pixel, 1 - (1 - CRACK_DARK) * crack);
            }
            if (picture.rim()[index]) {
                pixel = rim(pixel, fresh ? look : settled(look));
            }
            if (fresh && row == front - 1 && look.wipe() < 1) {
                pixel = VitalIconPaint.mix(pixel, VitalIconPaint.channels(WHITE), SEAM_LIGHT);
            }
            result[index] = VitalIconPaint.pack(pixel, 0xFF);
        }
        return result;
    }

    static double crack(int from, Look look) {
        // 这一格裂得多深，零到一：已经在的裂纹全黑，这次换档新添的渐渐显出，修好的渐渐褪掉。
        if (from == 0) {
            return 0;
        }
        boolean now = from <= look.stage();
        boolean before = from <= look.previousStage();
        if (now && before) {
            return 1;
        }
        if (now) {
            return look.cracking();
        }
        if (before) {
            return 1 - look.cracking();
        }
        return 0;
    }

    private static double full(int from, int stage) {
        return from != 0 && from <= stage ? 1 : 0;
    }

    private static Look settled(Look look) {
        // 抹线以下还是旧的那件：只保留零件的铜边，不闪不脉动。
        return new Look(1, look.fromStage(), look.fromStage(), look.fromStage(), 1, look.copper(), false, 0, false,
                false);
    }

    private static double[] rim(double[] source, Look look) {
        // 描边：挡击闪白最优先；其次是第五档的红白闪动；再是零件的铜色；都不是就用原图的描边。
        if (look.blocking()) {
            return VitalIconPaint.channels(WHITE);
        }
        if (look.critical()) {
            return VitalIconPaint.mix(VitalIconPaint.channels(HumanWound.SEVERE.mark & WHITE),
                    VitalIconPaint.channels(WHITE), look.pulse());
        }
        if (look.copper() > 0) {
            double shade = Math.min(1, VitalIconPaint.luma(source) / 255.0 * 3);
            double[] copper = VitalIconPaint.mix(VitalIconPaint.channels(COPPER_DARK), VitalIconPaint.channels(COPPER),
                    shade);
            return VitalIconPaint.mix(source, copper, look.copper());
        }
        return source;
    }
}
