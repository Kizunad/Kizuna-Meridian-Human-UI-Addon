package dev.kizuna.meridian.human.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 要害图标的两项本地显示偏好：用哪一套图标、伤势用哪种表示法。
 * 只记在本机的客户端配置里，改了立刻生效；不参与血量和生死的任何计算。
 */
final class VitalSettings {
    /** 图标套：肉身本色、青玉雕件。名字就是资源目录名。 */
    enum Art {
        FLESH("flesh"), JADE("jade");

        final String id;

        Art(String id) {
            this.id = id;
        }
    }

    /** 两项偏好的一组取值。 */
    record Choice(Art art, VitalIconPaint.Style style) {
        /** 用户定的缺省：肉身本色，自下而上填。 */
        static final Choice DEFAULT = new Choice(Art.FLESH, VitalIconPaint.Style.FILL);

        static Choice parse(Properties properties) {
            // 没写的项用缺省；写了认不出的值直接报错，不悄悄换成别的。
            Art art = DEFAULT.art;
            VitalIconPaint.Style style = DEFAULT.style;
            String icons = properties.getProperty(ICONS);
            if (icons != null) {
                art = Arrays.stream(Art.values()).filter(value -> value.id.equals(icons)).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(HumanUiErrors.INVALID_VITAL_SETTINGS + icons));
            }
            String wounds = properties.getProperty(WOUNDS);
            if (wounds != null) {
                style = Arrays.stream(VitalIconPaint.Style.values())
                        .filter(value -> value.id.equals(wounds)).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(HumanUiErrors.INVALID_VITAL_SETTINGS + wounds));
            }
            return new Choice(art, style);
        }

        Properties store() {
            // 两项都写出去，文件里看得见现在用的是哪一个。
            Properties properties = new Properties();
            properties.setProperty(ICONS, art.id);
            properties.setProperty(WOUNDS, style.id);
            return properties;
        }

        Choice nextArt() {
            // 设置页上点一下换到下一套，到头回到第一套。
            return new Choice(Art.values()[(art.ordinal() + 1) % Art.values().length], style);
        }

        Choice nextStyle() {
            // 设置页上点一下换到下一种表示法。
            var styles = VitalIconPaint.Style.values();
            return new Choice(art, styles[(style.ordinal() + 1) % styles.length]);
        }
    }

    private static final String ICONS = "icons";
    private static final String WOUNDS = "wounds";
    private static final Path FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("meridian-human-ui-vitals.properties");
    private static Choice current = load();

    private VitalSettings() {
        // 全客户端只有一份偏好，HUD 和设置页读同一个值。
    }

    static Choice current() {
        // 每帧读内存里的值，不碰磁盘。
        return current;
    }

    static void set(Choice choice) {
        // 设置页每点一下就落盘并立刻生效；写不进去直接报出来。
        current = choice;
        try {
            Files.createDirectories(FILE.getParent());
            try (var output = Files.newOutputStream(FILE)) {
                choice.store().store(output, "Meridian vital icons");
            }
        } catch (IOException failure) {
            throw new IllegalStateException(HumanUiErrors.INVALID_VITAL_SETTINGS + FILE, failure);
        }
    }

    private static Choice load() {
        // 文件不存在就是缺省；存在就读一次。
        if (!Files.exists(FILE)) {
            return Choice.DEFAULT;
        }
        Properties properties = new Properties();
        try (var input = Files.newInputStream(FILE)) {
            properties.load(input);
        } catch (IOException failure) {
            throw new IllegalStateException(HumanUiErrors.INVALID_VITAL_SETTINGS + FILE, failure);
        }
        return Choice.parse(properties);
    }
}
