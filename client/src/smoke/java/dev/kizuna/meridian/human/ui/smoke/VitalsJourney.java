package dev.kizuna.meridian.human.ui.smoke;

import dev.kizuna.inventoryui.client.ClientModule;
import dev.kizuna.meridian.human.fabric.HumanUiSmokeArmor;
import dev.kizuna.meridian.human.fabric.HumanUiSmokeInjuries;
import dev.kizuna.meridian.human.ui.VitalHudProbe;
import dev.kizuna.meridian.human.ui.VitalSettingsPage;
import dev.kizuna.meridian.progression.client.ClientProgression;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import dev.kizuna.meridian.ui.api.settings.MeridianSettings;
import dev.kizuna.meridian.ui.client.BodyUiModule;
import dev.kizuna.meridian.ui.client.settings.SettingsUiModule;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import static com.google.common.base.Preconditions.checkState;

/**
 * 真实整合服里看红心上面那排要害图标：满血、胸受伤、颈见底各截一张，再把两套图标、三种表示法各换一遍。
 * 受伤一次、颈见底、护甲穿上到磨损这三段另外逐帧录下来（见 {@link VitalsFilm}），拼成片给人看动效。
 * 伤是走人体正式的伤害命令打在服务端身体上的；客户端只读同步回来的快照，不注入读数。
 */
final class VitalsJourney {
    private static final int TIMEOUT_TICKS = 3600;
    /** 图标的留白、发亮一秒多就落定；等两秒再截，截到的是落定后的样子。 */
    private static final int SETTLE_TICKS = 40;
    /** 身体快照最迟五个 tick 推一次；两秒还没变就是没同步过来。 */
    private static final int SYNC_LIMIT_TICKS = 40;
    /** 录像时动手之前先空录半秒，片子里看得到挨打前的样子。 */
    private static final int LEAD_TICKS = 10;
    private static final int GUI_SCALE = 2;
    private static final long WORLD_SEED = 5;
    private static final double CHEST_HIT = 0.5;
    private static final double HEAD_HIT = 0.2;
    /** 颈留一成出头：见底（不到六分之一）但没归零，人不能死。 */
    private static final double NECK_HIT = 0.88;
    private static final double NEARLY_GONE = 1.0 / 6;
    private static final String[][] LOOKS = {{"jade", "fill"}, {"jade", "fade"}, {"jade", "crack"},
            {"flesh", "fade"}, {"flesh", "crack"}, {"flesh", "fill"}};

    private enum Stage { CREATE, FULL, CHEST, NECK, LOOKS, ARMOR, CHAT, SETTINGS, DONE }

    /** 护甲一段：每步在服务端真穿脱、磨损 Gear 的甲，等同步落定后核五处「类别:档」再截一张。 */
    private record ArmorStep(String shot, String expected, int settle, java.util.function.Consumer<ServerPlayer> act) {
        ArmorStep(String shot, String expected, java.util.function.Consumer<ServerPlayer> act) {
            this(shot, expected, SETTLE_TICKS, act);
        }
    }

