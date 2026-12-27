package dev.kizuna.meridian.human.ui;

import dev.kizuna.inventoryui.client.scene.SceneScreen;
import dev.kizuna.inventoryui.client.scene.SceneScript;
import dev.kizuna.inventoryui.client.scene.SceneTheme;
import dev.kizuna.inventoryui.scene.SceneDocument;
import dev.kizuna.inventoryui.scene.SceneDocument.Action;
import dev.kizuna.inventoryui.scene.SceneDocument.Actor;
import dev.kizuna.inventoryui.scene.SceneDocument.Block;
import dev.kizuna.inventoryui.scene.SceneDocument.Cell;
import dev.kizuna.inventoryui.scene.SceneDocument.Point;
import dev.kizuna.inventoryui.scene.SceneDocument.Span;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import dev.kizuna.meridian.protocol.pb.BodyMessages.MeridianOpeningStage;
import dev.kizuna.meridian.qinggong.client.flow.FlowClient;
import dev.kizuna.meridian.qinggong.flow.FlowFeats;
import dev.kizuna.meridian.qinggong.flow.FlowFitness.Aid;
import dev.kizuna.meridian.ui.api.MeridianAction;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * 经脉窗口里选中一条没开的脉时，看看开了以后有什么不同：两个小人一起做同一件事，灰的是现在的自己，亮的是开了以后的自己。
 * 远近、高低、长短都按本人此刻的身体现算（和真做时同一份算式），场景跟着排，不用标准人。
 */
final class MeridianAidDemos {
    static final String PREFIX = "demo.meridian_human_ui.aid.";
    private static final Identifier ICON =
            Identifier.fromNamespaceAndPath("meridian_human_ui", "textures/gui/actions/after_opening.png");
    private static final String NOW = "now";
    private static final String OPENED = "opened";
    private static final float EAST = -90;
    /** 灰的在前头一道，亮的在后头一道。 */
    private static final double FRONT = 3.5;
    private static final double BACK = 0.5;
    private static final int LANES = 4;
    private static final String FLOOR = "minecraft:smooth_stone";
    private static final String HALF = "minecraft:smooth_stone_slab[type=bottom]";
    /** 站在地板上时脚的高度。 */
    private static final double GROUND = 1;
    /** 站直的人头顶离脚多高，留一点余地。 */
    private static final double HEAD = 1.95;
    /** 斜着看，高低错落看得清。 */
    private static final SceneDocument.Camera ACROSS = new SceneDocument.Camera(22, 14, 1, Optional.empty());
    /** 正对着看：比远近的两样，斜了后头那道会整个往一边偏，多出来的那点正好看不出。 */
    private static final SceneDocument.Camera STRAIGHT = new SceneDocument.Camera(0, 22, 1, Optional.empty());
    private static final String POOL = "minecraft:prismarine_bricks";
    /** 水面多高，和平着潜游时脚底多高：整个人都在水下。 */
    static final double SURFACE = 3.8;
    static final double DEEP = 1.9;
    private static final int READY = 12;
    private static final int LINGER = 35;
    /** 一条肺经让人多憋几成，和人体附属的 HumanMeridianAid.BREATH_PER_LUNG 对着。 */
    static final double BREATH_PER_LUNG = 0.25;
    /** 憋气没法按真时间演：没开脉的那口气演这么多刻，别的按比例。 */
    private static final double BREATH_TICKS = 110;

    /** 哪条脉演哪一样。 */
    enum Kind { LUNG, LARGE_INTESTINE, STOMACH, SPLEEN }

    /** 同一件事，现在做成什么样、开了以后做成什么样。 */
    record Pair(FlowFeats now, FlowFeats opened) { }

    private MeridianAidDemos() {
        // 只有静态入口。
    }

    /** 选中的这条脉有示范、还没开，就给一个入口。 */
    static Optional<MeridianAction> action(BodySnapshot body, String meridianId) {
        Optional<Kind> kind = kind(meridianId);
        if (kind.isEmpty() || body.getVitality().getDead() || opened(body, meridianId)) {
            return Optional.empty();
        }
        return Optional.of(new MeridianAction("meridian-after-opening",
                Component.translatable(PREFIX + "action").getString(), ICON,
                Component.translatable(PREFIX + "action.hint").getString(), () -> open(body, meridianId, kind.get())));
    }

