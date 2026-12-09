package dev.kizuna.meridian.human.ui;

/**
 * 一类甲在一处的画：完好的那张图，和每一格从第几档起裂（零是不裂）。裂纹图的红色通道 ÷40 就是档数，
 * 只画在甲上，盔下面的脸、甲下面露出的布不裂。没穿的那张没有裂纹。
 */
record ArmorArt(VitalIconPaint.Art picture, int[] cracks) {
    static final int CRACK_UNIT = 40;

    ArmorArt {
        if (cracks.length != VitalIconPaint.SIZE * VitalIconPaint.SIZE) {
            throw new IllegalArgumentException(HumanUiErrors.MISSING_VITAL_ICON + "裂纹图不是 16×16");
        }
    }

    static ArmorArt of(int[] picture, int[] crackImage) {
        // crackImage 为空就是没穿的那张：整张不裂。
        int[] cracks = new int[VitalIconPaint.SIZE * VitalIconPaint.SIZE];
        if (crackImage != null) {
            for (int index = 0; index < cracks.length; index++) {
                if ((crackImage[index] >>> 24) > 0) {
                    cracks[index] = ((crackImage[index] >> 16) & 0xFF) / CRACK_UNIT;
                }
            }
        }
        return new ArmorArt(VitalIconPaint.art(picture, 0), cracks);
    }

    static int[] greyed(int[] bare) {
        // 没登记的甲：拿没穿的那张，去色压暗成一层灰壳，看得出穿着东西、又不冒充哪一类甲。
        int[] out = new int[bare.length];
        for (int index = 0; index < bare.length; index++) {
            int argb = bare[index];
            int red = (argb >> 16) & 0xFF;
            int green = (argb >> 8) & 0xFF;
            int blue = argb & 0xFF;
            int grey = (red * 30 + green * 59 + blue * 11) * 3 / 400;
            out[index] = (argb & 0xFF000000) | grey << 16 | grey << 8 | grey;
        }
        return out;
    }
}