    private static final String SUIT = "bs3d_gear:war_suit";
    private static final String ARM_GUARD = "bs3d_gear:tie_bi_jia";
    private static final String LINER = "bs3d_gear:feng_tie_ma_bu_chen";
    private static final String GOGGLES = "bs3d_gear:xiu_pian_hu_mu";
    private static final String GHOST_HELM = "bs3d_gear:po_mian_tie_kui";
    private static final int HELD_NAME_SLOT = 4;
    private static final int HELD_NAME_TICKS = 10;
    private static final String NOTHING_WORN = "bare:1 bare:1 bare:1 bare:1 bare:1";
    private static final ArmorStep[] ARMOR_STEPS = {
            new ArmorStep("vitals-10-armor-iron.png", "iron:1 iron:1 iron:1 iron:1 iron:1", player -> {
                HumanUiSmokeArmor.wear(player, SUIT, 1);
                HumanUiSmokeArmor.wear(player, ARM_GUARD, 1);
            }),
            new ArmorStep("vitals-11-armor-piece.png", "iron:1+ iron:1 iron:1 iron:1 iron:1",
                    player -> HumanUiSmokeArmor.wearPiece(player, GOGGLES, 1)),
            new ArmorStep("vitals-12-armor-cracked.png", "iron:3+ iron:3 iron:1 iron:3 iron:3",
                    player -> HumanUiSmokeArmor.wearDown(player, SUIT, 0.5)),
            new ArmorStep("vitals-13-armor-breaking.png", "iron:3+ iron:3 iron:5 iron:3 iron:3",
                    player -> HumanUiSmokeArmor.wearDown(player, ARM_GUARD, 0.1)),
            new ArmorStep("vitals-14-armor-arms-off.png", "iron:3+ iron:3 bare:1 iron:3 iron:3",
                    player -> HumanUiSmokeArmor.takeOff(player, ARM_GUARD)),
            new ArmorStep("vitals-15-armor-liner.png", "bare:1+ sewn_iron:2 bare:1 bare:1 bare:1", player -> {
                HumanUiSmokeArmor.takeOff(player, SUIT);
                HumanUiSmokeArmor.wear(player, LINER, 0.7);
            }),
            // 鬼市的破面铁盔有自己的画，和战盔分得开。没登记的甲画灰人由 ArmorIconPaintTest 盯。
            new ArmorStep("vitals-16-armor-ghost.png", "ghost:1+ sewn_iron:2 bare:1 bare:1 bare:1",
                    player -> HumanUiSmokeArmor.wear(player, GHOST_HELM, 1)),
            // 换手持物品的那一下：原版物品名要在这一行上面，不压图标。原版只写两秒，所以只等半秒就拍。
            new ArmorStep("vitals-17-held-name.png", "ghost:1+ sewn_iron:2 bare:1 bare:1 bare:1", HELD_NAME_TICKS,
                    player -> HumanUiSmokeArmor.holdNew(player, HELD_NAME_SLOT)),
            outfit("20-ritual", "ritual:1 ritual:1 bare:1 bare:1 bare:1", "hun_yuan_jin", "fa_yi"),
            outfit("21-lay-monk", "lay_monk:1 lay_monk:1 bare:1 bare:1 bare:1", "seng_mao", "hui_bu_zhi_duo"),
            outfit("22-student", "student:1 student:1 bare:1 bare:1 bare:1", "dong_po_jin", "qing_jin"),
            outfit("23-sackcloth", "sackcloth:1 sackcloth:1 bare:1 bare:1 bare:1", "po_cao_mao", "ma_dai_yi"),
            outfit("24-squire", "squire:1 squire:1 bare:1 bare:1 bare:1", "yuan_wai_mao", "mo_lv_chou_shan"),
            outfit("25-lacquer", "lacquer:1 black_vest:1 bare:1 bare:1 bare:1", "hei_qi_dou_li", "xuan_duan_gua"),
            outfit("26-wolf", "bare:1 wolf:1 bare:1 wolf:1 bare:1", "hui_lang_ao", "hu_xi_pi_ku"),
            outfit("27-moon", "bare:1 moon:1 bare:1 bare:1 bare:1", "yue_bai_qun"),
            outfit("28-rider", "bare:1 rider:1 bare:1 bare:1 bare:1", "zhai_xiu_qi_zhuang"),
            outfit("29-training", "bare:1 training:1 bare:1 bare:1 bare:1", "lian_gong_gua"),
            outfit("30-forge", "bare:1 forge:1 bare:1 bare:1 bare:1", "bai_hu_xin_pi"),
    };

    /** 脱光再换一身衣裳：没套甲时每件画自己的那张。 */
    private static ArmorStep outfit(String shot, String expected, String... items) {
        return new ArmorStep("vitals-" + shot + ".png", expected, player -> {
            HumanUiSmokeArmor.strip(player);
            for (String item : items) {
                HumanUiSmokeArmor.wear(player, "bs3d_gear:" + item, 1);
            }
        });
    }

    /** 走查时压在图标上的就是这种长度的几行。 */
    private static final String[] CHAT_LINES = {"卷轴可以随时合上。", "村民、商人、掠夺者都会功法；亲手打倒他们，有机会掉下功法卷轴。",
            "修炼从《炁脉札记》开始，右键读过后按 I 打开修炼页。"};
    private static final int CHAT_OPEN = 70;
    private static final int CHAT_CLOSE = 130;