    static Optional<Kind> kind(String meridianId) {
        return switch (meridianId.replaceFirst("^(left|right)_", "").replaceFirst("_meridian$", "")) {
            case "lung" -> Optional.of(Kind.LUNG);
            case "large_intestine" -> Optional.of(Kind.LARGE_INTESTINE);
            case "stomach" -> Optional.of(Kind.STOMACH);
            case "spleen" -> Optional.of(Kind.SPLEEN);
            default -> Optional.empty();
        };
    }

    private static boolean opened(BodySnapshot body, String meridianId) {
        return body.getMeridianStatesList().stream().anyMatch(state -> state.getId().equals(meridianId)
                && state.getOpening().getStage() == MeridianOpeningStage.OPENED);
    }

    private static void open(BodySnapshot body, String meridianId, Kind kind) {
        Aid more = switch (kind) {
            case LUNG -> Aid.NONE;
            case LARGE_INTESTINE -> new Aid(0, 1, 0);
            case STOMACH -> new Aid(1, 0, 0);
            case SPLEEN -> new Aid(0, 0, 1);
        };
        var now = FlowClient.feats(Aid.NONE);
        var opened = FlowClient.feats(more);
        if (now.isEmpty() || opened.isEmpty()) {
            return;
        }
        // 肺经只看另一侧开没开：这一侧开了，憋气在现有的底子上再长一份。
        String other = meridianId.startsWith("left_") ? meridianId.replaceFirst("^left_", "right_")
                : meridianId.replaceFirst("^right_", "left_");
        double base = 1 + (opened(body, other) ? BREATH_PER_LUNG : 0);
        Minecraft client = Minecraft.getInstance();
        client.gui.setScreen(new SceneScreen(script(kind, new Pair(now.get(), opened.get()),
                (base + BREATH_PER_LUNG) / base), SceneTheme.DARK, client.gui.screen()));
    }

    /** 排好一段示范。longer 是憋气开了以后是现在的几倍。 */
    static SceneScript script(Kind kind, Pair pair, double longer) {
        Stage stage = switch (kind) {
            case STOMACH -> slide(pair);
            case LARGE_INTESTINE -> climb(pair);
            case SPLEEN -> drop(pair);
            case LUNG -> dive(longer);
        };
        String key = PREFIX + kind.name().toLowerCase(java.util.Locale.ROOT);
        return new SceneScript(stage.document(key), Component.translatable(key + ".title"),
                List.of(Component.translatable(key)), List.of(Component.translatable(key + ".detail")), Map.of());
    }

    // ---- 胃经：一样的跑，一样的铲，看谁铲得远 ----

    private static Stage slide(Pair pair) {
        Stage stage = new Stage(STRAIGHT);
        double run = 10 * FlowFeats.SPRINT;
        double end = 0;
        for (Take take : stage.pair()) {
            FlowFeats feats = take.pick(pair);
            take.at(new Point(0.7, GROUND, take.lane));
            take.stand(READY);
            take.glide(0.7 + run, GROUND, 10, "run", 14);
            double from = 0.7 + run;
            double last = 0;
            for (int tick = 0; tick < feats.slide().size(); tick++) {
                last = feats.slide().get(tick);
                // 起身段四刻，之后滑铲循环一圈十刻。
                if (tick < 4) {
                    take.pose("move_slide_enter", tick / 4.0, (tick + 1) / 4.0, 1);
                } else {
                    take.pose("move_slide", (tick - 4) % 10 / 10.0, ((tick - 4) % 10 + 1) / 10.0, 1);
                }
                take.move(new Point(from + last, GROUND, take.lane), 1);
            }
            take.pose("move_slide_exit", 0, 1, 5);
            take.rest(5);
            take.stand(1);
            end = Math.max(end, from + last);
        }
        stage.floor((int) Math.ceil(end + 1));
        return stage;
    }

    // ---- 大肠经：一样高的墙，跳起来看谁抓得住沿、谁翻得快 ----

