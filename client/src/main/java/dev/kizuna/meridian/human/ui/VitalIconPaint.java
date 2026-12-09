package dev.kizuna.meridian.human.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 把一枚十六格的要害图标按伤势画出来。每套图标只有四张原图，受伤、见底、归零的样子都在这里算，
 * 所以换一套图标只换四张图。三种表示法（填、褪色、裂纹）读同一份动效状态，各画各的。
 * 像素一律是 0xAARRGGBB，按行排。
 */
final class VitalIconPaint {
    static final int SIZE = 16;
    /** 剩不到这么多时描边脉动。 */
    static final double NEARLY_GONE = 1.0 / 6;
    /** 归零后图标的暗红。 */
    private static final int DEAD = 0x7A1212;
    private static final int WHITE = 0xFFFFFF;
    private static final int PIXELS = SIZE * SIZE;

    /** 伤势的三种表示法。 */
    enum Style {
        FILL("fill"), FADE("fade"), CRACK("crack");

        final String id;

        Style(String id) {
            this.id = id;
        }
    }

    /** 一张原图和从它算出来的轮廓、描边、裂纹走向。 */
    record Art(int[] argb, boolean[] mask, boolean[] rim, int[] cracks, int firstRow, int lastRow) { }

    /** 这一帧要画的状态；全部来自 {@link VitalGauge}。 */
    record Look(double value, double shown, double ghost, double glow, double glowFrom, boolean flash,
                double pulse) {
        static Look of(VitalGauge gauge, boolean still) {
            // 静态显示偏好下只保留数值和颜色：不闪白、不脉动，掉的那截和回的那截直接到位。
            if (still) {
                return new Look(gauge.value(), gauge.value(), gauge.value(), 0, gauge.value(), false, 0);
            }
            return new Look(gauge.value(), gauge.shown(), gauge.ghost(), gauge.glow(), gauge.glowFrom(),
                    gauge.flash(), gauge.pulse());
        }
    }

    private VitalIconPaint() {
        // 只有像素计算，不保存状态。
    }

    static Art art(int[] argb, long seed) {
        // 原图读进来时算一次：哪些格子有图、哪一圈是描边、裂纹沿哪条路走。
        if (argb.length != PIXELS) {
            throw new IllegalArgumentException("要害图标必须是 16×16：" + argb.length);
        }
        boolean[] mask = new boolean[PIXELS];
        int first = -1;
        int last = -1;
        for (int index = 0; index < PIXELS; index++) {
            mask[index] = (argb[index] >>> 24) > 0;
            if (mask[index]) {
                if (first < 0) {
                    first = index / SIZE;
                }
                last = index / SIZE;
            }
        }
        if (first < 0) {
            throw new IllegalArgumentException("要害图标是空的");
        }
        boolean[] rim = rim(mask);
        return new Art(argb.clone(), mask, rim, cracks(mask, rim, seed), first, last);
    }

    static int[] paint(Art art, Style style, Look look) {
        // 先按表示法画里面，再画描边（伤势的颜色、见底的脉动），闪白盖在最上面。
        double shown = look.shown();
        double ghost = Math.max(look.ghost(), shown);
        HumanWound wound = HumanWound.of(shown);
        boolean hurt = wound != HumanWound.NONE;
        int color = wound.mark & WHITE;
        boolean dead = look.value() <= 0;
        double[][] out = new double[PIXELS][];
        for (int index = 0; index < PIXELS; index++) {
            out[index] = channels(art.argb()[index]);
        }
        if (dead) {
            for (int index = 0; index < PIXELS; index++) {
                out[index] = scale(colorize(out[index], DEAD), 0.45);
            }
        } else if (style == Style.FILL) {
            fill(art, look, shown, ghost, hurt, color, out);
        } else if (style == Style.FADE) {
            fade(look, shown, ghost, out);
        } else {
            crack(art, look, shown, ghost, hurt, color, out);
        }
        int[] result = new int[PIXELS];
        boolean nearlyGone = !dead && shown > 0 && shown <= NEARLY_GONE;
        for (int index = 0; index < PIXELS; index++) {
            if (!art.mask()[index]) {
                continue;
            }
            double[] pixel = out[index];
            if (art.rim()[index]) {
                if (dead) {
                    pixel = channels(DEAD);
                } else if (nearlyGone) {
                    pixel = mix(channels(HumanWound.SEVERE.mark), channels(WHITE), look.pulse());
                } else if (hurt) {
                    pixel = scale(channels(color), 0.92);
                }
            }
            if (look.flash()) {
                pixel = channels(WHITE);
            }
            result[index] = pack(pixel);
        }
        return result;
    }

