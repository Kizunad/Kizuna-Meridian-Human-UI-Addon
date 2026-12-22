package dev.kizuna.meridian.human.ui;

/** 人体客户端表现的装配错误，不参与服务端身体失败码。 */
final class HumanUiErrors {
    static final String INVALID_OPENING_EFFECTS = "开脉表现无法读取人体维持条件";
    static final String INVALID_CULTIVATION = "人体周天进度消息损坏";
    static final String INVALID_CONNECTION = "人体光迹模板或权威连接不匹配：";
    static final String MISSING_ENDPOINT = "人体光迹缺少端口或绑定模型：";
    static final String INVALID_VITAL_SETTINGS = "要害图标的显示偏好读写不了或取值认不出：";
    static final String MISSING_VITAL_ICON = "要害图标缺图或不是 16×16：";
    static final String INVALID_ARMOR_READING = "护甲读数不对（类别不能为空，耐久应在零到一之间）：";
    static final String INVALID_ARMOR_LOOKS = "甲的类别清单写错了：";
    static final String UNKNOWN_ARMOR_LOOK = "穿着的甲没有登记类别或缺图（加进 armor/looks.json 并补图）：";
    static final String HUD_DRAW_FAILED = "HUD 图标这一排画不出来，已跳过：";

    private HumanUiErrors() {
        // 错误文案集中管理，调用处保留实际校验条件。
    }
}