    private static Stage climb(Pair pair) {
        Stage stage = new Stage(ACROSS);
        double height = wallHeight(pair.now().ledge(), pair.opened().ledge());
        int wall = 4;
        for (Take take : stage.pair()) {
            FlowFeats feats = take.pick(pair);
            take.at(new Point(1.2, GROUND, take.lane));
            take.stand(READY);
            double x = wall - 0.31;
            take.glide(x, GROUND, 9, "run", 14);
            double y = 0;
            double rise = 0.42;
            take.stand(0);
            boolean grabs = feats.ledge() >= height;
            while (rise > 0) {
                y += rise;
                rise = (rise - 0.08) * 0.98;
                take.move(new Point(x, GROUND + y, take.lane), 1);
            }
            if (grabs) {
                // 抓住了：翻上去的快慢就是臂力的快慢，剪辑跟着放慢。
                int ticks = Math.max(1, (int) Math.ceil((height - y) / feats.lift()));
                take.pose("move_ledge_climb", 0, 1, ticks);
                take.move(new Point(x, GROUND + height, take.lane), ticks);
                take.stand(0);
                take.move(new Point(wall + 0.6, GROUND + height, take.lane), 4);
            } else {
                while (y > 0) {
                    y = Math.max(0, y + rise);
                    rise = (rise - 0.08) * 0.98;
                    take.move(new Point(x, GROUND + y, take.lane), 1);
                }
            }
        }
        stage.floor(wall + 2);
        for (int x = wall; x < wall + 2; x++) {
            stage.column(x, 0, height);
            stage.column(x, LANES - 1, height);
        }
        return stage;
    }

    /** 墙砌多高：有半格一档能叫现在抓不住、开了以后抓得住，就用那一档；没有就用两个人都抓得住的最高一档，看谁翻得快。 */
    static double wallHeight(double now, double opened) {
        return Math.floor(opened * 2) / 2 > now ? Math.floor(opened * 2) / 2 : Math.floor(now * 2) / 2;
    }

    // ---- 脾经：各自从滚一下还不伤的最高处跳下来 ----

    private static Stage drop(Pair pair) {
        Stage stage = new Stage(ACROSS);
        double step = 0;
        for (Take take : stage.pair()) {
            double height = Math.floor(take.pick(pair).drop() * 2) / 2;
            stage.column(0, (int) take.lane, height);
            stage.column(1, (int) take.lane, height);
            take.at(new Point(0.8, GROUND + height, take.lane));
            take.stand(READY);
            take.glide(2.4, GROUND + height, 7, "walk", 20);
            take.stand(0);
            double y = height;
            double sink = 0;
            double x = 2.4;
            while (y > 0) {
                sink = (sink + 0.08) * 0.98;
                y = Math.max(0, y - sink);
                x += 0.05;
                take.move(new Point(x, GROUND + y, take.lane), 1);
            }
            take.pose("move_roll", 0, 1, 8);
            take.move(new Point(x + 2.4, GROUND, take.lane), 8);
            take.stand(0);
            step = Math.max(step, x + 2.4);
        }
        stage.floor((int) Math.ceil(step + 1));
        return stage;
    }

    // ---- 肺经：一起潜下去往前游，看谁先憋不住 ----

    private static Stage dive(double longer) {
        Stage stage = new Stage(STRAIGHT);
        double speed = 0.055;
        double end = 0;
        for (Take take : stage.pair()) {
            int ticks = (int) Math.round(BREATH_TICKS * (take.actor.equals(NOW) ? 1 : longer));
            double far = 1.2 + ticks * speed;
            take.at(new Point(1.2, DEEP, take.lane));
            take.swim(new Point(far, DEEP, take.lane), ticks);
            // 憋不住了：一串气泡，浮上去换气。
            take.bubbles(new Point(far + 0.4, DEEP + 0.6, take.lane), 14);
            take.stand(0);
            take.move(new Point(far + 0.3, SURFACE - 1.35, take.lane), 14);
            end = Math.max(end, far);
        }
        int length = (int) Math.ceil(end + 1.5);
        stage.floor(length);
        // 水只画得出一层水面，四边空着就像悬在半空的一块板：后头和两头砌上池壁，前头敞着看里面。
        for (int y = 0; y < SURFACE; y++) {
            for (int x = -1; x <= length; x++) {
                stage.blocks.add(new Block(new Cell(x, y, -1), POOL));
            }
            for (int z = 0; z < LANES; z++) {
                stage.blocks.add(new Block(new Cell(-1, y, z), POOL));
                stage.blocks.add(new Block(new Cell(length, y, z), POOL));
            }
        }
        stage.actions.add(new Timed(0, 0, span -> new SceneDocument.Liquid(span,
                new SceneDocument.Box(new Cell(0, 1, 0), new Cell(length - 1, 1, LANES - 1)), SURFACE - 1, SURFACE - 1,
                OptionalInt.empty(), 0, false)));
        return stage;
    }

    /** 一个动作占第几刻到第几刻；整段多长要两个人都排完才知道，所以最后才换算成比例。 */
    private record Timed(double from, double to, java.util.function.Function<Span, Action> action) { }