    private static void fill(Art art, Look look, double shown, double ghost, boolean hurt, int color,
                             double[][] out) {
        // 自下而上填：剩下的保持本色（带一点伤势的颜色），掉了的上半截暗下去；刚掉的那截先白着。
        int count = art.lastRow() - art.firstRow() + 1;
        int kept = kept(shown, count);
        int ghostKept = Math.max(kept, kept(ghost, count));
        int glowKept = kept(look.glowFrom(), count);
        for (int index = 0; index < PIXELS; index++) {
            if (!art.mask()[index]) {
                continue;
            }
            // 自下往上数这是第几行，零是最底下一行。
            int row = art.lastRow() - index / SIZE;
            double[] source = out[index];
            double grey = luma(source);
            double[] pixel = source;
            if (hurt) {
                pixel = blend(source, 0.45, colorize(source, color), 0.55);
            }
            if (row >= kept) {
                double[] tone = channels(color);
                pixel = new double[] {grey * 0.34 + tone[0] * 0.08, grey * 0.34 + tone[1] * 0.08,
                        grey * 0.34 + tone[2] * 0.08};
                if (row < ghostKept && !art.rim()[index]) {
                    pixel = channels(WHITE);
                }
            } else if (look.glow() > 0 && row >= glowKept) {
                pixel = mix(pixel, channels(WHITE), 0.75 * look.glow());
            }
            out[index] = pixel;
        }
    }

    private static void fade(Look look, double shown, double ghost, double[][] out) {
        // 整枚褪色：颜色跟着「刚掉的那截」慢慢走，先泛白，再褪到新的颜色；伤得越重越暗。
        HumanWound wound = HumanWound.of(ghost);
        double amount = 0;
        if (wound != HumanWound.NONE) {
            amount = Math.min(1, 0.25 + (1 - ghost) * 1.1);
        }
        double veil = Math.min(0.6, (ghost - shown) * 2.2);
        for (int index = 0; index < PIXELS; index++) {
            double[] pixel = mix(out[index], colorize(out[index], wound.mark & WHITE), amount);
            pixel = scale(pixel, 0.5 + 0.5 * ghost);
            if (veil > 0) {
                pixel = mix(pixel, channels(WHITE), veil);
            }
            if (look.glow() > 0) {
                pixel = mix(pixel, channels(WHITE), 0.4 * look.glow());
            }
            out[index] = pixel;
        }
    }

    private static void crack(Art art, Look look, double shown, double ghost, boolean hurt, int color,
                              double[][] out) {
        // 裂纹：伤得越重裂得越长；新裂的那段先白着，等留白退完再暗下去；合上的那段先亮一下。
        if (hurt) {
            for (int index = 0; index < PIXELS; index++) {
                out[index] = blend(out[index], 0.75, colorize(out[index], color), 0.25);
            }
        }
        int[] path = art.cracks();
        int current = cracked(path.length, shown);
        int old = cracked(path.length, ghost);
        for (int step = 0; step < current; step++) {
            if (step >= old) {
                out[path[step]] = channels(WHITE);
            } else {
                out[path[step]] = scale(out[path[step]], 0.18);
            }
        }
        if (look.glow() > 0) {
            int healed = cracked(path.length, look.glowFrom());
            for (int step = current; step < healed; step++) {
                out[path[step]] = mix(out[path[step]], channels(WHITE), 0.8 * look.glow());
            }
        }
    }

    static int kept(double ratio, int count) {
        // 还剩几行；只要还有血就至少留一行，归零才全空。
        if (ratio <= 0) {
            return 0;
        }
        return Math.max(1, (int) Math.round(count * Math.min(1, ratio)));
    }

    static int cracked(int length, double ratio) {
        // 裂纹走到第几格：没伤不裂，掉到一成多就裂到头。
        return (int) Math.round(length * Math.min(1, (1 - Math.min(1, ratio)) * 1.15));
    }