    private Stage stage = Stage.CREATE;
    private int totalTicks;
    private int ticks;
    private int look;
    private int armorStep;
    private int shownTicks;
    private boolean struck;
    private Object drawnBefore;
    private BodyUiModule module;
    private final VitalsFilm film = new VitalsFilm();

    void register() {
        // 验收入口仅进入 smoke 源集，发布 JAR 不识别此流程。
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        // 创建真实世界并等服务器把身体投影同步过来。
        checkState(++totalTicks < TIMEOUT_TICKS, "要害图标验收超时：" + stage);
        if (client.gui.screen() instanceof AccessibilityOnboardingScreen) {
            client.gui.setScreen(new TitleScreen());
        }
        if (stage == Stage.CREATE && client.gui.screen() instanceof TitleScreen && client.gui.overlay() == null) {
            createWorld(client);
            return;
        }
        if (stage == Stage.DONE || client.player == null || !ClientProgression.synchronizedWithServer()) {
            return;
        }
        if (module == null) {
            module = FabricLoader.getInstance().getEntrypoints("kizuna_inventory_ui", ClientModule.class).stream()
                    .filter(BodyUiModule.class::isInstance).map(BodyUiModule.class::cast).findFirst().orElseThrow();
            client.options.guiScale().set(GUI_SCALE);
            client.resizeGui();
            VitalHudProbe.choose("flesh", "fill");
            // 和平难度会自己回血；先关掉，后面每一步截到的才是打出来的读数。
            var server = client.getSingleplayerServer();
            server.execute(() -> HumanUiSmokeInjuries.stopNaturalHealing(server));
        }
        ticks++;
        advance(client);
        film.frame(client);
    }

    private void advance(Minecraft client) {
        // 每一步先等服务端的伤同步到屏幕上，再等动效落定，然后截图。
        var frame = VitalHudProbe.frame();
        if (frame == null) {
            checkState(ticks < SYNC_LIMIT_TICKS * 5, "进世界十秒了，要害图标还没画出来");
            return;
        }
        switch (stage) {
            case FULL -> {
                if (ticks < SETTLE_TICKS) {
                    return;
                }
                checkState(frame.head() == 1 && frame.neck() == 1 && frame.chest() == 1 && frame.heart() == 1,
                        "刚进世界四处要害不是满的：" + frame);
                checkState(hearts(client) == 20, "满血时红心不是十颗：" + hearts(client));
                checkState(frame.art().equals("flesh") && frame.style().equals("fill"), "缺省不是肉身本色加填");
                checkState(NOTHING_WORN.equals(VitalHudProbe.armor()), "没穿甲时护甲一排不是五处布衣：" + VitalHudProbe.armorFrame());
                capture(client, "vitals-01-full.png", frame);
                next(Stage.CHEST);
            }
            case CHEST -> {
                if (!struck) {
                    if (ticks == 1) {
                        film.start(client, "hurt");
                    }
                    if (ticks < LEAD_TICKS) {
                        return;
                    }
                    hit(client, "chest", CHEST_HIT);
                    hit(client, "head", HEAD_HIT);
                    return;
                }
                if (frame.chest() >= 1 || frame.head() >= 1) {
                    checkState(ticks < SYNC_LIMIT_TICKS, "打了胸和头两秒，屏幕上的读数还没变：" + frame);
                    return;
                }
                if (ticks < SYNC_LIMIT_TICKS + SETTLE_TICKS) {
                    return;
                }
                checkState(frame.neck() == 1, "没打颈，颈的图标却动了：" + frame);
                checkState(hearts(client) < 20 && hearts(client) > 0, "受了伤红心没掉或者掉光了：" + hearts(client));
                capture(client, "vitals-02-chest-head-hurt.png", frame);
                film.stop();
                next(Stage.NECK);
            }
            case NECK -> {
                if (!struck) {
                    if (ticks == 1) {
                        film.start(client, "neck");
                    }
                    if (ticks < LEAD_TICKS) {
                        return;
                    }
                    hit(client, "neck", NECK_HIT);
                    return;
                }
                if (frame.neck() >= 1) {
                    checkState(ticks < SYNC_LIMIT_TICKS, "打了颈两秒，屏幕上的读数还没变：" + frame);
                    return;
                }
                if (ticks < SYNC_LIMIT_TICKS + SETTLE_TICKS) {
                    return;
                }
                checkState(client.player.isAlive(), "颈没归零人却死了");
                checkState(frame.neck() > 0 && frame.neck() <= NEARLY_GONE, "颈应该见底（不到六分之一）又没归零：" + frame);
                capture(client, "vitals-03-neck-nearly-gone.png", frame);
                film.stop();
                next(Stage.LOOKS);
            }
            case LOOKS -> looks(client, frame);
            case ARMOR -> armor(client, frame);
            case CHAT -> chat(client, frame);
            case SETTINGS -> settings(client, frame);
            default -> { /* 启动和退出由各自阶段处理。 */ }
        }
    }