    private static final class Stage {
        final List<Block> blocks = new ArrayList<>();
        final List<Actor> actors = new ArrayList<>();
        final List<Timed> actions = new ArrayList<>();
        final SceneDocument.Camera camera;
        double length;
        /** 两个人从头到尾头顶到过的最高处。 */
        double top;

        Stage(SceneDocument.Camera camera) {
            this.camera = camera;
        }

        List<Take> pair() {
            return List.of(new Take(this, NOW, DemoFigures.FADED, FRONT),
                    new Take(this, OPENED, DemoFigures.BRIGHT, BACK));
        }

        void floor(int size) {
            for (int x = 0; x < size; x++) {
                for (int z = 0; z < LANES; z++) {
                    blocks.add(new Block(new Cell(x, 0, z), FLOOR));
                }
            }
        }

        /** 地板上砌一根柱子，半格用半砖。 */
        void column(int x, int z, double height) {
            int full = (int) Math.floor(height);
            for (int y = 1; y <= full; y++) {
                blocks.add(new Block(new Cell(x, y, z), "minecraft:stone_bricks"));
            }
            if (height > full) {
                blocks.add(new Block(new Cell(x, full + 1, z), HALF));
            }
        }

        SceneDocument document(String key) {
            // 取框只看方块，人站到墙头上会出框；头顶那一格放块空气，把框撑到够高。
            blocks.add(new Block(new Cell(0, (int) Math.floor(top), 0), "minecraft:air"));
            double total = length + LINGER;
            List<Action> spans = actions.stream()
                    .map(item -> item.action().apply(new Span(item.from() / total, item.to() / total))).toList();
            return new SceneDocument(key + ".title", camera, List.of(),
                    blocks, actors, List.of(new SceneDocument.Step("", key, key + ".detail", (int) Math.ceil(total),
                    spans)));
        }
    }

    /** 一个小人从头到尾做的事，按刻往后排。 */
    private static final class Take {
        final Stage stage;
        final String actor;
        final String driver;
        final double lane;
        private Point here;
        private double clock;

        Take(Stage stage, String actor, String driver, double lane) {
            this.stage = stage;
            this.actor = actor;
            this.driver = driver;
            this.lane = lane;
        }

        FlowFeats pick(Pair pair) {
            return actor.equals(NOW) ? pair.now() : pair.opened();
        }

        void at(Point start) {
            here = start;
            reach(start);
            stage.actors.add(new Actor(actor, "player", start, EAST, "", ""));
        }

        /** 从这一刻起站着，不摆动作。 */
        void stand(int ticks) {
            stage.actions.add(new Timed(clock, clock + 1, span -> new SceneDocument.Pose(span, actor, driver,
                    DemoFigures.STAND, 0, 0)));
            rest(ticks);
        }

        /** 摆一段动作，不推进时间。 */
        void pose(String clip, double from, double to, int ticks) {
            stage.actions.add(new Timed(clock, clock + ticks,
                    span -> new SceneDocument.Pose(span, actor, driver, clip, from, to)));
        }

        void move(Point to, int ticks) {
            Point from = here;
            stage.actions.add(new Timed(clock, clock + ticks,
                    span -> new SceneDocument.Move(span, actor, from, to, EAST, EAST)));
            here = to;
            reach(to);
            rest(ticks);
        }

        private void reach(Point feet) {
            stage.top = Math.max(stage.top, feet.y() + HEAD);
        }

        /** 边做循环动作边走过去；cycle 是这段剪辑一圈几刻。 */
        void glide(double x, double y, int ticks, String clip, int cycle) {
            loop(clip, cycle, ticks);
            move(new Point(x, y, lane), ticks);
        }

        void swim(Point to, int ticks) {
            loop(DemoFigures.SWIM, 26, ticks);
            move(to, ticks);
        }

        private void loop(String clip, int cycle, int ticks) {
            double start = clock;
            for (int done = 0; done < ticks; done += cycle) {
                double from = start + done;
                int part = Math.min(cycle, ticks - done);
                stage.actions.add(new Timed(from, from + part, span -> new SceneDocument.Pose(span, actor, driver, clip,
                        0, part / (double) cycle)));
            }
        }

        void bubbles(Point at, int ticks) {
            stage.actions.add(new Timed(clock, clock + ticks, span -> new SceneDocument.Particles(span,
                    SceneDocument.ParticleKind.BUBBLE, at, new Point(0.25, 0.4, 0.25), 14, false)));
        }

        void rest(int ticks) {
            clock += ticks;
            stage.length = Math.max(stage.length, clock);
        }
    }
}
