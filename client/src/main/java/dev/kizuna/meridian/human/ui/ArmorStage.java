package dev.kizuna.meridian.human.ui;

/**
 * 耐久分五档，每档两成：一档完好，五档满布将碎。图上的裂纹按档叠，第五档另有描边红白闪动，
 * 界面缩放再小也认得出最要紧的那一档。
 */
final class ArmorStage {
    static final int FIRST = 1;
    static final int LAST = 5;
    /** 各档的下界：耐久不低于它就还在这一档或更好的档。 */
    private static final double[] FROM = {0.8, 0.6, 0.4, 0.2};

    private ArmorStage() {
        // 只有分档规则。
    }

    static int of(double durability) {
        for (int index = 0; index < FROM.length; index++) {
            if (durability >= FROM[index]) {
                return index + FIRST;
            }
        }
        return LAST;
    }
}