    private void looks(Minecraft client, VitalHudProbe.Frame frame) {
        // 两套图标、三种表示法挨个换：换完下一帧屏幕上就得是新的，每种截一张。最后换回缺省。
        if (ticks == 1) {
            VitalHudProbe.choose(LOOKS[look][0], LOOKS[look][1]);
            return;
        }
        if (!frame.art().equals(LOOKS[look][0]) || !frame.style().equals(LOOKS[look][1])) {
            // 机器忙时一帧里可能补跑好几个 tick，所以按帧等，不按 tick 数卡死；两秒还没换就是没生效。
            checkState(ticks < SYNC_LIMIT_TICKS, "换了设置两秒，屏幕上还是旧的：" + frame);
            shownTicks = 0;
            return;
        }
        if (++shownTicks < 10) {
            return;
        }
        capture(client, "vitals-0" + (4 + look) + "-" + LOOKS[look][0] + "-" + LOOKS[look][1] + ".png", frame);
        look++;
        next(look < LOOKS.length ? Stage.LOOKS : Stage.ARMOR);
    }

    private void armor(Minecraft client, VitalHudProbe.Frame frame) {
        // 一步步真穿、磨、脱：动手前空录半秒，动手后等过渡和同步落定，核五处读数再截图。整段录成一条片。
        if (ticks == 1 && armorStep == 0) {
            film.start(client, "armor");
        }
        ArmorStep step = ARMOR_STEPS[armorStep];
        if (ticks == LEAD_TICKS) {
            var server = client.getSingleplayerServer();
            var id = client.player.getUUID();
            server.execute(() -> step.act().accept(server.getPlayerList().getPlayer(id)));
            return;
        }
        if (ticks < LEAD_TICKS + step.settle()) {
            return;
        }
        if (!step.expected().equals(VitalHudProbe.armor())) {
            checkState(ticks < LEAD_TICKS + step.settle() + SYNC_LIMIT_TICKS,
                    step.shot() + " 护甲一排不对，应为 " + step.expected() + "：" + VitalHudProbe.armorFrame());
            return;
        }
        capture(client, step.shot(), frame);
        System.out.println("VITALS_ARMOR " + step.shot() + " " + VitalHudProbe.armor());
        armorStep++;
        if (armorStep < ARMOR_STEPS.length) {
            ticks = 0;
            return;
        }
        film.stop();
        next(Stage.CHAT);
    }

