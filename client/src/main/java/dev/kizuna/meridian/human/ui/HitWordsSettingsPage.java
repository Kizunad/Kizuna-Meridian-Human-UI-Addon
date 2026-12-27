package dev.kizuna.meridian.human.ui;

import dev.kizuna.meridian.ui.api.settings.SettingsPageCatalog;
import dev.kizuna.meridian.ui.api.settings.SettingsPageContext;
import dev.kizuna.meridian.ui.api.settings.SettingsPageProvider;
import dev.kizuna.meridian.ui.api.settings.SettingsPageSession;
import dev.kizuna.meridian.ui.api.settings.SettingsRegistration;
import dev.kizuna.meridian.ui.client.settings.SettingsWidgets;
import dev.kizuna.meridian.vanilla.fabric.client.HitWordsSettings;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.container.UIContainers;
import io.wispforest.owo.ui.core.Sizing;
import io.wispforest.owo.ui.core.UIComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * 设置里的「打中描述」页：打中对手时屏幕中下方那行字显不显示。
 * 字由伤害附属画，这里只改它的本机偏好；点一下就落盘生效，没有草稿。
 */
public final class HitWordsSettingsPage implements SettingsRegistration, SettingsPageProvider {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("meridian_human_ui", "hit_words");
    /** 稳定的组件 ID，供键盘导航和真实客户端验收定位。 */
    static final String SHOWN_ID = "hit-words-shown";
    private static final String KEY = "meridian_human_ui.settings.hit_words.";
    /** 排在要害图标页之后。 */
    private static final int ORDER = 21;

    @Override
    public void register(SettingsPageCatalog catalog) {
        // 设置宿主冻结目录前登记这一页。
        catalog.register(this);
    }

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public Component title() {
        return Component.translatable(KEY + "title");
    }

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public SettingsPageSession create(SettingsPageContext context) {
        // 每次开页建一份组件；偏好本身只有全客户端那一份。
        return new Session(context);
    }

    static Component line(boolean shown) {
        // 按钮上写现在是开还是关。
        return Component.translatable(KEY + (shown ? "on" : "off"));
    }

    private static final class Session implements SettingsPageSession {
        private final FlowLayout root;
        private final ButtonComponent toggle;

        Session(SettingsPageContext context) {
            // 只有一个开关，悬停时说明它管什么。
            root = UIContainers.verticalFlow(Sizing.fill(SettingsWidgets.FULL), Sizing.content());
            root.gap(SettingsWidgets.GAP);
            toggle = SettingsWidgets.button(context.runtime(), "", this::flip);
            toggle.id(SHOWN_ID);
            toggle.tooltip(Component.translatable(KEY + "hint"));
            root.child(toggle);
            toggle.setMessage(line(HitWordsSettings.shown()));
        }

        private void flip() {
            HitWordsSettings.set(!HitWordsSettings.shown());
            toggle.setMessage(line(HitWordsSettings.shown()));
        }

        @Override
        public UIComponent component() {
            return root;
        }

        @Override
        public boolean dirty() {
            // 每次改动都已经落盘，切页不用拦。
            return false;
        }

        @Override
        public void close() {
            // 没有预览和持续输入要释放。
        }
    }
}