    private static boolean[] rim(boolean[] mask) {
        // 上下左右有一边挨着透明（或图边）的格子就是描边。
        boolean[] rim = new boolean[PIXELS];
        for (int index = 0; index < PIXELS; index++) {
            int x = index % SIZE;
            int y = index / SIZE;
            boolean inside = x > 0 && x < SIZE - 1 && y > 0 && y < SIZE - 1
                    && mask[index - 1] && mask[index + 1] && mask[index - SIZE] && mask[index + SIZE];
            rim[index] = mask[index] && !inside;
        }
        return rim;
    }

    private static int[] cracks(boolean[] mask, boolean[] rim, long seed) {
        // 三道从上往下走的裂纹，按出现的先后排成一列格子；同一张图每次走出来都一样。
        Random random = new Random(seed);
        boolean[] inner = new boolean[PIXELS];
        List<Integer> columns = new ArrayList<>();
        for (int x = 0; x < SIZE; x++) {
            boolean any = false;
            for (int y = 0; y < SIZE; y++) {
                inner[y * SIZE + x] = mask[y * SIZE + x] && !rim[y * SIZE + x];
                any |= inner[y * SIZE + x];
            }
            if (any) {
                columns.add(x);
            }
        }
        List<Integer> order = new ArrayList<>();
        if (columns.isEmpty()) {
            return new int[0];
        }
        int[] starts = {columns.get(columns.size() / 2), columns.get(columns.size() / 4),
                columns.get(columns.size() * 3 / 4)};
        for (int start : starts) {
            int x = start;
            int y = 0;
            while (!inner[y * SIZE + x]) {
                y++;
            }
            while (x >= 0 && x < SIZE && y < SIZE && inner[y * SIZE + x]) {
                if (!order.contains(y * SIZE + x)) {
                    order.add(y * SIZE + x);
                }
                int side = new int[] {-1, 0, 0, 1}[random.nextInt(4)];
                boolean turn = random.nextDouble() < 0.3 && x + side >= 0 && x + side < SIZE
                        && inner[y * SIZE + x + side];
                if (turn) {
                    // 横着拐一格。
                    x += side;
                } else {
                    x += random.nextInt(3) - 1;
                    y++;
                }
            }
        }
        return order.stream().mapToInt(Integer::intValue).toArray();
    }

    static double[] colorize(double[] rgb, int color) {
        // 保留明暗，把颜色换成伤势那一档的颜色：暗处是它的深色，亮处往白里提一点。
        double light = luma(rgb);
        double tone = Math.clamp(light / 185, 0, 1);
        double high = Math.clamp((light - 185) / 70, 0, 1) * 0.55;
        double[] target = channels(color);
        double lift = 255 * high;
        double keep = tone * (1 - high);
        return new double[] {target[0] * keep + lift, target[1] * keep + lift, target[2] * keep + lift};
    }

    static double luma(double[] rgb) {
        return rgb[0] * 0.299 + rgb[1] * 0.587 + rgb[2] * 0.114;
    }

    static double[] channels(int color) {
        return new double[] {color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF};
    }

    static double[] scale(double[] rgb, double factor) {
        return new double[] {rgb[0] * factor, rgb[1] * factor, rgb[2] * factor};
    }

    static double[] mix(double[] from, double[] to, double amount) {
        // 按比例从一个颜色走向另一个。
        return blend(from, 1 - amount, to, amount);
    }

    static double[] blend(double[] first, double firstShare, double[] second, double secondShare) {
        // 两个颜色各取几成加起来。
        return new double[] {first[0] * firstShare + second[0] * secondShare,
                first[1] * firstShare + second[1] * secondShare, first[2] * firstShare + second[2] * secondShare};
    }

    private static int pack(double[] rgb) {
        // 有图的格子一律不透明。
        return pack(rgb, 0xFF);
    }

    static int pack(double[] rgb, int alpha) {
        // 颜色四舍五入后截到零到二百五十五。
        int red = Math.clamp(Math.round(rgb[0]), 0, 255);
        int green = Math.clamp(Math.round(rgb[1]), 0, 255);
        int blue = Math.clamp(Math.round(rgb[2]), 0, 255);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }
}