    private void chat(Minecraft client, VitalHudProbe.Frame frame) {
        // 来几行消息：聊天要整行抬到两排图标上面；再打开聊天框：图标不画；合上：图标回来。整段录下来。
        if (ticks == 1) {
            film.start(client, "chat");
        } else if (ticks == LEAD_TICKS) {
            for (String line : CHAT_LINES) {
                client.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal(line));
            }
        } else if (ticks == CHAT_OPEN - 1) {
            int gap = VitalHudProbe.chatGap(client);
            checkState(gap >= 0, "最新一行聊天和图标叠着 " + -gap + " 像素");
            capture(client, "vitals-18-chat-lines.png", frame);
        } else if (ticks == CHAT_OPEN) {
            client.gui.openChatScreen(net.minecraft.client.gui.components.ChatComponent.ChatMethod.MESSAGE);
        } else if (ticks == CHAT_CLOSE - SETTLE_TICKS) {
            // 开了一秒，早换过好几帧；从这一刻起到合上，图标一帧都不许再画。
            drawnBefore = VitalHudProbe.token();
        } else if (ticks == CHAT_CLOSE - 1) {
            checkState(client.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen, "聊天框没开着");
            checkState(VitalHudProbe.token() == drawnBefore, "聊天框开着，图标还压在上面");
            capture(client, "vitals-19-chat-open.png", frame);
        } else if (ticks == CHAT_CLOSE) {
            client.gui.setScreen(null);
        } else if (ticks == CHAT_CLOSE + SETTLE_TICKS) {
            checkState(VitalHudProbe.token() != drawnBefore, "合上聊天框，图标没回来");
            film.stop();
            next(Stage.SETTINGS);
        }
    }

    private void settings(Minecraft client, VitalHudProbe.Frame frame) {
        // 设置里有「要害图标」这一页，两行按钮写着现在用的那一套、那一种。
        if (ticks == 1) {
            var result = SettingsUiModule.open(VitalSettingsPage.ID);
            checkState(result.status() == MeridianSettings.Status.OPENED, "设置页打不开：" + result);
            return;
        }
        if (ticks < SETTLE_TICKS || !film.idle()) {
            return;
        }
        checkState(client.gui.screen() != null, "设置窗口没有实际显示");
        capture(client, "vitals-12-settings-page.png", frame);
        System.out.println("VITALS_SETTINGS " + VitalHudProbe.artLine() + " | " + VitalHudProbe.styleLine());
        System.out.println("HUMAN_UI_SMOKE_OK vitals full/hurt/nearly-gone/two-sets/three-styles/armor-iron/piece/cracks/breaking/off/liner/ghost/held-name/chat/settings-page");
        next(Stage.DONE);
        client.stop();
    }

    private void hit(Minecraft client, String part, double share) {
        // 按客户端快照里这一处的上限折成血量，交给服务端线程下手。
        BodySnapshot body = module.snapshot();
        double limit = body.getStructure().getPartsList().stream().filter(def -> def.getId().equals(part))
                .mapToDouble(def -> def.getMaxHp()).findFirst().orElseThrow();
        var server = client.getSingleplayerServer();
        var id = client.player.getUUID();
        server.execute(() -> HumanUiSmokeInjuries.hit(server.getPlayerList().getPlayer(id), part, limit * share));
        struck = true;
        ticks = 0;
    }

    private static int hearts(Minecraft client) {
        return VitalHudProbe.heartHalves(client.player.getHealth(), client.player.getMaxHealth());
    }

    private void createWorld(Minecraft client) {
        // 固定种子平坦世界，生存模式才画红心。
        String world = "vitals-" + System.currentTimeMillis();
        var info = new LevelSettings(world, GameType.SURVIVAL,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false /* hardcore */, false /* locked */),
                true /* allowCommands */, WorldDataConfiguration.DEFAULT);
        var options = new WorldOptions(WORLD_SEED, false /* structures */, false /* bonusChest */);
        next(Stage.FULL);
        client.createWorldOpenFlows().createFreshLevel(world, info, options,
                registry -> registry.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void capture(Minecraft client, String name, VitalHudProbe.Frame frame) {
        // 保存真实帧缓冲；同时把这一帧的读数和红心颗数记进日志，和截图对着看。
        Screenshot.grab(client.gameDirectory, name, client.gameRenderer.mainRenderTarget(), 1, ignored -> {});
        System.out.println("VITALS_SHOT " + name + " " + frame + " health=" + client.player.getHealth() + "/"
                + client.player.getMaxHealth() + " heartHalves=" + hearts(client));
    }

    private void next(Stage next) {
        // 日志记录阶段，便于定位同步等待超时。
        stage = next;
        ticks = 0;
        struck = false;
        shownTicks = 0;
        System.out.println("VITALS_STAGE " + stage);
    }
}
