package dev.kizuna.meridian.human.ui;

/**
 * 红心一排只画「死线以上」的那部分血量：全身合计掉到两成时红心正好掉光，十成时十颗满。
 * 只改屏幕上画几颗，不改血量；死线与人体伤害结算里的全身血量死亡线是同一个比例。
 */
public final class VitalHearts {
    /** 全身合计血量低于这个比例人就死；到了这条线红心已经掉光。 */
    static final double DEATH_LINE = 0.2;
    /** 原版血量是单精度：正好落在死线上的读数会略偏出一点，按在线上算。 */
    private static final double ON_LINE = 1e-6;
    private static final int FULL_HALVES = 20;

    private VitalHearts() {
        // 只有换算，不保存状态。
    }

    static int halves(double ratio) {
        // 死线以上的部分线性摊到十颗红心上；还在线以上就至少留半颗，免得人还活着红心先空了。
        if (ratio <= DEATH_LINE + ON_LINE) {
            return 0;
        }
        double above = (Math.min(1, ratio) - DEATH_LINE) / (1 - DEATH_LINE);
        return Math.max(1, (int) Math.ceil(above * FULL_HALVES - 1e-9));
    }

    public static float shown(float health, float maximum) {
        // 原版按「血量上限的几分之几」排红心：把半颗数折回同一把尺，上限不是二十点时照样线性。
        if (maximum <= 0) {
            return health;
        }
        return halves((double) health / maximum) * maximum / FULL_HALVES;
    }
}
